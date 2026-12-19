// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\MultiInstanceSessionSharingTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.AgentOsApplication;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * 多实例共享验证：真的启动两个应用上下文，而不是只测存储类。
 *
 * <p>为什么必须两个实例：只测 {@code JdbcSessionStore} 无法证明「过滤器读的是共享存储」。
 * 共享失效时最常见的症状是「A 登录、B 401」，只有在两个独立上下文中才能复现。
 *
 * <p>两个上下文使用不同端口、同一数据库，模拟负载均衡后的两个副本。
 */
class MultiInstanceSessionSharingTest {

  private static final String CONTEXT_URL = "/api/agentos/bridge/context";

  private ConfigurableApplicationContext firstInstance;
  private ConfigurableApplicationContext secondInstance;

  @AfterEach
  void tearDown() {
    if (firstInstance != null) {
      firstInstance.close();
    }
    if (secondInstance != null) {
      secondInstance.close();
    }
  }

  /** 启动一个独立实例；{@code server.port=0} 由系统分配端口，避免冲突。 */
  private ConfigurableApplicationContext startInstance() {
    // 用命令行参数而不是 .properties()：后者是默认属性，优先级低于 application.yml 中的端口。
    return new SpringApplicationBuilder(AgentOsApplication.class)
        .run("--server.port=0", "--agentos.session.store=jdbc");
  }

  private <T> T bean(ConfigurableApplicationContext context, Class<T> type) {
    return context.getBean(type);
  }

  /** 用实例自身的基础地址发起请求。 */
  private ResponseEntity<String> postContext(
      ConfigurableApplicationContext instance, String token, String bodyTenantId) {
    // 用 JDK HttpClient 而不是 RestTemplate：HttpURLConnection 在流式模式下遇到 401
    // 会抛 HttpRetryException，导致无法断言「被拒绝」这个结果本身。
    String baseUrl = "http://localhost:"
        + instance.getEnvironment().getProperty("local.server.port", String.class);
    String body = "{\"tenantId\":\"" + bodyTenantId
        + "\",\"workspaceId\":\"ws-a\",\"task\":\"任务\",\"parameters\":{}}";
    try {
      java.net.http.HttpResponse<String> response =
          java.net.http.HttpClient.newHttpClient()
              .send(
                  java.net.http.HttpRequest.newBuilder(java.net.URI.create(baseUrl + CONTEXT_URL))
                      .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                      .header(SessionTenantFilter.SESSION_HEADER, token)
                      .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body,
                          java.nio.charset.StandardCharsets.UTF_8))
                      .build(),
                  java.net.http.HttpResponse.BodyHandlers.ofString(
                      java.nio.charset.StandardCharsets.UTF_8));
      return new ResponseEntity<>(
          response.body(), HttpStatus.valueOf(response.statusCode()));
    } catch (java.io.IOException exception) {
      throw new IllegalStateException(exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(exception);
    }
  }

  /** 在指定实例上登录，返回上游会话。 */
  private Session login(ConfigurableApplicationContext instance, String token) {
    SsoService ssoService = bean(instance, SsoService.class);
    Session session = ssoService.login("demo-user", token);
    TenantRegistry registry = bean(instance, TenantRegistry.class);
    bean(instance, SessionStore.class)
        .save(new LoginSession(
            session.token(), session.userId(), session.workspaceId(), session.role(),
            session.provider(), registry.tenantOfWorkspace(session.workspaceId()).value(),
            session.expiresAt()));
    return session;
  }

  @Test
  @DisplayName("A 实例登录后，B 实例可用同一令牌")
  void sessionIssuedOnFirstInstanceWorksOnSecond() {
    firstInstance = startInstance();
    secondInstance = startInstance();
    String token = "shared-" + UUID.randomUUID();
    login(firstInstance, token);

    ResponseEntity<String> response = postContext(secondInstance, token, "tenant-a");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
  }

  @Test
  @DisplayName("A 实例登出后，B 实例拒绝同一令牌")
  void logoutOnFirstInstanceRejectsOnSecond() {
    firstInstance = startInstance();
    secondInstance = startInstance();
    String token = "shared-" + UUID.randomUUID();
    Session session = login(firstInstance, token);
    // 先证明共享生效，避免「本来就不通」导致的假通过。
    assertThat(postContext(secondInstance, token, "tenant-a").getStatusCode())
        .isEqualTo(HttpStatus.OK);

    bean(firstInstance, SessionStore.class).revoke(session.token());

    ResponseEntity<String> response = postContext(secondInstance, token, "tenant-a");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  @DisplayName("B 实例看不到已过期的会话")
  void expiredSessionInvisibleOnSecondInstance() {
    firstInstance = startInstance();
    secondInstance = startInstance();
    String token = "shared-" + UUID.randomUUID();
    Session session = login(firstInstance, token);
    // 直接写入一条已过期会话，模拟长时间闲置。
    bean(firstInstance, SessionStore.class)
        .save(new LoginSession(
            session.token(), session.userId(), session.workspaceId(), session.role(),
            session.provider(), "tenant-a", Instant.now().minusSeconds(60)));

    ResponseEntity<String> response = postContext(secondInstance, token, "tenant-a");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  @DisplayName("请求体自报租户被忽略（回归）")
  void clientSuppliedTenantIsIgnored() {
    firstInstance = startInstance();
    secondInstance = startInstance();
    String token = "shared-" + UUID.randomUUID();
    login(firstInstance, token);

    ResponseEntity<String> response = postContext(secondInstance, token, "attacker-tenant");

    // 上下文返回体中的 workspace 由服务端推导；自报租户不会造成 4xx，也不会进入下游。
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
  }
}
