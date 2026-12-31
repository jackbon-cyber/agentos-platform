// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\AutonomyLevel.java
package com.example.border.agentos.app.digitalemployee;

/**
 * 数字员工自主等级：L1 辅助、L2 半自动、L3 自主。
 *
 * <p>为什么用枚举而非自由字符串：审批门禁逻辑只能依赖三个稳定语义，
 * 字符串会让 {@code "l1"} 与 {@code "L1"} 分叉成两种行为。
 */
public enum AutonomyLevel {

  /** L1：每个动作都要人工审批。 */
  L1_ASSISTED,
  /** L2：按资格判定决定是否需要审批。 */
  L2_SEMI_AUTONOMOUS,
  /** L3：自主执行（资格判定也不要求审批）。 */
  L3_AUTONOMOUS;

  /**
   * 本等级下是否需要审批。
   *
   * @param eligibilityRequiresApproval 资格函数是否要求审批
   * @return 需要审批返回 {@code true}
   */
  public boolean requiresApproval(boolean eligibilityRequiresApproval) {
    return switch (this) {
      case L1_ASSISTED -> true;
      case L2_SEMI_AUTONOMOUS -> eligibilityRequiresApproval;
      case L3_AUTONOMOUS -> false;
    };
  }
}
