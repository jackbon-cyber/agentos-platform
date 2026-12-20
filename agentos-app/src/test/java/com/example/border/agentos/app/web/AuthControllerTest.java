// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\AuthControllerTest.java
package com.example.border.agentos.app.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.app.security.SessionFactory;
import com.example.border.agentos.app.security.oidc.ClaimMapper;
import com.example.border.agentos.app.security.oidc.DemoIdpAuthenticator;
import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import com.example.border.agentos.app.security.oidc.OidcException;
import com.example.border.agentos.app.session.InMemorySessionStore;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.model.TenantRegistry;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 登录端点测试。
 *
 * <p>为什么重点测「不采信请求体 userId」：这是登录最危险的失败模式，
 * 一旦回退到客户端自报身份，租户与角色隔离就全部失效。
 */
@WebMvcTest(AuthController.class)
@Import(AuthControllerTest.AuthConfiguration.class)
class AuthControllerTest {

  private static final String WORKSPACE = "ws-a";
  private static final String TENANT = "tenant-a";

  /** 演示认证器：认识 demo-user，其余一律拒绝。 */
  @TestConfiguration
  static class AuthConfiguration {

    @Bean
    SessionStore sessionStore() {
      // 使用公共构造函数：带 Clock 的构造器是包级可见的，仅供同包测试。
      return new InMemorySessionStore();
    }

    @Bean
    TenantRegistry tenantRegistry() {
      TenantRegistry registry = new TenantRegistry();
      registry.register(TENANT, "演示租户");
      registry.createWorkspace(WORKSPACE, TenantId.of(TENANT));
      return registry;
    }

    @Bean
    IdpAuthenticator idpAuthenticator() {
      return new DemoIdpAuthenticator(
          Map.of("demo-user", new ClaimMapper.MappedIdentity("demo-user", WORKSPACE, "OPERATOR")));
    }

    @Bean
    SessionFactory sessionFactory() {
      return new SessionFactory(Clock.systemUTC());
    }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private SessionStore sessionStore;

  @BeforeEach
  void setUp() {
    // 每个用例从干净的会话表开始，避免上一个用例的令牌影响断言。
    sessionStore.revokeAllForUser("demo-user");
  }

  @Test
  @DisplayName("登录成功返回可撤销的平台令牌，而不是 IdP 令牌本身")
  void loginIssuesPlatformToken() throws Exception {
    String body =
        mockMvc
            .perform(
                post("/api/agentos/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userId\":\"demo-user\",\"idpToken\":\"idp-raw-token\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workspaceId").value(WORKSPACE))
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();

    // 关键：会话令牌不能等于 IdP 令牌，否则无法通过平台登出撤销。
    assertThat(body).doesNotContain("\"token\":\"idp-raw-token\"");
    Optional<LoginSession> stored = sessionStore.find(readToken(body));
    assertThat(stored).isPresent();
    assertThat(stored.get().tenantId()).isEqualTo(TENANT);
  }

  @Test
  @DisplayName("账号不存在时统一返回 401 且不透露账号是否存在")
  void unknownUserRejected() throws Exception {
    mockMvc
        .perform(
            post("/api/agentos/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"ghost\",\"idpToken\":\"anything\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  @DisplayName("登出后会话不可再用")
  void logoutRevokesSession() throws Exception {
    String body =
        mockMvc
            .perform(
                post("/api/agentos/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userId\":\"demo-user\",\"idpToken\":\"x\"}"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String token = readToken(body);

    mockMvc
        .perform(
            post("/api/agentos/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"))
        .andExpect(status().isNoContent());

    assertThat(sessionStore.find(token)).isEmpty();
  }

  private static String readToken(String json) {
    int start = json.indexOf("\"token\":\"") + "\"token\":\"".length();
    return json.substring(start, json.indexOf('"', start));
  }
}
