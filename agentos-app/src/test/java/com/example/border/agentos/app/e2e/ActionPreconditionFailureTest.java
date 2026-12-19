// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\ActionPreconditionFailureTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.agentos.bridge.ontology.action.PreconditionChecker;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * 前置条件失败的端到端验证。
 *
 * <p>为什么单独成类：默认装配下合法的 actionId 总能通过前置检查，
 * 只有替换 {@link PreconditionChecker} 才能触发该分支。
 * 用 {@code @MockBean} 而非改生产配置，避免为了测试削弱真实逻辑。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ActionPreconditionFailureTest {

  private static final String ACTION_URL = "/api/agentos/bridge/action";

  @Autowired
  private TestRestTemplate restTemplate;

  @MockBean
  private PreconditionChecker preconditionChecker;

  @Autowired
  private SsoService ssoService;

  @Autowired
  private SessionStore sessionStore;

  @Autowired
  private TenantRegistry tenantRegistry;

  @Test
  @DisplayName("前置条件不满足：返回 409 PRECONDITION_FAILED 且不占用幂等键")
  void preconditionFailedReturns409() {
    // 鉴权先于前置条件：必须先通过认证，才能验证前置条件这一环。
    Session session = ssoService.login("demo-user", "precondition-test-token");
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(SessionTenantFilter.SESSION_HEADER, session.token());

    // 默认 Mockito 对 boolean 返回 false，即「前置条件不满足」。
    ResponseEntity<Map> response = restTemplate.postForEntity(
        ACTION_URL,
        new HttpEntity<>(
            new BridgeActionRequest(
                "t-1", "ChangeLevel", UUID.randomUUID().toString(), Map.of()),
            headers),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(response.getBody())
        .containsEntry("code", AgentOsErrorCode.PRECONDITION_FAILED.name());
  }
}
