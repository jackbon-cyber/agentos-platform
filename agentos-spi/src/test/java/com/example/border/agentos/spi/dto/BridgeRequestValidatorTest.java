// d:\myproject\agentos-platform\agentos-spi\src\test\java\com\example\border\agentos\spi\dto\BridgeRequestValidatorTest.java
package com.example.border.agentos.spi.dto;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 请求校验测试。
 *
 * <p>为什么在 SPI 层校验而不只靠 Bean Validation 注解：
 * 桥接层可能被非 HTTP 入口（MCP、SDK）调用，校验必须与协议无关。
 */
class BridgeRequestValidatorTest {

  @Test
  @DisplayName("合法请求通过校验")
  void validContextRequestPasses() {
    BridgeContextRequest request =
        new BridgeContextRequest("t-1", "ws-a", "查询高风险客户订单", Map.of());

    assertThatCode(() -> BridgeRequestValidator.validateContext(request))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("task 为空时抛 TASK_REQUIRED")
  void blankTaskRejected() {
    BridgeContextRequest request = new BridgeContextRequest("t-1", "ws-a", "  ", Map.of());

    assertThatThrownBy(() -> BridgeRequestValidator.validateContext(request))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.TASK_REQUIRED);
  }

  @Test
  @DisplayName("workspaceId 为空时抛 WORKSPACE_REQUIRED")
  void blankWorkspaceRejected() {
    BridgeContextRequest request = new BridgeContextRequest("t-1", "", "任务", Map.of());

    assertThatThrownBy(() -> BridgeRequestValidator.validateContext(request))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.WORKSPACE_REQUIRED);
  }

  @Test
  @DisplayName("请求体为 null 时抛 INVALID_REQUEST")
  void nullContextRequestRejected() {
    assertThatThrownBy(() -> BridgeRequestValidator.validateContext(null))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }

  @Test
  @DisplayName("幂等键为空时拒绝 Action 请求")
  void blankIdempotencyKeyRejected() {
    BridgeActionRequest request = new BridgeActionRequest("t-1", "ChangeLevel", "", Map.of());

    assertThatThrownBy(() -> BridgeRequestValidator.validateAction(request))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }

  @Test
  @DisplayName("actionId 为空时拒绝 Action 请求")
  void blankActionIdRejected() {
    BridgeActionRequest request = new BridgeActionRequest("t-1", " ", "key-1", Map.of());

    assertThatThrownBy(() -> BridgeRequestValidator.validateAction(request))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }

  @Test
  @DisplayName("工具名为空时拒绝 MCP 请求")
  void blankToolRejected() {
    BridgeMcpRequest request = new BridgeMcpRequest("t-1", "", Map.of());

    assertThatThrownBy(() -> BridgeRequestValidator.validateMcp(request))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }
}
