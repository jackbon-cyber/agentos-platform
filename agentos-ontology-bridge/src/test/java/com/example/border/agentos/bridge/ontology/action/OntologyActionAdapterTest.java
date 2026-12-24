// d:\myproject\agentos-platform\agentos-ontology-bridge\src\test\java\com\example\border\agentos\bridge\ontology\action\OntologyActionAdapterTest.java
package com.example.border.agentos.bridge.ontology.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ApprovalTicket;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.action.ResultVerifier;
import com.example.border.platform.action.RiskAssessor;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionStatus;
import com.example.border.platform.action.Precondition;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Action 适配器测试。
 *
 * <p>为什么重点断言「未调用引擎」：带副作用的动作不可撤销，
 * 校验失败却仍然执行是最严重的一类缺陷。
 */
class OntologyActionAdapterTest {

  private BridgeActionRequest request() {
    return new BridgeActionRequest("t-1", "ChangeLevel", "key-1", Map.of("customerId", "C001"));
  }

  private OntologyActionAdapter adapter(
      ActionEngine engine, boolean authorized, boolean precondition) {
    return adapter(engine, authorized, precondition, noRuleGuard());
  }

  private OntologyActionAdapter adapter(
      ActionEngine engine,
      boolean authorized,
      boolean precondition,
      ActionPostconditionGuard guard) {
    ActionValidationChain chain = new ActionValidationChain(
        (tenantId, actionId) -> authorized,
        req -> precondition,
        new InMemoryIdempotencyStore());
    return new OntologyActionAdapter(engine, chain, guard);
  }

  /** 未配置回查规则的守卫：动作成功，但结果未被验证。 */
  private ActionPostconditionGuard noRuleGuard() {
    return guardWithRule(null, Optional.empty());
  }

  /** 带固定回读结果的守卫；规则为 {@code null} 表示未配置。 */
  private ActionPostconditionGuard guardWithRule(String expected, Optional<String> actual) {
    return new ActionPostconditionGuard(
        registryOf(
            expected == null
                ? Optional.empty()
                : Optional.of(
                    new PostconditionRule(
                        "ChangeLevel", "customer:C001:level", expected, true, null))),
        (tenantId, stateKey) -> actual,
        (tenantId, actionId, key, compensationAction, reason) -> {
          throw new IllegalStateException("本用例未配置补偿动作");
        });
  }

