// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeMcpRequest.java
package com.example.border.agentos.spi.dto;

import java.util.Map;

/**
 * MCP 工具调用请求。
 *
 * @param tenantId 租户标识
 * @param tool 工具名
 * @param arguments 工具参数
 */
public record BridgeMcpRequest(String tenantId, String tool, Map<String, Object> arguments) {

  public BridgeMcpRequest {
    arguments = arguments == null ? Map.of() : Map.copyOf(arguments);
  }
}
