// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\EvaluationDashboardController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.fde.EvaluationDashboardService;
import com.example.border.agentos.app.security.SessionTenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 统一评估看板接口：租户只由会话决定，忽略客户端自报租户。 */
@RestController
@RequestMapping("/api/agentos/evaluation")
public class EvaluationDashboardController {

  private final EvaluationDashboardService dashboardService;

  public EvaluationDashboardController(EvaluationDashboardService dashboardService) {
    this.dashboardService = dashboardService;
  }

  /**
   * 本租户评估看板（artifactId 可选，给了必须给 environment）。
   *
   * @param artifactId 制品标识（可选）
   * @param environmentName 环境（artifactId 非空时必填）
   * @param servletRequest 当前请求（取会话租户）
   * @return 聚合看板
   */
  @GetMapping("/dashboard")
  public ResponseEntity<EvaluationDashboardService.EvaluationDashboard> dashboard(
      @RequestParam(required = false) String artifactId,
      @RequestParam(required = false) String environment,
      HttpServletRequest servletRequest) {
    Object tenant = servletRequest.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    String tenantId = tenant == null ? "" : tenant.toString();
    return ResponseEntity.ok(dashboardService.dashboard(
        tenantId, artifactId,
        EvaluationDashboardService.requireEnvironment(artifactId, environment)));
  }
}
