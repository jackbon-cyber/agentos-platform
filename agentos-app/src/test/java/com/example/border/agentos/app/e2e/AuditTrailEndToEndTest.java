// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\AuditTrailEndToEndTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.AgentOsApplication;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 审计检索的端到端测试。
 *
 * <p>为什么必须走真实 HTTP：认证由过滤器完成，
 * 只测控制器无法证明未认证请求真的被拦下。
 */
@SpringBootTest(classes = AgentOsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditTrailEndToEndTest {

  private static final String EVENTS_URL = "/api/agentos/audit/events";

  @LocalServerPort
  private int port;

  @Autowired
  private SsoService ssoService;

  @Autowired
  private SessionStore sessionStore;

  @Autowired
  private TenantRegistry tenantRegistry;

  private HttpResponse<String> get(String path, String token) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + path))
        .GET();
    if (token != null) {
      builder.header(SessionTenantFilter.SESSION_HEADER, token);
    }
    return HttpClient.newHttpClient()
        .send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  private String login(String token) {
    Session session = ssoService.login("demo-user", token);
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));
    return session.token();
  }

  @Test
  @DisplayName("未携带会话：401")
  void unauthenticatedReturns401() throws Exception {
    assertThat(get(EVENTS_URL, null).statusCode()).isEqualTo(401);
  }

  @Test
  @DisplayName("已认证：返回 200 与事件数组")
  void authenticatedReturnsEvents() throws Exception {
    String token = login("audit-token");

    HttpResponse<String> response = get(EVENTS_URL, token);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).startsWith("[");
  }

  @Test
  @DisplayName("非法动作参数：400")
  void invalidActionReturns400() throws Exception {
    String token = login("audit-token-2");

    assertThat(get(EVENTS_URL + "?action=NOT_AN_ACTION", token).statusCode()).isEqualTo(400);
  }
}
