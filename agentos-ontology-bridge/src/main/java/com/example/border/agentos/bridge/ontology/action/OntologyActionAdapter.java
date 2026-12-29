// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\OntologyActionAdapter.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeRequestValidator;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.action.ActionException;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionStatus;
import com.example.border.platform.action.ApprovalTicket;
import com.example.border.platform.action.ApprovalWorkflow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Action 适配器：先过校验链，再驱动上游动作引擎，最后回查业务状态。
 *
 * <p>为什么校验必须在引擎之前：引擎一旦执行就产生外部副作用，
 * 之后无论怎样回滚都无法保证「没有发生过」。
 *
 * <p>为什么回查在引擎之后而不是依赖引擎的返回值：
 * 下游返回成功只说明请求被接收，业务状态是否真的改变只能回读确认。
 *
 * <p>审批链：高风险动作首次执行返回 {@code PENDING_APPROVAL} 与 {@code approval_id}；
 * 操作者再经 {@link #executeApproved} 批准并执行（先同步审批结论，再调用
 * {@code approveAndExecute}，最后同样做后置校验）。拒绝经 {@link #rejectApproval}，
 * 只改审批状态，不触碰执行器。
 */
public class OntologyActionAdapter {

  private static final String TRACE_ID = "trace_id";
  /** 等待人工审批。 */
  private static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";

  /** 执行后结果验证失败。 */
  private static final String STATUS_VERIFICATION_FAILED = "VERIFICATION_FAILED";

  /** 审批被拒绝。 */
  private static final String STATUS_REJECTED = "REJECTED";

  /** 上游未给出状态。 */
  private static final String STATUS_UNKNOWN = "UNKNOWN";

  private final ActionEngine actionEngine;
  private final ActionValidationChain validationChain;
  private final ActionPostconditionGuard postconditionGuard;

  /**
   * 构造适配器。
   *
   * @param actionEngine 上游动作引擎
   * @param validationChain 校验链
   * @param postconditionGuard 后置校验守卫
   */
  public OntologyActionAdapter(
      ActionEngine actionEngine,
      ActionValidationChain validationChain,
      ActionPostconditionGuard postconditionGuard) {
    if (actionEngine == null || validationChain == null || postconditionGuard == null) {
      throw new IllegalArgumentException("动作引擎、校验链与后置校验守卫不能为空");
    }
    this.actionEngine = actionEngine;
    this.validationChain = validationChain;
    this.postconditionGuard = postconditionGuard;
  }

  /**
   * 校验并执行动作。
   *
   * @param request 动作请求
   * @return 执行响应；高风险时状态为 {@code PENDING_APPROVAL} 且 {@code result}
   *     含 {@code approval_id}
   * @throws BridgeException 校验失败或上游失败
   */
  public BridgeActionResponse execute(BridgeActionRequest request) {
    BridgeRequestValidator.validateAction(request);
    validate(request);

    ActionOutcome outcome;
    try {
      // 前置条件已在校验链中判定过；此处传恒真条件是为了不在引擎内二次求值，
      // 避免两次判定结果不一致（例如条件依赖外部状态而中途变化）。
      outcome = actionEngine.execute(toUpstream(request), contextOf(request), () -> true);
    } catch (RuntimeException exception) {
      throw new BridgeException(
          AgentOsErrorCode.UPSTREAM_FAILURE, "上游动作执行失败: " + exception.getMessage());
    }
    return toResponse(request, outcome);
  }

  /**
   * 审批通过后执行：先确保审批结论成立（未批时按审批人同步批准，远程实现会同步
   * 远端账本），再经引擎执行，最后做与首次执行相同的后置校验。
   *
   * <p>为什么仍走校验链：审批通过只说明「允许执行」，授权与前置条件过期仍须拦截；
   * 幂等键用于防止批准并执行端点被重复调用导致重复副作用，
   * 调用方须为本次执行提供新的幂等键（如原幂等键加 {@code :approved} 后缀）。
   *
   * @param request 动作请求（动作标识须与审批单对应的动作一致）
   * @param approvalId 审批单 id
   * @param approver 审批人；为空时仅当单据已批准才继续，否则返回未批准错误
   * @return 执行响应
   * @throws BridgeException 审批单不存在（404）、尚未批准（409）或上游失败（502）
   */
  public BridgeActionResponse executeApproved(
      BridgeActionRequest request, String approvalId, String approver) {
    BridgeRequestValidator.validateAction(request);
    validate(request);
    ApprovalWorkflow approvals = actionEngine.approvals();
    try {
      if (!approvals.isApproved(approvalId)) {
        if (approver == null || approver.isBlank()) {
          throw new BridgeException(
              AgentOsErrorCode.APPROVAL_NOT_APPROVED, "审批尚未通过: " + approvalId);
        }
        approvals.approve(approvalId, approver);
      }
      if (!approvals.isApproved(approvalId)) {
        throw new BridgeException(
            AgentOsErrorCode.APPROVAL_NOT_APPROVED, "审批尚未通过: " + approvalId);
      }
      ActionOutcome outcome = actionEngine.approveAndExecute(
          approvalId, toUpstream(request), contextOf(request),
          approver == null || approver.isBlank() ? "approved" : approver);
      return toResponse(request, outcome);
    } catch (BridgeException bridgeException) {
      throw bridgeException;
    } catch (IllegalArgumentException | ActionException exception) {
      throw mapApprovalException(exception);
    } catch (IllegalStateException exception) {
      // 远端审批服务不可用：fail-closed，映射 502 而不是「未批准」409，
      // 调用方须能区分「没批」与「审批服务挂了」。
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    }
  }

  /** 待审审批单详情（远程实现会先同步远端账本，含跨重启的待审单）。 */
  public List<ApprovalTicket> pendingApprovals() {
    try {
      return actionEngine.approvals().pendingTickets();
    } catch (IllegalStateException exception) {
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    }
  }

  /** 待审审批单 id 列表（远程实现会先同步远端账本，含跨重启的待审单）。 */
  public List<String> pendingApprovalIds() {
    try {
      return actionEngine.approvals().pending();
    } catch (IllegalStateException exception) {
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    }
  }

  /**
   * 拒绝待审审批单：只改审批状态（含远端账本），不触发任何执行与补偿。
   *
   * @param approvalId 审批单 id
   * @param approver 审批人（操作者）
   * @param reason 拒绝理由；不可为空
   * @return 拒绝后的审批单
   */
  public ApprovalTicket rejectApproval(String approvalId, String approver, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "拒绝理由不能为空");
    }
    ApprovalWorkflow approvals = actionEngine.approvals();
    try {
      approvals.reject(approvalId, approver, reason);
      return approvals.ticket(approvalId);
    } catch (IllegalArgumentException | ActionException exception) {
      throw mapApprovalException(exception);
    } catch (IllegalStateException exception) {
      throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, exception.getMessage());
    }
  }

  private void validate(BridgeActionRequest request) {
    ValidationResult validation = validationChain.validate(request);
    if (!validation.passed()) {
      throw new BridgeException(validation.errorCode());
    }
  }

  private static ActionRequest toUpstream(BridgeActionRequest request) {
    return new ActionRequest(
        request.actionId(), request.idempotencyKey(), request.parameters());
  }

  private static Map<String, Object> contextOf(BridgeActionRequest request) {
    // 租户必须进入执行上下文：远程网关据此签发令牌并覆盖请求体租户，
    // 只在校验链里出现而执行器拿不到，等于授权与执行用了两个租户口径。
    return Map.of(
        TRACE_ID, String.valueOf(request.parameters().getOrDefault(TRACE_ID, "")),
        "tenant_id", String.valueOf(request.tenantId()));
  }

  /**
   * 把引擎工作流/账本异常映射为稳定的错误码。
   *
   * <p>为什么按消息识别而不是引入新的异常类型：内存与远程两种工作流的异常类型
   * 不一致（{@code ActionException} 与 {@code IllegalArgumentException}），
   * 在适配层统一收口可避免改动上游引擎的异常契约。
   */
  private static BridgeException mapApprovalException(RuntimeException exception) {
    String message = String.valueOf(exception.getMessage());
    if (message.contains("审批单不存在")) {
      return new BridgeException(AgentOsErrorCode.APPROVAL_NOT_FOUND, message);
    }
    if (message.contains("尚未通过")) {
      return new BridgeException(AgentOsErrorCode.APPROVAL_NOT_APPROVED, message);
    }
    return new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, message);
  }

  private BridgeActionResponse toResponse(BridgeActionRequest request, ActionOutcome outcome) {
    // 引擎已执行完成：无论结果如何都要回查，因为「失败」也可能是下游已生效但响应丢失。
    PostconditionOutcome postcondition = postconditionGuard.verify(request);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("outcome", String.valueOf(outcome.result()));
    result.put(BridgeActionResponse.RESULT_VERDICT, postcondition.verdict().name());
    if (postcondition.actualValue() != null) {
      result.put(BridgeActionResponse.RESULT_ACTUAL, postcondition.actualValue());
    }
    if (postcondition.compensation() != null) {
      result.put(
          BridgeActionResponse.RESULT_COMPENSATION,
          postcondition.compensation().outcome().name());
      result.put(
          BridgeActionResponse.RESULT_COMPENSATION_DETAIL,
          String.valueOf(postcondition.compensation().detail()));
    }
    if (outcome.approvalId() != null) {
      // 等待审批时必须把单号交给调用方，否则后续批准并执行无从引用。
      result.put(BridgeActionResponse.RESULT_APPROVAL_ID, outcome.approvalId());
    }

    if (postcondition.failed()) {
      // 动作已执行但结果不可信：必须是错误，而不是带备注的成功。
      throw new BridgeException(
          AgentOsErrorCode.POSTCONDITION_UNVERIFIED,
          "后置校验未通过: verdict="
              + postcondition.verdict()
              + ", expected/actual="
              + postcondition.actualValue()
              + (postcondition.compensationFailed() ? "；补偿亦失败" : ""));
    }

    return new BridgeActionResponse(request.actionId(), mapStatus(outcome.status()), result);
  }

  /**
   * 把上游动作状态映射为桥接层状态。
   *
   * <p>为什么不直接透传上游枚举名：桥接契约是面向调用方的稳定协议，
   * 上游枚举一旦改名就会破坏前端。这里显式映射，并对未识别的状态给出
   * 上游原名，避免静默丢失信息。
   *
   * @param status 上游状态
   * @return 桥接层状态
   */
  private static String mapStatus(ActionStatus status) {
    if (status == null) {
      return STATUS_UNKNOWN;
    }
    return switch (status) {
      case SUCCEEDED -> BridgeActionResponse.STATUS_EXECUTED;
      case PENDING_APPROVAL -> STATUS_PENDING_APPROVAL;
      case VERIFICATION_FAILED -> STATUS_VERIFICATION_FAILED;
      case REJECTED -> STATUS_REJECTED;
    };
  }
}
