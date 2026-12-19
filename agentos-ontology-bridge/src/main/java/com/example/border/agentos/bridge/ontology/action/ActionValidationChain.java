// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\ActionValidationChain.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.error.AgentOsErrorCode;

/**
 * 动作执行前的校验链：授权 → 前置条件 → 幂等键。
 *
 * <p>为什么顺序是这三步：
 * <ol>
 *   <li>授权最便宜且最能防止越权，必须最先；</li>
 *   <li>前置条件判断业务是否可执行，避免占用幂等键；</li>
 *   <li>幂等键最后占用，保证只有「确实要执行」的请求才写入。</li>
 * </ol>
 * 任一失败立即短路，不触碰后续资源。
 */
public class ActionValidationChain {

  private final AuthorizationChecker authorizationChecker;
  private final PreconditionChecker preconditionChecker;
  private final IdempotencyStore idempotencyStore;

  /**
   * 构造校验链。
   *
   * @param authorizationChecker 授权检查
   * @param preconditionChecker 前置条件检查
   * @param idempotencyStore 幂等键存储
   */
  public ActionValidationChain(
      AuthorizationChecker authorizationChecker,
      PreconditionChecker preconditionChecker,
      IdempotencyStore idempotencyStore) {
    if (authorizationChecker == null || preconditionChecker == null || idempotencyStore == null) {
      throw new IllegalArgumentException("校验链组件不能为空");
    }
    this.authorizationChecker = authorizationChecker;
    this.preconditionChecker = preconditionChecker;
    this.idempotencyStore = idempotencyStore;
  }

  /**
   * 执行校验。
   *
   * @param request 动作请求
   * @return 校验结果
   */
  public ValidationResult validate(BridgeActionRequest request) {
    if (request == null) {
      return ValidationResult.fail(AgentOsErrorCode.INVALID_REQUEST);
    }
    if (!authorizationChecker.authorized(request.tenantId(), request.actionId())) {
      return ValidationResult.fail(AgentOsErrorCode.UNAUTHORIZED);
    }
    if (!preconditionChecker.satisfied(request)) {
      return ValidationResult.fail(AgentOsErrorCode.PRECONDITION_FAILED);
    }
    if (!idempotencyStore.tryAcquire(
        request.tenantId(), request.idempotencyKey(), request.actionId())) {
      return ValidationResult.fail(AgentOsErrorCode.IDEMPOTENCY_CONFLICT);
    }
    return ValidationResult.pass();
  }
}
