// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\BridgeController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 语义桥 REST 入口。
 *
 * <p>为什么控制器只做委托：业务语义在上游，校验与映射在桥接层；
 * 控制器若再写分支，就会成为第三份口径。
 */
@RestController
@RequestMapping("/api/agentos/bridge")
public class BridgeController {

  private final OntologyContextAdapter contextAdapter;
  private final OntologyMcpAdapter mcpAdapter;
  private final OntologyActionAdapter actionAdapter;

  /**
   * 构造控制器。
   *
   * @param contextAdapter 上下文适配器
   * @param mcpAdapter MCP 适配器
   * @param actionAdapter Action 适配器
   */
  public BridgeController(
      OntologyContextAdapter contextAdapter,
      OntologyMcpAdapter mcpAdapter,
      OntologyActionAdapter actionAdapter) {
    this.contextAdapter = contextAdapter;
    this.mcpAdapter = mcpAdapter;
    this.actionAdapter = actionAdapter;
  }

  /**
   * 构建语义上下文。
   *
   * @param request 请求
   * @return 上下文响应
   */
  @PostMapping("/context")
  public BridgeContextResponse context(@RequestBody BridgeContextRequest request) {
    return contextAdapter.build(request);
  }

  /**
   * 调用 MCP 工具。
   *
   * @param request 请求
   * @return MCP 响应
   */
  @PostMapping("/mcp")
  public BridgeMcpResponse mcp(@RequestBody BridgeMcpRequest request) {
    return mcpAdapter.call(request);
  }

  /**
   * 执行 Action。
   *
   * @param request 请求
   * @return Action 响应
   */
  @PostMapping("/action")
  public BridgeActionResponse action(@RequestBody BridgeActionRequest request) {
    return actionAdapter.execute(request);
  }
}
