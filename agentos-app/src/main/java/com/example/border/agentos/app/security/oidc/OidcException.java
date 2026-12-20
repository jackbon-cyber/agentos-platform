// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\OidcException.java
package com.example.border.agentos.app.security.oidc;

/**
 * OIDC 令牌校验失败。
 *
 * <p>为什么分类而不是只带消息：不同原因的处置不同。
 * 过期应引导重新登录；签名错误或算法不符则是攻击迹象，必须留痕。
 * 但对外一律只返回「认证失败」，不向调用方区分原因，避免给出探测线索。
 */
public class OidcException extends RuntimeException {

  /** 失败原因。 */
  public enum Reason {
    /** 结构非法。 */
    MALFORMED,
    /** 签名不合法。 */
    BAD_SIGNATURE,
    /** 算法不在允许列表。 */
    UNSUPPORTED_ALGORITHM,
    /** 已过期或尚未生效。 */
    EXPIRED,
    /** 签发者不匹配。 */
    BAD_ISSUER,
    /** 受众不匹配。 */
    BAD_AUDIENCE,
    /** 缺少必需声明。 */
    MISSING_CLAIM,
    /** 无法获取签名公钥。 */
    JWKS_UNAVAILABLE
  }

  private final Reason reason;

  /**
   * 构造异常。
   *
   * @param reason 失败原因
   * @param message 详细描述（仅用于日志与审计，不对外返回）
   */
  public OidcException(Reason reason, String message) {
    super(message);
    this.reason = reason;
  }

  /**
   * 失败原因。
   *
   * @return 原因
   */
  public Reason reason() {
    return reason;
  }
}