  /** 固定规则的注册表替身。 */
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
        throw new UnsupportedOperationException("适配器不应写规则");
      }

      @Override
      public int delete(String tenantId, String actionId) {
        throw new UnsupportedOperationException("适配器不应删规则");
      }
    };
  }

  @Test
  @DisplayName("校验全通过：调用一次引擎并返回 EXECUTED")
  void executesOnceWhenValid() {
    ActionEngine engine = mock(ActionEngine.class);
    when(engine.execute(any(ActionRequest.class), anyMap(), any(Precondition.class)))
        .thenReturn(ActionOutcome.of(ActionStatus.SUCCEEDED, Map.of("updated", true)));

    BridgeActionResponse response = adapter(engine, true, true).execute(request());

    assertThat(response.status()).isEqualTo(BridgeActionResponse.STATUS_EXECUTED);
    assertThat(response.actionId()).isEqualTo("ChangeLevel");
    verify(engine, times(1)).execute(any(ActionRequest.class), anyMap(), any(Precondition.class));
  }

  @Test
  @DisplayName("未授权：抛 UNAUTHORIZED 且引擎从未被调用")
  void unauthorizedDoesNotExecute() {
    ActionEngine engine = mock(ActionEngine.class);

    assertThatThrownBy(() -> adapter(engine, false, true).execute(request()))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.UNAUTHORIZED);

    verify(engine, never()).execute(any(), anyMap(), any());
  }

  @Test
  @DisplayName("前置条件不满足：抛 PRECONDITION_FAILED 且引擎从未被调用")
  void preconditionDoesNotExecute() {
    ActionEngine engine = mock(ActionEngine.class);

    assertThatThrownBy(() -> adapter(engine, true, false).execute(request()))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.PRECONDITION_FAILED);

    verify(engine, never()).execute(any(), anyMap(), any());
  }

  @Test
  @DisplayName("幂等键重复：第二次抛 IDEMPOTENCY_CONFLICT，引擎只执行一次")
  void duplicateKeyExecutesOnce() {
    ActionEngine engine = mock(ActionEngine.class);
    when(engine.execute(any(ActionRequest.class), anyMap(), any(Precondition.class)))
        .thenReturn(ActionOutcome.of(ActionStatus.SUCCEEDED, Map.of()));

    OntologyActionAdapter adapter = adapter(engine, true, true);
    adapter.execute(request());

    assertThatThrownBy(() -> adapter.execute(request()))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.IDEMPOTENCY_CONFLICT);

    verify(engine, times(1)).execute(any(ActionRequest.class), anyMap(), any(Precondition.class));
  }

  @Test
  @DisplayName("未配置规则：成功但响应显式标注未校验")
  void withoutRuleMarksNotConfigured() {
    ActionEngine engine = mock(ActionEngine.class);
    when(engine.execute(any(ActionRequest.class), anyMap(), any(Precondition.class)))
        .thenReturn(ActionOutcome.of(ActionStatus.SUCCEEDED, Map.of()));

    BridgeActionResponse response = adapter(engine, true, true).execute(request());

    // 关键：不能因为「没校验」就把结果说成已验证。
    assertThat(response.result())
        .containsEntry(
            BridgeActionResponse.RESULT_VERDICT,
            com.example.border.agentos.spi.postcondition.PostconditionVerdict.NOT_CONFIGURED.name());
  }

  @Test
  @DisplayName("回查一致：响应标注 VERIFIED")
  void verifiedWhenStateMatches() {
    ActionEngine engine = mock(ActionEngine.class);
    when(engine.execute(any(ActionRequest.class), anyMap(), any(Precondition.class)))
        .thenReturn(ActionOutcome.of(ActionStatus.SUCCEEDED, Map.of()));

    BridgeActionResponse response =
        adapter(engine, true, true, guardWithRule("VIP", Optional.of("VIP"))).execute(request());

    assertThat(response.result())
        .containsEntry(
            BridgeActionResponse.RESULT_VERDICT,
            com.example.border.agentos.spi.postcondition.PostconditionVerdict.VERIFIED.name())
        .containsEntry(BridgeActionResponse.RESULT_ACTUAL, "VIP");
  }

  @Test
  @DisplayName("高风险首次执行：返回 PENDING_APPROVAL 且 result 含 approval_id，执行器未被调用")
  void highRiskReturnsPendingWithApprovalId() {
    java.util.concurrent.atomic.AtomicInteger executions = new java.util.concurrent.atomic.AtomicInteger();
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        (req, ctx) -> { executions.incrementAndGet(); return new com.example.border.platform.action.ActionResult(Map.of("updated", true)); },
        new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    BridgeActionRequest req = new BridgeActionRequest("t-1", "high_risk", "key-h1", Map.of());

    BridgeActionResponse response = adapter(engine, true, true).execute(req);

    assertThat(response.status()).isEqualTo("PENDING_APPROVAL");
    assertThat(response.result()).containsKey(BridgeActionResponse.RESULT_APPROVAL_ID);
    assertThat(executions.get()).isZero();
  }

  @Test
  @DisplayName("批准并执行：先批准再执行，返回 EXECUTED")
  void executeApprovedApprovesThenExecutes() {
    java.util.concurrent.atomic.AtomicInteger executions = new java.util.concurrent.atomic.AtomicInteger();
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        (req, ctx) -> { executions.incrementAndGet(); return new com.example.border.platform.action.ActionResult(Map.of("updated", true)); },
        new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    OntologyActionAdapter a = adapter(engine, true, true);
    BridgeActionRequest first = new BridgeActionRequest("t-1", "high_risk", "key-h2", Map.of());
    String approvalId = String.valueOf(a.execute(first).result().get(BridgeActionResponse.RESULT_APPROVAL_ID));

    BridgeActionRequest approved = new BridgeActionRequest("t-1", "high_risk", "key-h2-approved", Map.of());
    BridgeActionResponse response = a.executeApproved(approved, approvalId, "alice");

    assertThat(response.status()).isEqualTo(BridgeActionResponse.STATUS_EXECUTED);
    assertThat(executions.get()).isEqualTo(1);
    assertThat(approvals.isApproved(approvalId)).isTrue();
  }

  @Test
  @DisplayName("未批准且无审批人：抛 APPROVAL_NOT_APPROVED，执行器未被调用")
  void executeApprovedWithoutApprovalIsRejected() {
    java.util.concurrent.atomic.AtomicInteger executions = new java.util.concurrent.atomic.AtomicInteger();
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        (req, ctx) -> { executions.incrementAndGet(); return new com.example.border.platform.action.ActionResult(Map.of()); },
        new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    OntologyActionAdapter a = adapter(engine, true, true);
    String approvalId = approvals.create("high_risk");

    assertThatThrownBy(() -> a.executeApproved(request(), approvalId, ""))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.APPROVAL_NOT_APPROVED);
    assertThat(executions.get()).isZero();
  }

  @Test
  @DisplayName("审批单不存在：抛 APPROVAL_NOT_FOUND")
  void executeApprovedUnknownTicket() {
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        (req, ctx) -> new com.example.border.platform.action.ActionResult(Map.of()),
        new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    OntologyActionAdapter a = adapter(engine, true, true);
    assertThatThrownBy(() -> a.executeApproved(request(), "missing-1", "alice"))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.APPROVAL_NOT_FOUND);
  }

  @Test
  @DisplayName("拒绝待审单：待审列表移除该单，执行器未被调用")
  void rejectApprovalRemovesFromPending() {
    java.util.concurrent.atomic.AtomicInteger executions = new java.util.concurrent.atomic.AtomicInteger();
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        (req, ctx) -> { executions.incrementAndGet(); return new com.example.border.platform.action.ActionResult(Map.of()); },
        new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    OntologyActionAdapter a = adapter(engine, true, true);
    String approvalId = approvals.create("high_risk");
    assertThat(a.pendingApprovalIds()).containsExactly(approvalId);

    ApprovalTicket rejected = a.rejectApproval(approvalId, "bob", "风险误判");

    assertThat(rejected.reason()).isEqualTo("风险误判");
    assertThat(a.pendingApprovalIds()).isEmpty();
    assertThat(executions.get()).isZero();
  }

  @Test
  @DisplayName("回查不符：抛 POSTCONDITION_UNVERIFIED，而不是带备注的成功")
  void mismatchThrows() {
    ActionEngine engine = mock(ActionEngine.class);
    when(engine.execute(any(ActionRequest.class), anyMap(), any(Precondition.class)))
        .thenReturn(ActionOutcome.of(ActionStatus.SUCCEEDED, Map.of()));

    OntologyActionAdapter adapter =
        adapter(engine, true, true, guardWithRule("VIP", Optional.of("NORMAL")));

    assertThatThrownBy(() -> adapter.execute(request()))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.POSTCONDITION_UNVERIFIED);
  }
}
