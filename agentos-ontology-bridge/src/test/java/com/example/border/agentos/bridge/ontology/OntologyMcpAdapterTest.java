// d:\myproject\agentos-platform\agentos-ontology-bridge\src\test\java\com\example\border\agentos\bridge\ontology\OntologyMcpAdapterTest.java
package com.example.border.agentos.bridge.ontology;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MCP 适配器测试。
 *
 * <p>为什么使用真实的 {@link McpServer} 而非 mock：本适配器的价值就在于
 * 与上游工具集合保持同源；mock 掉它就无法发现工具名漂移。
 */
class OntologyMcpAdapterTest {

  /** 最小业务服务替身：只回显参数，用于验证协议适配。 */
  private static final class StubBusinessService implements BusinessService {
    @Override
    public ContextPackage buildContext(Map<String, Object> arguments) {
      return new ContextPackage(
          String.valueOf(arguments.getOrDefault("workspace_id", "ws-a")),
          List.of("TASK_ANALYSIS"),
          "ontology-v3",
          Instant.parse("2026-12-19T08:00:00Z"),
          List.of(),
          List.of(),
          List.of());
    }

    @Override
    public com.example.border.platform.action.ActionOutcome executeAction(
        Map<String, Object> arguments) {
      throw new UnsupportedOperationException("本测试不覆盖 Action");
    }
  }

  private OntologyMcpAdapter adapter() {
    return new OntologyMcpAdapter(new McpServer(new StubBusinessService()));
  }

  @Test
  @DisplayName("已注册工具：返回 success=true 且数据非空")
  void registeredToolSucceeds() {
    BridgeMcpResponse response = adapter().call(
        new BridgeMcpRequest("t-1", "build_context", Map.of("workspace_id", "ws-a", "task", "任务")));

    assertThat(response.success()).isTrue();
    assertThat(response.data()).isNotNull();
  }

  @Test
  @DisplayName("未知工具：抛 UNKNOWN_MCP_TOOL 而不是返回空结果")
  void unknownToolRejected() {
    assertThatThrownBy(() -> adapter().call(
        new BridgeMcpRequest("t-1", "unknown_tool", Map.of())))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.UNKNOWN_MCP_TOOL);
  }

  @Test
  @DisplayName("工具名来自上游常量：有后端的成功、无后端的显式拒绝，不回显冒充")
  void toolNamesComeFromUpstreamConstant() {
    // 为何这样断言：如果适配器自己维护一份工具名，上游增删工具时两侧必然漂移。
    // 当前真实后端仅 build_context/execute_action；其余标准工具名已知但无后端，
    // 必须显式拒绝而不是参数回显成功。
    OntologyMcpAdapter adapter = adapter();
    BridgeMcpResponse response = adapter.call(
        new BridgeMcpRequest("t-1", "build_context", Map.of("workspace_id", "ws-a", "task", "任务")));
    assertThat(response.success()).isTrue();
    for (String tool : McpServer.STANDARD_TOOLS) {
      if ("build_context".equals(tool) || "execute_action".equals(tool)) {
        continue;
      }
      assertThatThrownBy(() -> adapter.call(
          new BridgeMcpRequest("t-1", tool, Map.of("workspace_id", "ws-a", "task", "任务"))))
          .isInstanceOf(BridgeException.class)
          .extracting(e -> ((BridgeException) e).errorCode())
          .isEqualTo(AgentOsErrorCode.UNKNOWN_MCP_TOOL);
    }
  }
}
