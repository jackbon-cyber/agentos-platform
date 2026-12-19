// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\error\BridgeException.java
package com.example.border.agentos.spi.error;

/**
 * AgentOS 领域异常 —— 携带错误码，由全局异常处理器统一映射为 HTTP 响应。
 *
 * <p>为什么继承 {@link RuntimeException}：桥接层的校验失败是调用方的输入问题，
 * 不应迫使每一层都声明受检异常；错误码本身已经承载了可诊断信息。
 */
public class BridgeException extends RuntimeException {

  private final AgentOsErrorCode errorCode;

  /**
   * 构造异常。
   *
   * @param errorCode 错误码
   */
  public BridgeException(AgentOsErrorCode errorCode) {
    this(errorCode, errorCode.defaultMessage());
  }

  /**
   * 构造异常。
   *
   * @param errorCode 错误码
   * @param message 具体消息
   */
  public BridgeException(AgentOsErrorCode errorCode, String message) {
    super(message);
    if (errorCode == null) {
      throw new IllegalArgumentException("错误码不能为空");
    }
    this.errorCode = errorCode;
  }

  /**
   * 返回错误码。
   *
   * @return 错误码
   */
  public AgentOsErrorCode errorCode() {
    return errorCode;
  }
}
