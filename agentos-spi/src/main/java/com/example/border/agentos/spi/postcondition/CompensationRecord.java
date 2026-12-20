// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\postcondition\CompensationRecord.java
package com.example.border.agentos.spi.postcondition;

import java.time.Instant;

/**
 * 一次补偿的记录。
 *
 * @param actionId 被补偿的正向动作
 * @param idempotencyKey 正向动作的幂等键，补偿据此去重
 * @param compensationAction 执行的补偿动作
 * @param outcome 补偿结果
 * @param detail 结果说明或失败原因
 * @param createdAt 记录时间
 */
public record CompensationRecord(
    String actionId,
    String idempotencyKey,
    String compensationAction,
    CompensationOutcome outcome,
    String detail,
    Instant createdAt) {

  /** 补偿结果。 */
  public enum CompensationOutcome {

    /** 补偿成功执行。 */
    COMPENSATED,

    /** 补偿执行失败：必须与正向动作失败一起被看到。 */
    FAILED,

    /** 该幂等键此前已补偿过，本次未重复执行。 */
    ALREADY_COMPENSATED
  }
}
