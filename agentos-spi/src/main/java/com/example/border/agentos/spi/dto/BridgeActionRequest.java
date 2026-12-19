// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeActionRequest.java
package com.example.border.agentos.spi.dto;

import java.util.Map;

/**
 * Action 执行请求。
 *
 * @param tenantId 租户标识
 * @param actionId 动作标识
 * @param idempotencyKey 幂等键
 * @param parameters 动作参数
 */
public record BridgeActionRequest(
    String tenantId, String actionId, String idempotencyKey, Map<String, Object> parameters) {

  public BridgeActionRequest {
    parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
  }
}
