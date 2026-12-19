// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeContextRequest.java
package com.example.border.agentos.spi.dto;

import java.util.Map;

/**
 * 语义上下文构建请求。
 *
 * @param tenantId 租户标识
 * @param workspaceId 工作空间标识
 * @param task 任务描述
 * @param parameters 附加参数
 */
public record BridgeContextRequest(
    String tenantId, String workspaceId, String task, Map<String, Object> parameters) {

  public BridgeContextRequest {
    parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
  }
}
