// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\session\InMemorySessionStoreTest.java
package com.example.border.agentos.app.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 会话存储端口的行为测试。
 *
 * <p>为什么先测内存实现：它定义端口的语义契约（过期、撤销、按用户撤销）。
 * JDBC 实现必须满足同一套断言，否则两种实现会在部署切换时出现行为差异。
 */
class InMemorySessionStoreTest {

  private static final String TOKEN = "token-1";
  private static final String USER = "user-1";
  private static final String TENANT = "tenant-a";
  private static final String WORKSPACE = "ws-a";

  private SessionStore store;

  @BeforeEach
  void setUp() {
    store = new InMemorySessionStore();
  }

  private LoginSession session(String token, Instant expiresAt) {
    return new LoginSession(token, USER, WORKSPACE, "OPERATOR", "OIDC", TENANT, expiresAt);
  }

  @Test
  @DisplayName("保存后可读取，且字段完整")
  void savesAndFinds() {
    Instant expiry = Instant.now().plusSeconds(3600);
    store.save(session(TOKEN, expiry));

    LoginSession found = store.find(TOKEN).orElseThrow();

    assertThat(found.userId()).isEqualTo(USER);
    assertThat(found.tenantId()).isEqualTo(TENANT);
    assertThat(found.workspaceId()).isEqualTo(WORKSPACE);
    assertThat(found.expiresAt()).isEqualTo(expiry);
  }

  @Test
  @DisplayName("过期会话不可读")
  void expiredIsNotFound() {
    store.save(session(TOKEN, Instant.now().minusSeconds(1)));

    assertThat(store.find(TOKEN)).isEmpty();
  }

  @Test
  @DisplayName("撤销后不可读")
  void revokedIsNotFound() {
    store.save(session(TOKEN, Instant.now().plusSeconds(3600)));
    store.revoke(TOKEN);

    assertThat(store.find(TOKEN)).isEmpty();
    assertThat(store.isRevoked(TOKEN)).isTrue();
  }

  @Test
  @DisplayName("按用户撤销：该用户所有会话失效")
  void revokeAllForUser() {
    store.save(session("token-1", Instant.now().plusSeconds(3600)));
    store.save(session("token-2", Instant.now().plusSeconds(3600)));

    store.revokeAllForUser(USER);

    assertThat(store.find("token-1")).isEmpty();
    assertThat(store.find("token-2")).isEmpty();
  }

  @Test
  @DisplayName("未撤销的令牌 isRevoked 为 false")
  void notRevokedByDefault() {
    store.save(session(TOKEN, Instant.now().plusSeconds(3600)));

    assertThat(store.isRevoked(TOKEN)).isFalse();
  }
}
