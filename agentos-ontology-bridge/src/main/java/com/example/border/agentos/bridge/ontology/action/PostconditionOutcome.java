// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\PostconditionOutcome.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.postcondition.CompensationRecord;
import com.example.border.agentos.spi.postcondition.PostconditionVerdict;

/**
 * 后置校验的最终结果。
 *
 * @param verdict 判定结论
 * @param actualValue 回读到的实际值；不存在时为 {@code null}
 * @param compensation 补偿记录；未补偿时为 {@code null}
 */
public record PostconditionOutcome(
    PostconditionVerdict verdict, String actualValue, CompensationRecord compensation) {

  /**
   * 是否需要把动作视为失败。
   *
   * <p>为什么 {@code NOT_CONFIGURED} 不算失败：没有规则时动作本身是成功的，
   * 只是结果未被验证。把它判失败会让所有未配置规则的动作立刻不可用。
   *
   * @return 判定为不符或缺失时返回 {@code true}
   */
  public boolean failed() {
    return verdict == PostconditionVerdict.MISMATCH || verdict == PostconditionVerdict.ABSENT;
  }

  /**
   * 补偿是否失败。
   *
   * <p>单独暴露是为了让调用方无法只看见主判定而忽略补偿失败。
   *
   * @return 补偿存在且失败时返回 {@code true}
   */
  public boolean compensationFailed() {
    return compensation != null
        && compensation.outcome() == CompensationRecord.CompensationOutcome.FAILED;
  }
}
