// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\HealthController.java
package com.example.border.agentos.app.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康探针。
 *
 * <p>为什么需要它：就绪探测（部署、联调脚本、编排平台）必须有一个
 * 幂等的 GET 端点。用业务端点代替会让探测依赖请求方法与参数，
 * 也会在探测时产生真实业务副作用。
 */
@RestController
@RequestMapping("/api/agentos")
public class HealthController {

  /**
   * 返回服务健康状态。
   *
   * @return 固定状态文本
   */
  @GetMapping("/health")
  public HealthStatus health() {
    return new HealthStatus("UP", "agentos-app");
  }

  /**
   * 健康状态。
   *
   * @param status 状态
   * @param component 组件名
   */
  public record HealthStatus(String status, String component) {}
}
