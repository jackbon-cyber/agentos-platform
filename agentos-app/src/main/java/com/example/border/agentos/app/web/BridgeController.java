// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\BridgeController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.dto.BridgeMcpResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 语义桥 REST 入口。
 *
 * <p>为什么控制器只做委托与租户覆盖：业务语义在上游，校验与映射在桥接层；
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
   * @param httpRequest HTTP 请求（携带已认证租户）
   * @return 上下文响应
   */
  @PostMapping("/context")
  public BridgeContextResponse context(
      @RequestBody BridgeContextRequest request, HttpServletRequest httpRequest) {
    return contextAdapter.build(withAuthenticatedTenant(request, httpRequest));
  }

  /**
   * 调用 MCP 工具。
   *
   * @param request 请求
   * @param httpRequest HTTP 请求
   * @return MCP 响应
   */
  @PostMapping("/mcp")
  public BridgeMcpResponse mcp(
      @RequestBody BridgeMcpRequest request, HttpServletRequest httpRequest) {
    String tenantId = authenticatedTenant(httpRequest);
    return mcpAdapter.call(new BridgeMcpRequest(
        tenantId, request.tool(), request.arguments()));
  }

  /**
   * 执行 Action。
   *
   * @param request 请求
   * @param httpRequest HTTP 请求
   * @return Action 响应
   */
  @PostMapping("/action")
  public BridgeActionResponse action(
      @RequestBody BridgeActionRequest request, HttpServletRequest httpRequest) {
    String tenantId = authenticatedTenant(httpRequest);
    return actionAdapter.execute(new BridgeActionRequest(
        tenantId, request.actionId(), request.idempotencyKey(), request.parameters()));
  }

  /**
   * 用已认证租户覆盖请求体中的值。
   *
   * <p>为什么要覆盖而不是校验一致：请求体是客户端可任意构造的，
   * 只要它还参与判定，就存在被伪造的可能；直接丢弃最安全。
   *
   * @param request 原始请求
   * @param httpRequest HTTP 请求
   * @return 覆盖租户后的请求
   */
  private BridgeContextRequest withAuthenticatedTenant(
      BridgeContextRequest request, HttpServletRequest httpRequest) {
    return new BridgeContextRequest(
        authenticatedTenant(httpRequest),
        request.workspaceId(),
        request.task(),
        request.parameters());
  }

  private String authenticatedTenant(HttpServletRequest httpRequest) {
    Object tenant = httpRequest.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (tenant == null) {
      // 过滤器未放行时会先行拒绝；走到这里说明装配有问题，必须失败而非放行。
      throw new IllegalStateException("请求缺少已认证租户");
    }
    return tenant.toString();
  }
}
