// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\JwksKeySource.java
package com.example.border.agentos.app.security.oidc;

import java.security.PublicKey;

/**
 * 令牌签名公钥来源。
 *
 * <p>为什么是端口：公钥可能来自 IdP 的 JWKS 端点、本地文件或测试固定密钥。
 * 校验逻辑只关心「按 kid 与算法拿到公钥」，不关心公钥的来源。
 *
 * <p>实现约定：{@link #key(String, String)} 在无法提供公钥时必须抛出
 * {@link OidcException}，MUST NOT 返回 {@code null} 让调用方误以为「无需验签」。
 */
public interface JwksKeySource {

  /**
   * 查找公钥。
   *
   * @param keyId 令牌头部的 kid；可能为空
   * @param algorithm 令牌头部的 alg
   * @return 公钥
   * @throws OidcException 无法提供公钥
   */
  PublicKey key(String keyId, String algorithm);
}
