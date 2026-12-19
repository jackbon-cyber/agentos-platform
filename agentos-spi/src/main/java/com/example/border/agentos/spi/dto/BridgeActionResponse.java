// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeActionResponse.java
package com.example.border.agentos.spi.dto;

import java.util.Map;

/**
 * Action 执行响应。
 *
 * @param actionId 动作标识
 * @param status 执行状态
 * @param result 执行结果
 */
public record BridgeActionResponse(String actionId, String status, Map<String, Object> result) {

  /** 已执行。 */
  public static final String STATUS_EXECUTED = "EXECUTED";

  public BridgeActionResponse {
    result = result == null ? Map.of() : Map.copyOf(result);
  }

  /**
   * 构造成功响应。
   *
   * @param actionId 动作标识
   * @param result 执行结果
   * @return 响应
   */
  public static BridgeActionResponse executed(String actionId, Map<String, Object> result) {
    return new BridgeActionResponse(actionId, STATUS_EXECUTED, result);
  }
}
