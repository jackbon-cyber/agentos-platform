// d:\myproject\agentos-platform\agentos-spi\src\test\java\com\example\border\agentos\spi\error\AgentOsErrorCodeTest.java
package com.example.border.agentos.spi.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 错误码契约测试。
 *
 * <p>为什么逐值断言：错误码是前后端的共同契约，任何一个值缺消息或缺状态码，
 * 前端就会渲染出空白提示或误判 HTTP 状态。
 */
class AgentOsErrorCodeTest {

  @ParameterizedTest
  @EnumSource(AgentOsErrorCode.class)
  @DisplayName("每个错误码都有非空默认消息")
  void everyCodeHasDefaultMessage(AgentOsErrorCode code) {
    assertThat(code.defaultMessage()).isNotBlank();
  }

  @ParameterizedTest
  @EnumSource(AgentOsErrorCode.class)
  @DisplayName("每个错误码的 HTTP 状态都是明确的错误码（4xx 或 5xx）")
  void everyCodeHasErrorStatus(AgentOsErrorCode code) {
    // 为何允许 5xx：上游平台故障（UPSTREAM_FAILURE）本质是服务端错误，
    // 强行归入 4xx 会让调用方误以为是自己的请求有问题而不重试。
    assertThat(code.httpStatus()).isBetween(400, 599);
  }

  @Test
  @DisplayName("上游故障映射 5xx，客户端错误映射 4xx")
  void upstreamFailureIsServerError() {
    assertThat(AgentOsErrorCode.UPSTREAM_FAILURE.httpStatus()).isBetween(500, 599);
    assertThat(AgentOsErrorCode.TASK_REQUIRED.httpStatus()).isBetween(400, 499);
  }

  @Test
  @DisplayName("幂等冲突与前置条件失败都映射 409，前端据此提示重试而非重放")
  void conflictCodesMapTo409() {
    assertThat(AgentOsErrorCode.IDEMPOTENCY_CONFLICT.httpStatus()).isEqualTo(409);
    assertThat(AgentOsErrorCode.PRECONDITION_FAILED.httpStatus()).isEqualTo(409);
  }

  @Test
  @DisplayName("未授权映射 403，不能被降级成 400")
  void unauthorizedMapsTo403() {
    assertThat(AgentOsErrorCode.UNAUTHORIZED.httpStatus()).isEqualTo(403);
  }
}
