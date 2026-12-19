// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\ValidationResult.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.error.AgentOsErrorCode;

/**
 * 校验结果。
 *
 * @param passed 是否通过
 * @param errorCode 未通过时的错误码；通过时为 {@code null}
 */
public record ValidationResult(boolean passed, AgentOsErrorCode errorCode) {

  /**
   * 构造通过结果。
   *
   * @return 通过结果
   */
  public static ValidationResult pass() {
    return new ValidationResult(true, null);
  }

  /**
   * 构造失败结果。
   *
   * @param errorCode 错误码
   * @return 失败结果
   */
  public static ValidationResult fail(AgentOsErrorCode errorCode) {
    if (errorCode == null) {
      throw new IllegalArgumentException("失败结果必须给出错误码");
    }
    return new ValidationResult(false, errorCode);
  }
}
