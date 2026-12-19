// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\session\JdbcSessionStoreTest.java
package com.example.border.agentos.app.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * JDBC 会话存储测试。
 *
 * <p>为什么必须连真实数据库：过期判断、惰性删除与并发唯一约束都是数据库行为，
 * 用内存替身测试等于没测。
 *
 * <p>每个用例使用随机令牌与用户，避免测试间相互污染（曾出现固定租户名导致偶发失败）。
 */
class JdbcSessionStoreTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  private static final int CONCURRENT_LOGINS = 8;

  private SessionStore store;
  private String token;
  private String userId;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    DataSource dataSource = pg;
    store = new JdbcSessionStore(dataSource);
    token = "token-" + UUID.randomUUID();
    userId = "user-" + UUID.randomUUID();
  }

  private LoginSession session(String sessionToken, Instant expiresAt) {
    return new LoginSession(
        sessionToken, userId, "workspace-" + userId, "OPERATOR", "OIDC", "tenant-" + userId, expiresAt);
  }

  @Test
  @DisplayName("保存后可读取，字段完整往返")
  void savesAndFinds() {
    Instant expiry = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    store.save(session(token, expiry));

    LoginSession found = store.find(token).orElseThrow();

    assertThat(found.userId()).isEqualTo(userId);
    assertThat(found.tenantId()).isEqualTo("tenant-" + userId);
    assertThat(found.workspaceId()).isEqualTo("workspace-" + userId);
    assertThat(found.role()).isEqualTo("OPERATOR");
    assertThat(found.provider()).isEqualTo("OIDC");
    assertThat(found.expiresAt()).isEqualTo(expiry);
  }

  @Test
  @DisplayName("过期会话不可读，并被惰性删除")
  void expiredIsRemoved() {
    store.save(session(token, Instant.now().minusSeconds(60)));

    assertThat(store.find(token)).isEmpty();
    // 第二次读取仍为空，证明第一次已删除而不是每次现算。
    assertThat(store.find(token)).isEmpty();
    assertThat(countRows()).isZero();
  }

  @Test
  @DisplayName("撤销后不可读，且 isRevoked 为真")
  void revokedIsNotFound() {
    store.save(session(token, Instant.now().plusSeconds(3600)));

    store.revoke(token);

    assertThat(store.find(token)).isEmpty();
    assertThat(store.isRevoked(token)).isTrue();
  }

  @Test
  @DisplayName("按用户撤销：该用户所有令牌失效，其他用户不受影响")
  void revokeAllForUser() {
    String otherUser = "user-" + UUID.randomUUID();
    String otherToken = "token-" + UUID.randomUUID();
    store.save(session(token, Instant.now().plusSeconds(3600)));
    store.save(session(token + "-2", Instant.now().plusSeconds(3600)));
    store.save(new LoginSession(otherToken, otherUser, "ws", "VIEWER", "OIDC", "t", Instant.now().plusSeconds(3600)));

    store.revokeAllForUser(userId);

    assertThat(store.find(token)).isEmpty();
    assertThat(store.find(token + "-2")).isEmpty();
    assertThat(store.find(otherToken)).isPresent();
  }

  @Test
  @DisplayName("并发登录同一令牌不抛未处理异常，最终状态一致")
  void concurrentLoginsAreConsistent() throws Exception {
    ThreadPoolExecutor executor =
        new ThreadPoolExecutor(4, CONCURRENT_LOGINS, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(64));
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Callable<Void>> tasks =
          java.util.stream.IntStream.range(0, CONCURRENT_LOGINS)
              .<Callable<Void>>mapToObj(
                  index ->
                      () -> {
                        start.await();
                        store.save(session(token, Instant.now().plusSeconds(3600)));
                        return null;
                      })
              .toList();
      List<Future<Void>> futures = tasks.stream().map(executor::submit).toList();
      start.countDown();
      for (Future<Void> future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      executor.shutdownNow();
    }

    assertThat(store.find(token)).isPresent();
    assertThat(countRows()).isEqualTo(1);
  }

  @Test
  @DisplayName("未撤销的令牌 isRevoked 为假")
  void notRevokedByDefault() {
    store.save(session(token, Instant.now().plusSeconds(3600)));

    assertThat(store.isRevoked(token)).isFalse();
  }

  /** 统计本用例令牌对应的会话行数，用于验证惰性删除与并发写入的唯一性。 */
  private long countRows() {
    try (java.sql.Connection connection = dataSource().getConnection();
        java.sql.PreparedStatement statement =
            connection.prepareStatement("SELECT count(*) FROM agentos.session WHERE token = ?")) {
      statement.setString(1, token);
      try (java.sql.ResultSet resultSet = statement.executeQuery()) {
        resultSet.next();
        return resultSet.getLong(1);
      }
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException(exception);
    }
  }

  private DataSource dataSource() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    return pg;
  }
}
