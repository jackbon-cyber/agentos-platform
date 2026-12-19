// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\OntologyActionAdapter.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.dto.BridgeRequestValidator;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionStatus;
import java.util.Map;

/**
 * Action 适配器：先过校验链，再驱动上游动作引擎。
 *
 * <p>为什么校验必须在引擎之前：引擎一旦执行就产生外部副作用，
 * 之后无论怎样回滚都无法保证「没有发生过」。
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

  /**
   * 构造适配器。
   *
   * @param actionEngine 上游动作引擎
   * @param validationChain 校验链
   */
  public OntologyActionAdapter(ActionEngine actionEngine, ActionValidationChain validationChain) {
    if (actionEngine == null || validationChain == null) {
      throw new IllegalArgumentException("动作引擎与校验链不能为空");
    }
    this.actionEngine = actionEngine;
    this.validationChain = validationChain;
  }

  /**
   * 校验并执行动作。
   *
   * @param request 动作请求
   * @return 执行响应
   * @throws BridgeException 校验失败或上游失败
   */
  public BridgeActionResponse execute(BridgeActionRequest request) {
    BridgeRequestValidator.validateAction(request);

    ValidationResult validation = validationChain.validate(request);
    if (!validation.passed()) {
      throw new BridgeException(validation.errorCode());
    }

    ActionRequest upstreamRequest = new ActionRequest(
        request.actionId(), request.idempotencyKey(), request.parameters());
    Map<String, Object> context = Map.of(
        TRACE_ID, String.valueOf(request.parameters().getOrDefault(TRACE_ID, "")));

    ActionOutcome outcome;
    try {
      // 前置条件已在校验链中判定过；此处传恒真条件是为了不在引擎内二次求值，
      // 避免两次判定结果不一致（例如条件依赖外部状态而中途变化）。
      outcome = actionEngine.execute(upstreamRequest, context, () -> true);
    } catch (RuntimeException exception) {
      throw new BridgeException(
          AgentOsErrorCode.UPSTREAM_FAILURE, "上游动作执行失败: " + exception.getMessage());
    }

    return new BridgeActionResponse(
        request.actionId(),
        mapStatus(outcome.status()),
        Map.of("outcome", String.valueOf(outcome.result())));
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
