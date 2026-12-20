// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\ActionCompensator.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.postcondition.CompensationRecord;

/**
 * 补偿端口。
 *
 * <p>为什么补偿在桥接层而不是上游引擎：补偿要撤销的是业务副作用，
 * 只有知道业务语义的一侧才能决定撤销什么。
 *
 * <p>实现必须幂等：同一幂等键的重复补偿不得二次执行。
 */
public interface ActionCompensator {

  /**
   * 补偿一次正向动作。
   *
   * @param tenantId 租户标识
   * @param actionId 被补偿的正向动作
   * @param idempotencyKey 正向动作的幂等键
   * @param compensationAction 补偿动作
   * @param reason 触发补偿的原因
   * @return 补偿记录
   */
  CompensationRecord compensate(
      String tenantId,
      String actionId,
      String idempotencyKey,
      String compensationAction,
      String reason);
}
