// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\postcondition\PostconditionRule.java
package com.example.border.agentos.spi.postcondition;

/**
 * 后置校验规则：动作执行后应当回读到什么状态。
 *
 * <p>为什么期望值是字符串而不是强类型：
 * 状态来自异构业务系统（ERP 字段、MES 状态、REST 响应），
 * 平台无法为它们定义统一类型；比较语义（相等、忽略大小写）由实现决定并在文档中声明。
 *
 * @param actionId 动作标识，规则按动作绑定
 * @param stateKey 业务状态键，回读时的定位依据
 * @param expectedValue 期望值；为 {@code null} 时只要求状态存在
 * @param requirePresent 是否要求状态必须存在
 * @param compensationAction 校验失败时执行的补偿动作；为 {@code null} 表示不补偿
 */
public record PostconditionRule(
    String actionId,
    String stateKey,
    String expectedValue,
    boolean requirePresent,
    String compensationAction) {

  public PostconditionRule {
    if (actionId == null || actionId.isBlank()) {
      throw new IllegalArgumentException("动作标识不能为空");
    }
    if (stateKey == null || stateKey.isBlank()) {
      throw new IllegalArgumentException("状态键不能为空");
    }
  }

  /**
   * 是否配置了补偿。
   *
   * @return 有补偿动作时返回 {@code true}
   */
  public boolean hasCompensation() {
    return compensationAction != null && !compensationAction.isBlank();
  }

  /**
   * 判断回读到的实际值是否满足期望。
   *
   * <p>为什么用 {@code Objects.equals} 而不是忽略大小写：
   * 状态值来自业务主键与枚举，大小写通常是语义的一部分；
   * 放宽比较会把 {@code Open} 与 {@code OPEN} 当成同一状态，掩盖真实差异。
   *
   * @param actualValue 回读到的实际值
   * @return 满足返回 {@code true}
   */
  public boolean matches(String actualValue) {
    if (expectedValue == null) {
      return actualValue != null;
    }
    return expectedValue.equals(actualValue);
  }
}
