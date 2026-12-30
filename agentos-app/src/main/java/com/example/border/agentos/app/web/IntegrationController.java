// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\IntegrationController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.fde.IntegrationHubService;
import com.example.border.agentos.app.security.SessionTenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 企业集成中心接口：连接器登记与真实连通性探测。 */
@RestController
@RequestMapping("/api/agentos/integrations")
public class IntegrationController {

  private final IntegrationHubService integrationHubService;

  public IntegrationController(IntegrationHubService integrationHubService) {
    this.integrationHubService = integrationHubService;
  }

  /** 登记连接器（凭据只存引用名）。 */
  @PostMapping("/connectors")
  public ResponseEntity<IntegrationHubService.Connector> register(
      @RequestBody IntegrationHubService.Connector connector, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(integrationHubService.register(tenant(servletRequest), connector));
  }

  /** 列出本租户连接器。 */
  @GetMapping("/connectors")
  public ResponseEntity<List<IntegrationHubService.Connector>> list(
      HttpServletRequest servletRequest) {
    return ResponseEntity.ok(integrationHubService.list(tenant(servletRequest)));
  }

  /** 注销连接器。 */
  @DeleteMapping("/connectors/{connectorId}")
  public ResponseEntity<Void> delete(
      @PathVariable String connectorId, HttpServletRequest servletRequest) {
    integrationHubService.delete(tenant(servletRequest), connectorId);
    return ResponseEntity.noContent().build();
  }

  /** 真实 HTTP 连通性探测。 */
  @PostMapping("/connectors/{connectorId}/probe")
  public ResponseEntity<IntegrationHubService.ProbeResult> probe(
      @PathVariable String connectorId, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(integrationHubService.probe(tenant(servletRequest), connectorId));
  }

  private String tenant(HttpServletRequest request) {
    Object value = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (value == null) {
      throw new IllegalStateException("请求缺少已认证租户");
    }
    return value.toString();
  }
}
