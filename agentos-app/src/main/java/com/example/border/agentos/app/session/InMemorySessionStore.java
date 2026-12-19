// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\session\InMemorySessionStore.java
package com.example.border.agentos.app.session;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内的会话存储，**仅供单元测试**。
 *
 * <p>为什么不作为默认实现：它在多副本部署下会让「登出」只在当前实例生效，
 * 问题只在上线后暴露。默认必须使用 {@code JdbcSessionStore}。
 */
public final class InMemorySessionStore implements SessionStore {

  private final Map<String, LoginSession> sessions = new ConcurrentHashMap<>(16);
  private final Set<String> revokedTokens = ConcurrentHashMap.newKeySet();
  private final Clock clock;

  public InMemorySessionStore() {
    this(Clock.systemUTC());
  }

  InMemorySessionStore(Clock clock) {
    this.clock = clock;
  }

  @Override
  public void save(LoginSession session) {
    sessions.put(session.token(), session);
    // 重新登录应让旧的撤销记录失效，否则用户登出再登录仍被拒绝。
    revokedTokens.remove(session.token());
  }

  @Override
  public Optional<LoginSession> find(String token) {
    LoginSession session = sessions.get(token);
    if (session == null) {
      return Optional.empty();
    }
    if (revokedTokens.contains(token) || session.isExpiredAt(clock.instant())) {
      sessions.remove(token);
      return Optional.empty();
    }
    return Optional.of(session);
  }

  @Override
  public void revoke(String token) {
    revokedTokens.add(token);
    sessions.remove(token);
  }

  @Override
  public void revokeAllForUser(String userId) {
    sessions.values().stream()
        .filter(session -> session.userId().equals(userId))
        .map(LoginSession::token)
        .toList()
        .forEach(this::revoke);
  }

  @Override
  public boolean isRevoked(String token) {
    return revokedTokens.contains(token);
  }
}
