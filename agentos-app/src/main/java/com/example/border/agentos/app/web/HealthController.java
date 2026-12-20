// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\HealthController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康探针。
 *
 * <p>为什么需要它：就绪探测（部署、联调脚本、编排平台）必须有一个
 * 幂等的 GET 端点。用业务端点代替会让探测依赖请求方法与参数，
 * 也会在探测时产生真实业务副作用。
 *
 * <p>为什么把认证模式放进健康响应：演示模式不校验凭据。
 * 若这个事实只存在于启动日志里，一个误配的生产环境看起来和正常环境一模一样。
 * 探测方与运维能直接看到 {@code idpMode}，才能发现「以为接了 IdP 其实没有」。
 */
@RestController
@RequestMapping("/api/agentos")
public class HealthController {

  private final IdpAuthenticator idpAuthenticator;

  /**
   * 构造控制器。
   *
   * @param idpAuthenticator IdP 认证端口，用于报告当前模式
   */
  public HealthController(IdpAuthenticator idpAuthenticator) {
    this.idpAuthenticator = idpAuthenticator;
  }

  /**
   * 返回服务健康状态。
   *
   * @return 状态、组件名与认证模式
   */
  @GetMapping("/health")
  public HealthStatus health() {
    return new HealthStatus("UP", "agentos-app", idpAuthenticator.describe());
  }

  /**
   * 健康状态。
   *
   * @param status 状态
   * @param component 组件名
   * @param idpMode 当前认证模式说明
   */
  public record HealthStatus(String status, String component, String idpMode) {}
}
