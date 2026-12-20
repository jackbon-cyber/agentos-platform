// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\postcondition\PostconditionVerdict.java
package com.example.border.agentos.spi.postcondition;

/**
 * 后置校验判定结论。
 *
 * <p>为什么用枚举而不是布尔：
 * 「未配置规则」与「校验通过」在布尔下都是 {@code true}，
 * 而那恰恰是评估报告里的风险点——没校验被读成了校验通过。
 */
public enum PostconditionVerdict {

  /** 回读状态与期望一致。 */
  VERIFIED,

  /** 回读状态存在但与期望不符。 */
  MISMATCH,

  /** 规则要求状态存在，但回读不到。 */
  ABSENT,

  /** 该动作没有回查规则：成功但未校验，绝不等同于已验证。 */
  NOT_CONFIGURED;

  /**
   * 是否可视为校验通过。
   *
   * <p>注意 {@code NOT_CONFIGURED} 不属于通过：动作本身可以成功，
   * 但不能声称结果已被验证。
   *
   * @return 仅 {@code VERIFIED} 返回 {@code true}
   */
  public boolean verified() {
    return this == VERIFIED;
  }
}
