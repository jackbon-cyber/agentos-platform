// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\EvalLabController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.fde.EvalLabService;
import com.example.border.agentos.app.security.SessionTenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Evaluation Lab 接口。
 *
 * <p>租户只由会话决定：请求体自报租户一律忽略，避免伪造跨租户读取。
 */
@RestController
@RequestMapping("/api/agentos/eval-lab")
public class EvalLabController {

  private final EvalLabService evalLabService;

  public EvalLabController(EvalLabService evalLabService) {
    this.evalLabService = evalLabService;
  }

  /** 提交评估运行。 */
  @PostMapping("/runs")
  public ResponseEntity<EvalLabService.EvalRunRecord> run(
      @RequestBody EvalLabService.EvalRunRequest request, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(evalLabService.run(tenant(servletRequest), request));
  }

  /** 列出本租户运行记录。 */
  @GetMapping("/runs")
  public ResponseEntity<List<EvalLabService.EvalRunRecord>> list(HttpServletRequest servletRequest) {
    return ResponseEntity.ok(evalLabService.list(tenant(servletRequest)));
  }

  /** 按运行标识取详情（跨租户统一 404）。 */
  @GetMapping("/runs/{runId}")
  public ResponseEntity<EvalLabService.EvalRunRecord> get(
      @PathVariable String runId, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(evalLabService.get(tenant(servletRequest), runId));
  }

  private String tenant(HttpServletRequest request) {
    Object value = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (value == null) {
      throw new IllegalStateException("请求缺少已认证租户");
    }
    return value.toString();
  }
}
