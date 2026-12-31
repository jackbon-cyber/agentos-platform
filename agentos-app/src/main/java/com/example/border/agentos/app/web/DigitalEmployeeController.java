// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\DigitalEmployeeController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.digitalemployee.DigitalEmployeeRuntime;
import com.example.border.agentos.app.security.SessionTenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数字员工 C001 总驱动入口：租户只取已认证上下文，绝不采信请求体。
 *
 * <p>仅在 {@code agentos.digital-employee.enabled=true} 时注册，避免影响既有控制面契约。
 */
@RestController
@ConditionalOnBean(DigitalEmployeeRuntime.class)
@RequestMapping("/api/agentos/digital-employee")
public class DigitalEmployeeController {

  private final DigitalEmployeeRuntime runtime;

  /**
   * 构造控制器。
   *
   * @param runtime 数字员工运行时
   */
  public DigitalEmployeeController(DigitalEmployeeRuntime runtime) {
    this.runtime = runtime;
  }

  /**
   * 执行或续跑 C001 VIP 升级任务。
   *
   * @param body 任务请求体
   * @param request HTTP 请求（含已认证租户）
   * @return 九步执行轨迹与任务状态
   */
  @PostMapping("/c001")
  public Map<String, Object> executeC001(
      @RequestBody Map<String, Object> body, HttpServletRequest request) {
    String tenant = String.valueOf(request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE));
    return runtime.execute(
        tenant,
        String.valueOf(body.get("task_id")),
        String.valueOf(body.getOrDefault("customer_code", "C001")),
        String.valueOf(body.get("idempotency_key")),
        body,
        Boolean.TRUE.equals(body.get("approval_granted")),
        Boolean.TRUE.equals(body.get("simulate_verification_failure")));
  }
}
