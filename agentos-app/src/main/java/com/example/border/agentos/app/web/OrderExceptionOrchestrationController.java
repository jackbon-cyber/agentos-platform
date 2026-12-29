package com.example.border.agentos.app.web;

import com.example.border.agentos.app.config.OntologyHttpGateway;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FDE 控制面编排入口。
 *
 * <p>为什么由控制面推导租户并覆盖请求体：请求体中的租户字段可由客户端任意伪造，
 * 直接丢弃才不会形成跨租户越权。所有业务执行委托语义后端，控制面不做本地占位。
 */
@RestController
@ConditionalOnBean(OntologyHttpGateway.class)
@RequestMapping("/api/agentos/orchestration/order-exception")
public class OrderExceptionOrchestrationController {

  /** 租户请求字段。 */
  private static final String TENANT_FIELD = "tenant";

  /** 任务请求字段。 */
  private static final String TASK_FIELD = "task";

  /** 默认任务描述。 */
  private static final String DEFAULT_TASK = "订单异常处理";

  private final OntologyHttpGateway gateway;

  /**
   * 构造编排控制器。
   *
   * @param gateway 语义后端 HTTP 网关
   */
  public OrderExceptionOrchestrationController(OntologyHttpGateway gateway) {
    this.gateway = gateway;
  }

  /**
   * 编排语义上下文构建。
   *
   * @param body 请求体（task 可选）
   * @param request HTTP 请求（含已认证租户）
   * @return 语义后端返回的上下文
   */
  @PostMapping("/context")
  public Map<String, Object> context(
      @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
    String tenant = authenticatedTenant(request);
    String task = body == null ? DEFAULT_TASK
        : String.valueOf(body.getOrDefault(TASK_FIELD, DEFAULT_TASK));
    return call(() -> gateway.buildContext(tenant, task));
  }

  /**
   * 编排订单异常受控动作，透传幂等键与已验证主体身份。
   *
   * @param body 动作请求体（action_id、idempotency_key 及业务参数）
   * @param request HTTP 请求（含已认证租户）
   * @return 语义后端真实执行与回读验证结果
   */
  @PostMapping("/action")
  public Map<String, Object> action(
      @RequestBody Map<String, Object> body, HttpServletRequest request) {
    String tenant = authenticatedTenant(request);
    return call(() -> gateway.executeAction(tenant, body));
  }

  /** 统一将网关失败映射为 502，禁止静默降级。 */
  private static Map<String, Object> call(java.util.concurrent.Callable<Map<String, Object>> action) {
    try {
      return action.call();
    } catch (RuntimeException exception) {
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    } catch (Exception exception) {
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    }
  }

  /** 从过滤器属性读取已认证租户，不采信请求体中的租户声明。 */
  private static String authenticatedTenant(HttpServletRequest request) {
    Object tenant = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (tenant == null) {
      throw new IllegalStateException("请求缺少已认证租户");
    }
    return tenant.toString();
  }
}
