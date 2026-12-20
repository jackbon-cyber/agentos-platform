// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\ActionPostconditionGuard.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.postcondition.CompensationRecord;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import com.example.border.agentos.spi.postcondition.PostconditionVerdict;
import java.time.Instant;
import java.util.Optional;

/**
 * 动作后置校验守卫：执行后回读业务状态，不符则补偿。
 *
 * <p>为什么校验必须看回读结果而不是执行返回值：
 * 下游返回 200 只说明请求被接收，异步处理、业务规则丢弃、写错对象都不会体现在返回值里。
 *
 * <p>为什么补偿失败不改写主判定：
 * 「动作失败」与「补偿也失败」是两个都必须被看到的结论，
 * 把后者折叠进前者会让人以为已经恢复到了执行前的状态。
 */
public class ActionPostconditionGuard {

  private final PostconditionRuleRegistry ruleRegistry;
  private final BusinessStateReader stateReader;
  private final ActionCompensator compensator;

  /**
   * 构造守卫。
   *
   * @param ruleRegistry 规则来源
   * @param stateReader 业务状态回读
   * @param compensator 补偿执行
   */
  public ActionPostconditionGuard(
      PostconditionRuleRegistry ruleRegistry,
      BusinessStateReader stateReader,
      ActionCompensator compensator) {
    if (ruleRegistry == null || stateReader == null || compensator == null) {
      throw new IllegalArgumentException("守卫组件不能为空");
    }
    this.ruleRegistry = ruleRegistry;
    this.stateReader = stateReader;
    this.compensator = compensator;
  }

  /**
   * 执行后置校验。
   *
   * @param request 已执行的动作请求
   * @return 判定与补偿结果
   */
  public PostconditionOutcome verify(BridgeActionRequest request) {
    Optional<PostconditionRule> found = ruleRegistry.find(request.tenantId(), request.actionId());
    if (found.isEmpty()) {
      // 必须显式标注未校验：默认通过正是评估报告里的风险点。
      return new PostconditionOutcome(PostconditionVerdict.NOT_CONFIGURED, null, null);
    }

    PostconditionRule rule = found.get();
    Optional<String> actual = stateReader.read(request.tenantId(), rule.stateKey());

    if (actual.isEmpty()) {
      PostconditionVerdict verdict =
          rule.requirePresent() ? PostconditionVerdict.ABSENT : PostconditionVerdict.VERIFIED;
      return new PostconditionOutcome(
          verdict, null, compensateIfNeeded(request, rule, verdict, null));
    }

    String actualValue = actual.get();
    PostconditionVerdict verdict =
        rule.matches(actualValue) ? PostconditionVerdict.VERIFIED : PostconditionVerdict.MISMATCH;
    return new PostconditionOutcome(
        verdict, actualValue, compensateIfNeeded(request, rule, verdict, actualValue));
  }

  /**
   * 判定失败且配置了补偿时才补偿。
   *
   * @param request 动作请求
   * @param rule 回查规则
   * @param verdict 判定
   * @param actualValue 实际值，可为 {@code null}
   * @return 补偿记录；未补偿时为 {@code null}
   */
  private CompensationRecord compensateIfNeeded(
      BridgeActionRequest request,
      PostconditionRule rule,
      PostconditionVerdict verdict,
      String actualValue) {
    boolean failed =
        verdict == PostconditionVerdict.MISMATCH || verdict == PostconditionVerdict.ABSENT;
    if (!failed || !rule.hasCompensation()) {
      return null;
    }
    String reason =
        "后置校验未通过: verdict=" + verdict + ", expected=" + rule.expectedValue()
            + ", actual=" + actualValue;
    try {
      return compensator.compensate(
          request.tenantId(),
          request.actionId(),
          request.idempotencyKey(),
          rule.compensationAction(),
          reason);
    } catch (RuntimeException exception) {
      // 补偿抛错也必须留下记录：否则「补偿失败」只会出现在日志里。
      return new CompensationRecord(
          request.actionId(),
          request.idempotencyKey(),
          rule.compensationAction(),
          CompensationRecord.CompensationOutcome.FAILED,
          "补偿执行异常: " + exception.getMessage(),
          Instant.now());
    }
  }
}
