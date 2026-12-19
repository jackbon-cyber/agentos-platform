// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\GlobalExceptionHandler.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常映射。
 *
 * <p>为什么集中处理：错误码到 HTTP 状态的映射必须只有一处，
 * 否则同一个错误在不同端点会返回不同状态，前端无法统一处理。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  /**
   * 处理领域异常。
   *
   * @param exception 领域异常
   * @return 携带错误码的响应
   */
  @ExceptionHandler(BridgeException.class)
  public ResponseEntity<ErrorResponse> handleBridgeException(BridgeException exception) {
    AgentOsErrorCode code = exception.errorCode();
    return ResponseEntity.status(code.httpStatus())
        .body(new ErrorResponse(code.name(), exception.getMessage()));
  }

  /**
   * 处理非法参数。
   *
   * @param exception 参数异常
   * @return 400 响应
   */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException exception) {
    AgentOsErrorCode code = AgentOsErrorCode.INVALID_REQUEST;
    return ResponseEntity.status(code.httpStatus())
        .body(new ErrorResponse(code.name(), exception.getMessage()));
  }
}
