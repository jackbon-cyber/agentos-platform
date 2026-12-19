// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\BridgeControllerTest.java
package com.example.border.agentos.app.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 控制器协议测试。
 *
 * <p>为什么用 WebMvcTest：本类的职责只有「路径 + 反序列化 + 委托 + 错误映射」，
 * 不需要启动数据库；真实链路由端到端测试覆盖。
 */
@WebMvcTest(BridgeController.class)
class BridgeControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private OntologyContextAdapter contextAdapter;

  @MockBean
  private OntologyMcpAdapter mcpAdapter;

  @MockBean
  private OntologyActionAdapter actionAdapter;

  @Test
  @DisplayName("context 成功：返回 200 与映射后的字段")
  void contextReturns200() throws Exception {
    when(contextAdapter.build(any(BridgeContextRequest.class)))
        .thenReturn(new BridgeContextResponse(
            "ws-a", "ontology-v3", "2026-12-19T08:00:00Z",
            List.of("TASK_ANALYSIS"), List.of(), List.of(), List.of()));

    mockMvc.perform(post("/api/agentos/bridge/context")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"任务\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.workspaceId").value("ws-a"))
        .andExpect(jsonPath("$.modelVersion").value("ontology-v3"));
  }

  @Test
  @DisplayName("context 参数非法：返回 400 与错误码")
  void contextInvalidReturns400() throws Exception {
    when(contextAdapter.build(any(BridgeContextRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.TASK_REQUIRED));

    mockMvc.perform(post("/api/agentos/bridge/context")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TASK_REQUIRED"));
  }

  @Test
  @DisplayName("mcp 未知工具：返回 400 与 UNKNOWN_MCP_TOOL")
  void mcpUnknownToolReturns400() throws Exception {
    when(mcpAdapter.call(any(BridgeMcpRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.UNKNOWN_MCP_TOOL, "未知 MCP 工具: x"));

    mockMvc.perform(post("/api/agentos/bridge/mcp")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"tool\":\"x\",\"arguments\":{}}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNKNOWN_MCP_TOOL"));
  }

  @Test
  @DisplayName("action 未授权：返回 403 与 UNAUTHORIZED")
  void actionUnauthorizedReturns403() throws Exception {
    when(actionAdapter.execute(any(BridgeActionRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.UNAUTHORIZED));

    mockMvc.perform(post("/api/agentos/bridge/action")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"actionId\":\"ChangeLevel\","
                + "\"idempotencyKey\":\"k-1\",\"parameters\":{}}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }
}
