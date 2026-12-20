// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\SessionFactory.java
package com.example.border.agentos.app.security;

import com.example.border.platform.security.sso.Session;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * 由已认证身份签发会话。
 *
 * <p>为什么令牌用随机 UUID 而不是 IdP 令牌本身：
 * IdP 令牌是可重放的长期凭据，把它当作会话令牌意味着
 * 一旦被截获，攻击者可以绕过平台的登出与撤销机制。
 * 平台会话必须是自己可撤销的短期凭据。
 */
public class SessionFactory {

  /** 会话有效期（秒），与上游 SSO 保持一致。 */
  public static final long SESSION_TTL_SECONDS = 3600;

  private final Clock clock;

  /**
   * 构造工厂。
   *
   * @param clock 时钟（测试可固定）
   */
  public SessionFactory(Clock clock) {
    if (clock == null) {
      throw new IllegalArgumentException("时钟不能为空");
    }
    this.clock = clock;
  }

  /**
   * 签发会话。
   *
   * @param userId 用户标识
   * @param workspaceId 工作空间
   * @param role 角色
   * @param provider 身份提供方
   * @return 会话
   */
  public Session issue(String userId, String workspaceId, String role, String provider) {
    return new Session(
        UUID.randomUUID().toString(),
        userId,
        workspaceId,
        role,
        provider,
        Instant.now(clock).plusSeconds(SESSION_TTL_SECONDS));
  }
}
