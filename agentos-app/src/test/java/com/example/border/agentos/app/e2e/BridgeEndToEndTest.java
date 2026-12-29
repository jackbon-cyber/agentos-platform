// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\BridgeEndToEndTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * 后端端到端测试：真实 HTTP 入口 + 真实 PostgreSQL。
 *
 * <p>为什么不用 mock：本测试要证明的是「装配是否真的成网」——
 * 控制器到适配器到上游到数据库的整条链路。任何一处接错，单元测试都不会发现。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BridgeEndToEndTest {

  private static final String CONTEXT_URL = "/api/agentos/bridge/context";
  private static final String MCP_URL = "/api/agentos/bridge/mcp";
  private static final String ACTION_URL = "/api/agentos/bridge/action";
  private static final String SESSION_TOKEN = "e2e-session-token";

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
    // 过滤器只认共享存储，故这里必须走同一个端口。
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));
  }

  /**
   * 以已认证会话发起 POST。
   *
   * @param url 路径
   * @param body 请求体
   * @param responseType 响应类型
   * @param <T> 响应类型
   * @return 响应
   */
  private <T> ResponseEntity<T> postAuthenticated(
      String url, Object body, Class<T> responseType) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN);
    return restTemplate.postForEntity(url, new HttpEntity<>(body, headers), responseType);
  }

  @Test
  @DisplayName("context 正常：返回语义子图与阶段列表")
  void contextSucceeds() {
    ResponseEntity<BridgeContextResponse> response = postAuthenticated(
        CONTEXT_URL,
        new BridgeContextRequest("t-1", "ws-a", "查询高风险客户订单", Map.of("customer_id", "C001")),
        BridgeContextResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().stages()).isNotEmpty();
    assertThat(response.getBody().workspaceId()).isEqualTo("ws-a");
  }

  @Test
  @DisplayName("context 任务为空：返回 400 与 TASK_REQUIRED")
  void contextBlankTaskReturns400() {
    ResponseEntity<Map> response = postAuthenticated(
        CONTEXT_URL, new BridgeContextRequest("t-1", "ws-a", "  ", Map.of()), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.TASK_REQUIRED.name());
  }

  @Test
  @DisplayName("context workspace 为空：返回 400 与 WORKSPACE_REQUIRED")
  void contextBlankWorkspaceReturns400() {
    ResponseEntity<Map> response = postAuthenticated(
        CONTEXT_URL, new BridgeContextRequest("t-1", "", "任务", Map.of()), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.WORKSPACE_REQUIRED.name());
  }

  @Test
  @DisplayName("context 无会话：返回 401，业务逻辑不执行")
  void contextWithoutSessionReturns401() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        CONTEXT_URL,
        new BridgeContextRequest("t-1", "ws-a", "任务", Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  @DisplayName("mcp 有真实后端工具（build_context）：返回成功")
  void mcpRegisteredToolSucceeds() {
    ResponseEntity<BridgeMcpResponse> response = postAuthenticated(
        MCP_URL,
        new BridgeMcpRequest("t-1", "build_context", Map.of("task", "查询客户")),
        BridgeMcpResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().success()).isTrue();
  }

  @Test
  @DisplayName("mcp 未知工具：返回 400 与 UNKNOWN_MCP_TOOL")
  void mcpUnknownToolReturns400() {
    ResponseEntity<Map> response = postAuthenticated(
        MCP_URL, new BridgeMcpRequest("t-1", "not_a_tool", Map.of()), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.UNKNOWN_MCP_TOOL.name());
  }

  @Test
  @DisplayName("action 无远程网关：显式失败 502，禁止本地回显成功")
  void actionWithoutGatewayFailsClosed() {
    ResponseEntity<Map> response = postAuthenticated(
        ACTION_URL,
        new BridgeActionRequest("t-1", "ChangeLevel", UUID.randomUUID().toString(), Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    assertThat(response.getBody())
        .containsEntry("code", AgentOsErrorCode.UPSTREAM_FAILURE.name());
  }

  @Test
  @DisplayName("action 幂等键重复：第二次返回 409 与 IDEMPOTENCY_CONFLICT")
  void actionDuplicateKeyReturns409() {
    String key = UUID.randomUUID().toString();
    BridgeActionRequest request = new BridgeActionRequest("t-1", "ChangeLevel", key, Map.of());

    postAuthenticated(ACTION_URL, request, BridgeActionResponse.class);
    ResponseEntity<Map> second = postAuthenticated(ACTION_URL, request, Map.class);

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.getBody())
        .containsEntry("code", AgentOsErrorCode.IDEMPOTENCY_CONFLICT.name());
  }

  @Test
  @DisplayName("action 缺幂等键：返回 400 而不是执行副作用")
  void actionMissingKeyReturns400() {
    ResponseEntity<Map> response = postAuthenticated(
        ACTION_URL, new BridgeActionRequest("t-1", "ChangeLevel", "", Map.of()), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.INVALID_REQUEST.name());
  }

  @Test
  @DisplayName("action 自报租户被忽略：同一会话用同键第二次必然冲突")
  void actionClientSuppliedTenantIsIgnored() {
    // 关键安全断言：请求体里换一个 tenantId 并不能切换租户。
    // 若自报值生效，两次调用的唯一约束前缀不同，第二次就会成功（即越权可写）。
    String key = UUID.randomUUID().toString();

    // 本用例 Spring 上下文未配置远端本体网关，首调执行 fail-closed 返回 502，
    // 但幂等键已按已认证租户落库；第二调换自报 tenant-b 若生效会再次走执行返回 502，
    // 若被忽略则同键冲突返回 409 —— 以此证明自报租户被忽略。
    ResponseEntity<Map> first = postAuthenticated(
        ACTION_URL, new BridgeActionRequest("tenant-a", "ChangeLevel", key, Map.of()),
        Map.class);
    ResponseEntity<Map> second = postAuthenticated(
        ACTION_URL, new BridgeActionRequest("tenant-b", "ChangeLevel", key, Map.of()),
        Map.class);

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    assertThat(first.getBody())
        .containsEntry("code", AgentOsErrorCode.UPSTREAM_FAILURE.name());
    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.getBody())
        .containsEntry("code", AgentOsErrorCode.IDEMPOTENCY_CONFLICT.name());
  }

  @Test
  @DisplayName("action 同一租户下同键第二次被拒")
  void actionSameKeySameTenantConflicts() {
    String key = UUID.randomUUID().toString();
    BridgeActionRequest request = new BridgeActionRequest("t-iso", "ChangeLevel", key, Map.of());

    postAuthenticated(ACTION_URL, request, BridgeActionResponse.class);
    ResponseEntity<Map> second = postAuthenticated(ACTION_URL, request, Map.class);

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.getBody())
        .containsEntry("code", AgentOsErrorCode.IDEMPOTENCY_CONFLICT.name());
  }
}
