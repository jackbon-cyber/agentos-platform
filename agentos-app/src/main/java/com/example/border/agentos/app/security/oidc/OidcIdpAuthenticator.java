// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\OidcIdpAuthenticator.java
package com.example.border.agentos.app.security.oidc;

import java.util.Map;

/**
 * OIDC 认证实现：验签、校验声明，再映射身份。
 *
 * <p>为什么不信任调用方提交的 userId：在 OIDC 模式下，身份唯一来源是
 * IdP 签名保护的 {@code sub}。采信请求体里的 userId，
 * 等于让人用别人的账号登录，只差填一个字符串。
 */
public class OidcIdpAuthenticator implements IdpAuthenticator {

  private final OidcTokenVerifier verifier;
  private final ClaimMapper claimMapper;

  /**
   * 构造认证器。
   *
   * @param verifier 令牌校验器
   * @param claimMapper 声明映射器
   */
  public OidcIdpAuthenticator(OidcTokenVerifier verifier, ClaimMapper claimMapper) {
    if (verifier == null || claimMapper == null) {
      throw new IllegalArgumentException("OIDC 认证组件不能为空");
    }
    this.verifier = verifier;
    this.claimMapper = claimMapper;
  }

  @Override
  public ClaimMapper.MappedIdentity authenticate(String submittedUserId, String credential) {
    // 刻意不读取 submittedUserId：身份只能来自已验签的令牌。
    Map<String, Object> claims = verifier.verify(credential);
    return claimMapper.map(claims);
  }

  @Override
  public boolean enforcesCredentials() {
    return true;
  }

  @Override
  public String describe() {
    return "OIDC";
  }

  @Override
  public Map<String, ClaimMapper.MappedIdentity> demoAccounts() {
    // 生产模式不提供演示账号：留一个后门账号等于绕过整个 IdP。
    return Map.of();
  }
}
