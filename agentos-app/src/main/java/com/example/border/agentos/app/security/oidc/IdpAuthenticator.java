// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\IdpAuthenticator.java
package com.example.border.agentos.app.security.oidc;

import java.util.Map;

/**
 * IdP 认证端口：把调用方提交的身份凭据换成可信身份。
 *
 * <p>为什么需要这个抽象：演示模式与 OIDC 模式的差别必须集中在一处。
 * 若把 {@code if (mode == OIDC)} 散落到控制器里，
 * 迟早会出现某个入口忘记校验，而它看起来和别的入口一模一样。
 *
 * <p>实现约定：认证失败必须抛出异常，MUST NOT 返回一个「默认身份」。
 */
public interface IdpAuthenticator {

  /**
   * 认证并返回可信身份。
   *
   * @param submittedUserId 调用方声称的用户标识（OIDC 模式下不得作为身份依据）
   * @param credential IdP 令牌
   * @return 身份
   * @throws OidcException 认证失败
   */
  ClaimMapper.MappedIdentity authenticate(String submittedUserId, String credential);

  /**
   * 当前是否处于会真正校验凭据的模式。
   *
   * @return 生产级校验返回 {@code true}
   */
  boolean enforcesCredentials();

  /**
   * 当前认证模式的说明，用于健康检查与启动日志。
   *
   * @return 模式说明
   */
  String describe();

  /**
   * 若处于演示模式，暴露可用的演示账号，便于本地联调。
   *
   * @return 演示账号；生产模式为空
   */
  Map<String, ClaimMapper.MappedIdentity> demoAccounts();
}
