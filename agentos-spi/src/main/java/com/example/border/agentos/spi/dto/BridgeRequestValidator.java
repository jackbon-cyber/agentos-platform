// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeRequestValidator.java
package com.example.border.agentos.spi.dto;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;

/**
 * 与协议无关的请求校验。
 *
 * <p>为什么不用 Bean Validation 注解：桥接层会被 HTTP、MCP、SDK 多条入口调用，
 * 注解只在 Web 层生效；校验必须放在所有入口共享的位置。
 */
public final class BridgeRequestValidator {

  private BridgeRequestValidator() {
  }

  /**
   * 校验上下文请求。
   *
   * @param request 请求
   * @throws BridgeException 请求为空、task 或 workspaceId 为空
   */
  public static void validateContext(BridgeContextRequest request) {
    if (request == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "请求体不能为空");
    }
    // 顺序有意：先校验 task，再校验 workspaceId，与规格中 AC1 的优先级一致。
    requireText(request.task(), AgentOsErrorCode.TASK_REQUIRED);
    requireText(request.workspaceId(), AgentOsErrorCode.WORKSPACE_REQUIRED);
  }

  /**
   * 校验 MCP 请求。
   *
   * @param request 请求
   * @throws BridgeException 请求为空或工具名为空
   */
  public static void validateMcp(BridgeMcpRequest request) {
    if (request == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "请求体不能为空");
    }
    requireText(request.tool(), AgentOsErrorCode.INVALID_REQUEST);
  }

  /**
   * 校验 Action 请求。
   *
   * @param request 请求
   * @throws BridgeException 请求为空、actionId 或幂等键为空
   */
  public static void validateAction(BridgeActionRequest request) {
    if (request == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "请求体不能为空");
    }
    requireText(request.actionId(), AgentOsErrorCode.INVALID_REQUEST);
    requireText(request.idempotencyKey(), AgentOsErrorCode.INVALID_REQUEST);
  }

  private static void requireText(String value, AgentOsErrorCode errorCode) {
    if (value == null || value.isBlank()) {
      throw new BridgeException(errorCode);
    }
  }
}
