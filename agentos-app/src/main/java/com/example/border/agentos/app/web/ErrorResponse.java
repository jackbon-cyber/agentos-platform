// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ErrorResponse.java
package com.example.border.agentos.app.web;

/**
 * 统一错误响应。
 *
 * @param code 错误码
 * @param message 可读消息
 */
public record ErrorResponse(String code, String message) {}
