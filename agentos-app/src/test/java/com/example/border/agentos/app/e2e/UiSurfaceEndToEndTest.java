// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\UiSurfaceEndToEndTest.java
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
 * 表面校验端点的端到端测试。
 *
 * <p>为什么必须走真实 HTTP：认证由过滤器完成，
 * 只测控制器无法证明未认证请求真的被拦下。
 */
@SpringBootTest(classes = AgentOsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UiSurfaceEndToEndTest {

  private static final String VALIDATE_URL = "/api/agentos/ui/surfaces/validate";
  private static final String VALID_BODY = """
      {"id":"s1","title":"结果","components":[
        {"id":"t","type":"TEXT","props":{"text":"结论"}}]}
      """;

  @LocalServerPort
  private int port;

  @Autowired
  private SsoService ssoService;

  @Autowired
  private SessionStore sessionStore;

  @Autowired
  private TenantRegistry tenantRegistry;

  private HttpResponse<String> post(String token, String body) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + VALIDATE_URL))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body));
    if (token != null) {
      builder.header(SessionTenantFilter.SESSION_HEADER, token);
    }
    return HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  @DisplayName("未携带会话：401")
  void unauthenticatedReturns401() throws Exception {
    assertThat(post(null, VALID_BODY).statusCode()).isEqualTo(401);
  }

  @Test
  @DisplayName("已认证：合法表面返回 valid=true")
  void authenticatedValidSurface() throws Exception {
    Session session = ssoService.login("demo-user", "ui-token");
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));

    HttpResponse<String> response = post(session.token(), VALID_BODY);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("\"valid\":true");
  }
}
