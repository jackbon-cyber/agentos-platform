// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\session\SessionStore.java
package com.example.border.agentos.app.session;

import java.util.Optional;

/**
 * 登录会话存储端口。
 *
 * <p>为什么需要端口：会话原先存在进程内的 Map 里，多副本部署时「A 实例登录、B 实例 401」，
 * 且「A 实例登出、B 实例仍放行」。把存储抽象成端口后，默认用数据库实现保证跨实例一致，
 * 内存实现只用于单元测试。
 *
 * <p>语义约定：
 * <ul>
 *   <li>{@link #find} 遇到过期会话必须视为不存在，并顺手删除（惰性清理，无需调度器）。</li>
 *   <li>{@link #revoke} 之后 {@link #find} 与 {@link #isRevoked} 的结果必须一致：不可读、已撤销。</li>
 *   <li>所有方法必须可并发调用，不得因唯一约束冲突抛出未处理的数据库异常。</li>
 * </ul>
 */
public interface SessionStore {

  /**
   * 保存（或覆盖）一个会话。
   *
   * @param session 待保存的会话
   */
  void save(LoginSession session);

  /**
   * 按令牌读取会话；过期或被撤销时返回空。
   *
   * @param token 会话令牌
   * @return 有效会话
   */
  Optional<LoginSession> find(String token);

  /**
   * 撤销单个令牌（登出）。
   *
   * @param token 会话令牌
   */
  void revoke(String token);

  /**
   * 撤销某个账号的全部会话（停用账号）。
   *
   * @param userId 账号标识
   */
  void revokeAllForUser(String userId);

  /**
   * 令牌是否已被撤销。
   *
   * @param token 会话令牌
   * @return 已撤销返回 {@code true}
   */
  boolean isRevoked(String token);
}
