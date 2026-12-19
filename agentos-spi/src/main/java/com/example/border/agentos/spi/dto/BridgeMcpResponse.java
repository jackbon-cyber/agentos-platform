// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeMcpResponse.java
package com.example.border.agentos.spi.dto;

/**
 * MCP 工具调用响应。
 *
 * @param success 是否成功
 * @param data 返回数据
 */
public record BridgeMcpResponse(boolean success, Object data) {}
