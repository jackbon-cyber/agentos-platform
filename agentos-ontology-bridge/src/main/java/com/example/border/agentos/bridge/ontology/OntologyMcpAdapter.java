// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\OntologyMcpAdapter.java
package com.example.border.agentos.bridge.ontology;

import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import com.example.border.agentos.spi.dto.BridgeRequestValidator;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.agent.mcp.McpResult;
import com.example.border.platform.agent.mcp.McpServer;

/**
 * MCP 能力适配器。
 *
 * <p>为什么不自己维护工具清单：上游 {@link McpServer} 的
 * {@code STANDARD_TOOLS} 是工具集合的唯一来源；适配器只做协议翻译与错误归一化。
 */
public class OntologyMcpAdapter {

  private final McpServer mcpServer;

  /**
   * 构造适配器。
   *
   * @param mcpServer 上游 MCP 服务
   */
  public OntologyMcpAdapter(McpServer mcpServer) {
    if (mcpServer == null) {
      throw new IllegalArgumentException("MCP 服务不能为空");
    }
    this.mcpServer = mcpServer;
  }

  /**
   * 调用 MCP 工具。
   *
   * @param request 桥接请求
   * @return 桥接响应
   * @throws BridgeException 参数非法、工具未知或上游失败
   */
  public BridgeMcpResponse call(BridgeMcpRequest request) {
    BridgeRequestValidator.validateMcp(request);

    McpResult result;
    try {
      result = mcpServer.call(request.tool(), request.arguments());
    } catch (RuntimeException exception) {
      // 上游对未知工具抛的是带工具名的运行时异常；归一化成稳定错误码，
      // 前端才能据此渲染可读提示而不是吞掉一段堆栈。
      throw new BridgeException(
          AgentOsErrorCode.UNKNOWN_MCP_TOOL,
          "未知 MCP 工具: " + request.tool());
    }
    return new BridgeMcpResponse(result.success(), result.data());
  }
}
