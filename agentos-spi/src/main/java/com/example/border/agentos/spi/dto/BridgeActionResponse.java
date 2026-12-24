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

  /** 结果字段：后置校验判定。 */
  public static final String RESULT_VERDICT = "postcondition_verdict";

  /** 结果字段：回读到的实际值。 */
  public static final String RESULT_ACTUAL = "postcondition_actual";

  /** 结果字段：补偿结果。 */
  public static final String RESULT_COMPENSATION = "compensation_outcome";

  /** 结果字段：补偿说明。 */
  public static final String RESULT_COMPENSATION_DETAIL = "compensation_detail";

  /** 结果字段：等待审批时的审批单 id，调用方凭此走批准并执行链路。 */
  public static final String RESULT_APPROVAL_ID = "approval_id";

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
