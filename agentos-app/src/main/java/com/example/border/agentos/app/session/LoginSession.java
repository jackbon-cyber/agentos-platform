// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\session\LoginSession.java
package com.example.border.agentos.app.session;

import java.time.Instant;
import java.util.Objects;

/**
 * 登录会话记录。
 *
 * <p>为什么在这里冗余保存 {@code tenantId}：租户由 {@code workspaceId} 经注册表推导，
 * 推导结果随注册表变化。把登录时刻的结论一并存下，既便于审计，也让会话表可以独立排查问题；
 * 鉴权仍然以会话中的 workspace 推导为准，不以该列为授权依据。
 *
 * @param token 会话令牌，全局唯一
 * @param userId 账号标识
 * @param workspaceId 会话所属工作空间
 * @param role 账号角色
 * @param provider 身份提供方
 * @param tenantId 登录时刻由工作空间推导出的租户
 * @param expiresAt 过期时刻
 */
public record LoginSession(
    String token,
    String userId,
    String workspaceId,
    String role,
    String provider,
    String tenantId,
    Instant expiresAt) {

  /** 字段非空且令牌非空白，避免把半成品写入存储。 */
  public LoginSession {
    requireText(token, "token");
    requireText(userId, "userId");
    requireText(workspaceId, "workspaceId");
    Objects.requireNonNull(expiresAt, "expiresAt 不能为空");
  }

  private static void requireText(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " 不能为空");
    }
  }

  /** 是否在给定时刻已过期。 */
  public boolean isExpiredAt(Instant moment) {
    return !expiresAt.isAfter(moment);
  }
}
