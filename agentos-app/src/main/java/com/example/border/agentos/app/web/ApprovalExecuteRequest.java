// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ApprovalExecuteRequest.java
package com.example.border.agentos.app.web;

import java.util.Map;

/**
 * 批准并执行请求体。
 *
 * <p>为什么不带租户与审批人：租户由已认证会话决定，审批人即会话操作者；
 * 请求体自报的身份一律不采信，与 {@code BridgeController} 的租户覆盖同一纪律。
 *
 * @param actionId 动作标识，须与审批单对应动作一致
 * @param idempotencyKey 本次执行的幂等键，须区别于首次提交时的请求，
 *     防止批准并执行被重复调用造成重复副作用
 * @param parameters 动作参数
 */
public record ApprovalExecuteRequest(
    String actionId, String idempotencyKey, Map<String, Object> parameters) {

  public ApprovalExecuteRequest {
    parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
  }
}
