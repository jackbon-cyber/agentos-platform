// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\OrderExceptionOrchestrationE2ETest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

/**
 * 控制面 HTTP 编排端到端测试：真实 HTTP 入口 + 本地模拟语义后端。
 *
 * <p>验证已认证会话租户透传、令牌签名、幂等键传递以及后端 401 的 fail-closed。
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "agentos.ontology.remote.signing-key=test-only-signing-key-not-for-production",
      "agentos.session.store=memory"
    })
@ContextConfiguration(initializers = OrderExceptionOrchestrationE2ETest.BackendInitializer.class)
class OrderExceptionOrchestrationE2ETest {

  private static final String SESSION_TOKEN = "orch-session-token";

  private static HttpServer backendStatic;
  private static final AtomicInteger BACKEND_STATUS = new AtomicInteger(200);
  private static String capturedToken;
  private static Map<?, ?> capturedBody;

  /** 在 Spring 上下文创建前启动模拟语义后端并注入实际端口。 */
  static final class BackendInitializer
      implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
      try {
        backendStatic = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ObjectMapper mapper = new ObjectMapper();
        backendStatic.createContext("/api/actions/execute", exchange -> {
          capturedToken = exchange.getRequestHeaders().getFirst("X-Auth-Token");
          capturedBody = mapper.readValue(exchange.getRequestBody().readAllBytes(), Map.class);
          respondStatic(exchange);
        });
        backendStatic.createContext("/api/context/build", exchange -> {
          capturedToken = exchange.getRequestHeaders().getFirst("X-Auth-Token");
          respondStatic(exchange);
        });
        backendStatic.start();
      } catch (IOException exception) {
        throw new IllegalStateException("无法启动模拟语义后端", exception);
      }
      TestPropertyValues.of("agentos.ontology.remote.base-uri=http://127.0.0.1:"
          + backendStatic.getAddress().getPort()).applyTo(context.getEnvironment());
    }
  }

  private static void respondStatic(HttpExchange exchange) throws IOException {
    int status = BACKEND_STATUS.get();
    byte[] bytes = (status == 200
        ? "{\"status\":\"SUCCEEDED\",\"verified\":true}"
        : "{\"error\":\"UNAUTHORIZED\"}").getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @AfterAll
  static void stopBackend() {
    if (backendStatic != null) {
      backendStatic.stop(0);
    }
  }

  @Autowired
  private TestRestTemplate restTemplate;

  @Autowired
  private SsoService ssoService;

  @Autowired
  private SessionStore sessionStore;

  @Autowired
  private TenantRegistry tenantRegistry;

  @BeforeEach
  void login() {
    Session session = ssoService.login("demo-user", SESSION_TOKEN);
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));
  }

  @AfterEach
  void resetBackend() {
    BACKEND_STATUS.set(200);
  }

  @Test
  @DisplayName("happy path：控制面透传已验证租户与幂等键并回传真实执行结果")
  void orchestratesContextAndActionWithAuthenticatedTenant() {
    ResponseEntity<Map> context = post("/api/agentos/orchestration/order-exception/context",
        Map.of("tenant", "tenant-b", "task", "订单异常处理"));
    assertThat(context.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(capturedToken).startsWith("fde-control-plane.order_operator.tenant-a.");

    ResponseEntity<Map> action = post("/api/agentos/orchestration/order-exception/action",
        Map.of("tenant", "tenant-b", "action_id", "resolveOrderException",
            "idempotency_key", "idem-e2e-1", "order_code", "ORD-1"));
    assertThat(action.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(action.getBody()).containsEntry("status", "SUCCEEDED");
    assertThat(capturedBody.get("tenant")).isEqualTo("tenant-a");
    assertThat(capturedBody.get("idempotency_key")).isEqualTo("idem-e2e-1");
  }

  @Test
  @DisplayName("失败路径：后端拒绝时控制面原样失败，不降级为本地成功")
  void failsClosedWhenBackendRejects() {
    BACKEND_STATUS.set(401);

    ResponseEntity<Map> response = post("/api/agentos/orchestration/order-exception/action",
        Map.of("action_id", "resolveOrderException", "idempotency_key", "idem-e2e-2"));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    assertThat(String.valueOf(response.getBody().get("code"))).isEqualTo("UPSTREAM_FAILURE");
  }

  @SuppressWarnings("unchecked")
  private ResponseEntity<Map> post(String path, Object body) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN);
    return restTemplate.exchange(path, HttpMethod.POST,
        new HttpEntity<>(body, headers), Map.class);
  }
}
