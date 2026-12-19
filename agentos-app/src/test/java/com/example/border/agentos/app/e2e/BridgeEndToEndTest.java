// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\BridgeEndToEndTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 后端端到端测试：真实 HTTP 入口 + 真实 PostgreSQL。
 *
 * <p>为什么不用 mock：本测试要证明的是「装配是否真的成网」——
 * 控制器到适配器到上游到数据库的整条链路。任何一处接错，单元测试都不会发现。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BridgeEndToEndTest {

  @Autowired
  private TestRestTemplate restTemplate;

  private static final String CONTEXT_URL = "/api/agentos/bridge/context";
  private static final String MCP_URL = "/api/agentos/bridge/mcp";
  private static final String ACTION_URL = "/api/agentos/bridge/action";

  @Test
  @DisplayName("context 正常：返回语义子图与阶段列表")
  void contextSucceeds() {
    ResponseEntity<BridgeContextResponse> response = restTemplate.postForEntity(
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
    ResponseEntity<Map> response = restTemplate.postForEntity(
        CONTEXT_URL,
        new BridgeContextRequest("t-1", "ws-a", "  ", Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.TASK_REQUIRED.name());
  }

  @Test
  @DisplayName("context workspace 为空：返回 400 与 WORKSPACE_REQUIRED")
  void contextBlankWorkspaceReturns400() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        CONTEXT_URL,
        new BridgeContextRequest("t-1", "", "任务", Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.WORKSPACE_REQUIRED.name());
  }

  @Test
  @DisplayName("mcp 已注册工具：返回成功")
  void mcpRegisteredToolSucceeds() {
    ResponseEntity<BridgeMcpResponse> response = restTemplate.postForEntity(
        MCP_URL,
        new BridgeMcpRequest("t-1", "list_object_types", Map.of()),
        BridgeMcpResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().success()).isTrue();
  }

  @Test
  @DisplayName("mcp 未知工具：返回 400 与 UNKNOWN_MCP_TOOL")
  void mcpUnknownToolReturns400() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        MCP_URL,
        new BridgeMcpRequest("t-1", "not_a_tool", Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.UNKNOWN_MCP_TOOL.name());
  }

  @Test
  @DisplayName("action 成功：返回 EXECUTED")
  void actionSucceeds() {
    ResponseEntity<BridgeActionResponse> response = restTemplate.postForEntity(
        ACTION_URL,
        new BridgeActionRequest("t-1", "ChangeLevel", UUID.randomUUID().toString(), Map.of()),
        BridgeActionResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().status()).isEqualTo(BridgeActionResponse.STATUS_EXECUTED);
  }

  @Test
  @DisplayName("action 幂等键重复：第二次返回 409 与 IDEMPOTENCY_CONFLICT")
  void actionDuplicateKeyReturns409() {
    String key = UUID.randomUUID().toString();
    BridgeActionRequest request =
        new BridgeActionRequest("t-1", "ChangeLevel", key, Map.of());

    restTemplate.postForEntity(ACTION_URL, request, BridgeActionResponse.class);
    ResponseEntity<Map> second = restTemplate.postForEntity(ACTION_URL, request, Map.class);

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.getBody())
        .containsEntry("code", AgentOsErrorCode.IDEMPOTENCY_CONFLICT.name());
  }

  @Test
  @DisplayName("action 缺幂等键：返回 400 而不是执行副作用")
  void actionMissingKeyReturns400() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        ACTION_URL,
        new BridgeActionRequest("t-1", "ChangeLevel", "", Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.INVALID_REQUEST.name());
  }

  @Test
  @DisplayName("action 无租户：返回 403 与 UNAUTHORIZED")
  void actionWithoutTenantReturns403() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        ACTION_URL,
        new BridgeActionRequest("", "ChangeLevel", UUID.randomUUID().toString(), Map.of()),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).containsEntry("code", AgentOsErrorCode.UNAUTHORIZED.name());
  }

  @Test
  @DisplayName("action 跨租户：同一幂等键在另一个租户下仍可执行")
  void actionSameKeyDifferentTenantSucceeds() {
    // 这条断言证明 tenant_id 确实从请求体传到了数据库会话变量：
    // 若丢失，唯一约束会以空串为前缀，第二个租户会被误判为重复。
    String key = UUID.randomUUID().toString();

    ResponseEntity<BridgeActionResponse> first = restTemplate.postForEntity(
        ACTION_URL, new BridgeActionRequest("t-a", "ChangeLevel", key, Map.of()),
        BridgeActionResponse.class);
    ResponseEntity<BridgeActionResponse> second = restTemplate.postForEntity(
        ACTION_URL, new BridgeActionRequest("t-b", "ChangeLevel", key, Map.of()),
        BridgeActionResponse.class);

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(second.getBody().status()).isEqualTo(BridgeActionResponse.STATUS_EXECUTED);
  }

  @Test
  @DisplayName("action 跨租户隔离：同一租户下同键第二次被拒")
  void actionSameKeySameTenantConflicts() {
    String key = UUID.randomUUID().toString();
    BridgeActionRequest request =
        new BridgeActionRequest("t-iso", "ChangeLevel", key, Map.of());

    restTemplate.postForEntity(ACTION_URL, request, BridgeActionResponse.class);
    ResponseEntity<Map> second = restTemplate.postForEntity(ACTION_URL, request, Map.class);

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.getBody())
        .containsEntry("code", AgentOsErrorCode.IDEMPOTENCY_CONFLICT.name());
  }

}
