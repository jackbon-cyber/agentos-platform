// d:\myproject\agentos-platform\agentos-ontology-bridge\src\test\java\com\example\border\agentos\bridge\ontology\action\ActionValidationChainTest.java
package com.example.border.agentos.bridge.ontology.action;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 校验链测试。
 *
 * <p>为什么逐条覆盖失败路径：校验链是副作用的唯一闸门，
 * 漏掉任一分支都意味着不可撤销的重复执行。
 */
class ActionValidationChainTest {

  private static final String TENANT = "t-1";
  private static final String ACTION = "ChangeLevel";
  private static final String KEY = "key-1";

  private BridgeActionRequest request() {
    return new BridgeActionRequest(TENANT, ACTION, KEY, Map.of("customerId", "C001"));
  }

  private ActionValidationChain chain(
      boolean authorized, boolean precondition, IdempotencyStore store) {
    return new ActionValidationChain(
        (tenantId, actionId) -> authorized,
        request -> precondition,
        store);
  }

  @Test
  @DisplayName("全部通过：返回通过结果且无错误码")
  void allPass() {
    ValidationResult result = chain(true, true, new InMemoryIdempotencyStore()).validate(request());

    assertThat(result.passed()).isTrue();
    assertThat(result.errorCode()).isNull();
  }

  @Test
  @DisplayName("未授权：短路返回 UNAUTHORIZED，且不占用幂等键")
  void unauthorizedShortCircuits() {
    IdempotencyStore store = new InMemoryIdempotencyStore();

    ValidationResult result = chain(false, true, store).validate(request());

    assertThat(result.passed()).isFalse();
    assertThat(result.errorCode()).isEqualTo(AgentOsErrorCode.UNAUTHORIZED);
    // 为何断言未占用：无权请求不应污染幂等表，否则合法重试会被误判为重复。
    assertThat(store.tryAcquire(TENANT, KEY, ACTION)).isTrue();
  }

  @Test
  @DisplayName("前置条件不满足：返回 PRECONDITION_FAILED")
  void preconditionFails() {
    ValidationResult result =
        chain(true, false, new InMemoryIdempotencyStore()).validate(request());

    assertThat(result.passed()).isFalse();
    assertThat(result.errorCode()).isEqualTo(AgentOsErrorCode.PRECONDITION_FAILED);
  }

  @Test
  @DisplayName("幂等键重复：返回 IDEMPOTENCY_CONFLICT")
  void idempotencyConflict() {
    IdempotencyStore store = new InMemoryIdempotencyStore();
    ActionValidationChain chain = chain(true, true, store);

    assertThat(chain.validate(request()).passed()).isTrue();
    ValidationResult second = chain.validate(request());

    assertThat(second.passed()).isFalse();
    assertThat(second.errorCode()).isEqualTo(AgentOsErrorCode.IDEMPOTENCY_CONFLICT);
  }

  @Test
  @DisplayName("不同租户使用相同幂等键互不影响")
  void differentTenantsDoNotConflict() {
    IdempotencyStore store = new InMemoryIdempotencyStore();
    ActionValidationChain chain = chain(true, true, store);

    assertThat(chain.validate(request()).passed()).isTrue();
    BridgeActionRequest otherTenant =
        new BridgeActionRequest("t-2", ACTION, KEY, Map.of());

    assertThat(chain.validate(otherTenant).passed()).isTrue();
  }
}
