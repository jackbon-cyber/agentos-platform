// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\SemanticPlanner.java
package com.example.border.agentos.app.digitalemployee;

import io.github.itaudio.agentplatform.core.planning.TemplatePlanner;
import io.github.itaudio.agentplatform.spi.planning.ExecutionPlan;
import io.github.itaudio.agentplatform.spi.planning.PlanStep;
import io.github.itaudio.agentplatform.spi.planning.Planner;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 语义规划器：实现 agent-platform 既有 {@link Planner} 端口。
 *
 * <p>为什么必须是确定性映射而不是直接调 LLM：规划结果要可审计、可复现；
 * 关键词映射让 C001 这类已声明场景稳定生成同一计划，
 * 未知目标回退 {@link TemplatePlanner} 模板计划，LLM 规划将来可插在同一端口之后。
 */
public final class SemanticPlanner implements Planner {

  /** 客户 VIP 升级计划步骤标识（与 Stage 1 runtime 契约保持一致）。 */
  public static final List<String> VIP_UPGRADE_STEPS =
      List.of("checkApproval", "ChangeLevel", "crmSync", "readback");

  /** 触发 VIP 升级语义的关键词（小写匹配）。 */
  private static final Set<String> VIP_KEYWORDS = Set.of("vip", "升级", "changelevel", "等级");

  private final Planner fallback;

  /** 默认构造：回退模板规划器。 */
  public SemanticPlanner() {
    this(new TemplatePlanner());
  }

  /**
   * 构造规划器。
   *
   * @param fallback 未命中语义时的回退规划器（不可为空）
   */
  public SemanticPlanner(Planner fallback) {
    if (fallback == null) {
      throw new IllegalArgumentException("回退规划器不能为空");
    }
    this.fallback = fallback;
  }

  @Override
  public ExecutionPlan plan(PlanRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("规划请求不能为空");
    }
    if (!isVipUpgradeGoal(request.goal())) {
      return fallback.plan(request);
    }
    List<PlanStep> steps = VIP_UPGRADE_STEPS.stream()
        .map(stepId -> new PlanStep(stepId, stepId, "C001 VIP upgrade step: " + stepId))
        .toList();
    return new ExecutionPlan(
        "plan-" + UUID.randomUUID(),
        request.tenantId(),
        request.sessionId(),
        request.instructionId(),
        steps,
        Set.of(),
        0L);
  }

  /**
   * 是否为客户 VIP 升级目标。
   *
   * @param goal 任务目标原话
   * @return 命中 VIP 语义返回 {@code true}
   */
  public static boolean isVipUpgradeGoal(String goal) {
    if (goal == null || goal.isBlank()) {
      return false;
    }
    String lowered = goal.toLowerCase(Locale.ROOT);
    return VIP_KEYWORDS.stream().anyMatch(keyword -> lowered.contains(keyword.toLowerCase(Locale.ROOT)));
  }
}
