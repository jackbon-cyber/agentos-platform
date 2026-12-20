// d:\myproject\agentos-platform\agentos-ontology-bridge\src\test\java\com\example\border\agentos\bridge\ontology\action\ActionPostconditionGuardTest.java
package com.example.border.agentos.bridge.ontology.action;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.postcondition.CompensationRecord;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import com.example.border.agentos.spi.postcondition.PostconditionVerdict;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 后置校验守卫测试。
 *
 * <p>关键性质：没有规则时必须显式标注未校验，绝不默认通过；
 * 补偿失败不得掩盖主判定。
 */
class ActionPostconditionGuardTest {

  private static final String TENANT = "tenant-a";
  private static final String ACTION = "ChangeLevel";
  private static final String STATE_KEY = "customer:C001:level";
  private static final String KEY = "idem-1";

  private final BridgeActionRequest request =
      new BridgeActionRequest(TENANT, ACTION, KEY, Map.of("customerId", "C001"));

  @Test
  @DisplayName("无规则：判定为未配置，而不是通过")
  void withoutRuleReportsNotConfigured() {
    ActionPostconditionGuard guard =
        new ActionPostconditionGuard(
            registryOf(Optional.empty()), (t, k) -> Optional.of("VIP"), recordingCompensator());

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.NOT_CONFIGURED);
    assertThat(outcome.verdict().verified()).isFalse();
    assertThat(outcome.failed()).isFalse();
    assertThat(outcome.compensation()).isNull();
  }

  @Test
  @DisplayName("状态一致：判定为已校验")
  void matchingStateIsVerified() {
    ActionPostconditionGuard guard =
        guardWith(rule("VIP", true, null), Optional.of("VIP"), recordingCompensator());

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.VERIFIED);
    assertThat(outcome.actualValue()).isEqualTo("VIP");
    assertThat(outcome.compensation()).isNull();
  }

  @Test
  @DisplayName("状态不符：判定失败并执行一次补偿")
  void mismatchedStateCompensates() {
    RecordingCompensator compensator = recordingCompensator();
    ActionPostconditionGuard guard =
        guardWith(rule("VIP", true, "RevertLevel"), Optional.of("NORMAL"), compensator);

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.MISMATCH);
    assertThat(outcome.failed()).isTrue();
    assertThat(outcome.actualValue()).isEqualTo("NORMAL");
    assertThat(compensator.calls).isEqualTo(1);
    assertThat(outcome.compensation().outcome())
        .isEqualTo(CompensationRecord.CompensationOutcome.COMPENSATED);
  }

  @Test
  @DisplayName("状态缺失且要求存在：判定缺失并补偿")
  void absentStateCompensates() {
    RecordingCompensator compensator = recordingCompensator();
    ActionPostconditionGuard guard =
        guardWith(rule("VIP", true, "RevertLevel"), Optional.empty(), compensator);

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.ABSENT);
    assertThat(outcome.failed()).isTrue();
    assertThat(compensator.calls).isEqualTo(1);
  }

  @Test
  @DisplayName("状态缺失但不要求存在：判定为已校验")
  void absentStateAllowedIsVerified() {
    ActionPostconditionGuard guard =
        guardWith(rule(null, false, null), Optional.empty(), recordingCompensator());

    assertThat(guard.verify(request).verdict()).isEqualTo(PostconditionVerdict.VERIFIED);
  }

  @Test
  @DisplayName("未配置补偿动作：判定失败但不调用补偿")
  void noCompensationConfigured() {
    RecordingCompensator compensator = recordingCompensator();
    ActionPostconditionGuard guard =
        guardWith(rule("VIP", true, null), Optional.of("NORMAL"), compensator);

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.MISMATCH);
    assertThat(compensator.calls).isZero();
    assertThat(outcome.compensation()).isNull();
  }

  @Test
  @DisplayName("补偿抛错：主判定保持不符，且补偿被标记为失败")
  void compensationFailureDoesNotMaskVerdict() {
    ActionCompensator throwing = (tenant, action, key, compensationAction, reason) -> {
      throw new IllegalStateException("下游不可用");
    };
    ActionPostconditionGuard guard =
        guardWith(rule("VIP", true, "RevertLevel"), Optional.of("NORMAL"), throwing);

    PostconditionOutcome outcome = guard.verify(request);

    assertThat(outcome.verdict()).isEqualTo(PostconditionVerdict.MISMATCH);
    assertThat(outcome.compensationFailed()).isTrue();
    assertThat(outcome.compensation().detail()).contains("下游不可用");
  }

  private PostconditionRule rule(String expected, boolean requirePresent, String compensation) {
    return new PostconditionRule(ACTION, STATE_KEY, expected, requirePresent, compensation);
  }

  /** 固定规则的注册表替身：只关心 find，写操作在本用例中不应被调用。 */
  private PostconditionRuleRegistry registryOf(Optional<PostconditionRule> rule) {
    return new PostconditionRuleRegistry() {
      @Override
      public Optional<PostconditionRule> find(String tenantId, String actionId) {
        return rule;
      }

      @Override
      public java.util.List<PostconditionRule> list(String tenantId) {
        return rule.map(java.util.List::of).orElseGet(java.util.List::of);
      }

      @Override
      public void save(String tenantId, PostconditionRule ignored) {
        throw new UnsupportedOperationException("守卫不应写规则");
      }

      @Override
      public int delete(String tenantId, String actionId) {
        throw new UnsupportedOperationException("守卫不应删规则");
      }
    };
  }

  private ActionPostconditionGuard guardWith(
      PostconditionRule rule,
      Optional<String> state,
      ActionCompensator compensator) {
    return new ActionPostconditionGuard(
        registryOf(Optional.of(rule)), (tenant, key) -> state, compensator);
  }

  private RecordingCompensator recordingCompensator() {
    return new RecordingCompensator();
  }

  /** 记录调用次数的补偿实现。 */
  private static final class RecordingCompensator implements ActionCompensator {

    private int calls;

    @Override
    public CompensationRecord compensate(
        String tenantId,
        String actionId,
        String idempotencyKey,
        String compensationAction,
        String reason) {
      calls++;
      return new CompensationRecord(
          actionId,
          idempotencyKey,
          compensationAction,
          CompensationRecord.CompensationOutcome.COMPENSATED,
          reason,
          Instant.now());
    }
  }
}
