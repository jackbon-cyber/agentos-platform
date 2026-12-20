// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\DemoIdpAuthenticator.java
package com.example.border.agentos.app.security.oidc;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示认证实现：不校验凭据。
 *
 * <p>为什么仍然保留它：本地运行与既有测试需要一个无需连接 IdP 的入口。
 *
 * <p>为什么不校验凭据也必须可见：{@link #enforcesCredentials()} 返回 {@code false}，
 * 健康检查与启动日志据此显式标注「演示模式」，
 * 避免有人把它当成生产级安全配置。
 */
public class DemoIdpAuthenticator implements IdpAuthenticator {

  private final Map<String, ClaimMapper.MappedIdentity> accounts;

  /**
   * 构造演示认证器。
   *
   * @param accounts 演示账号
   */
  public DemoIdpAuthenticator(Map<String, ClaimMapper.MappedIdentity> accounts) {
    this.accounts = Map.copyOf(accounts);
  }

  @Override
  public ClaimMapper.MappedIdentity authenticate(String submittedUserId, String credential) {
    ClaimMapper.MappedIdentity identity = accounts.get(submittedUserId);
    if (identity == null) {
      throw new OidcException(OidcException.Reason.MISSING_CLAIM, "演示账号未映射: " + submittedUserId);
    }
    return identity;
  }

  @Override
  public boolean enforcesCredentials() {
    return false;
  }

  @Override
  public String describe() {
    return "DEMO（不校验 IdP 令牌，仅用于本地运行）";
  }

  @Override
  public Map<String, ClaimMapper.MappedIdentity> demoAccounts() {
    return new LinkedHashMap<>(accounts);
  }
}
