// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcIdempotencyStoreTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.bridge.ontology.action.IdempotencyStore;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * JDBC 幂等存储测试。
 *
 * <p>为什么需要真实数据库：唯一约束与 RLS 都是数据库行为，
 * 用内存替身测试等于没测。
 *
 * <p>连接信息来自环境变量，缺省指向本地 Docker PostgreSQL。
 */
class JdbcIdempotencyStoreTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");

  /**
   * 使用非超级用户的应用角色连接。
   *
   * <p>为什么不能用 postgres：超级用户与表属主会绕过行级安全策略，
   * 用它测 RLS 会永远通过，从而掩盖策略实际不生效的缺陷。
   */
  private static final String USER =
      System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  /** 并发测试的线程数。 */
  private static final int CONCURRENT_ATTEMPTS = 8;

  private DataSource dataSource;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    this.dataSource = pg;
  }

  @Test
  @DisplayName("首次占用成功，重复占用失败")
  void acquiresOnlyOnce() {
    IdempotencyStore store = new JdbcIdempotencyStore(dataSource);
    String key = UUID.randomUUID().toString();

    assertThat(store.tryAcquire("t-1", key, "ChangeLevel")).isTrue();
    assertThat(store.tryAcquire("t-1", key, "ChangeLevel")).isFalse();
  }

  @Test
  @DisplayName("不同租户可使用相同幂等键")
  void differentTenantsDoNotConflict() {
    IdempotencyStore store = new JdbcIdempotencyStore(dataSource);
    String key = UUID.randomUUID().toString();

    assertThat(store.tryAcquire("t-1", key, "ChangeLevel")).isTrue();
    assertThat(store.tryAcquire("t-2", key, "ChangeLevel")).isTrue();
  }

  @Test
  @DisplayName("并发占用：多个线程同时抢同一键，有且只有一个成功")
  void concurrentAcquireHasExactlyOneWinner() throws Exception {
    IdempotencyStore store = new JdbcIdempotencyStore(dataSource);
    String key = UUID.randomUUID().toString();

    // 用栅栏让所有线程尽可能同时发起，才能真正制造并发窗口；
    // 顺序调用无法证明唯一约束在竞态下有效。
    CountDownLatch startGate = new CountDownLatch(1);
    AtomicInteger successes = new AtomicInteger();
    // 显式线程池：有界队列 + 固定线程数，符合「不使用无界队列工厂方法」的约束。
    ThreadPoolExecutor pool = new ThreadPoolExecutor(
        CONCURRENT_ATTEMPTS,
        CONCURRENT_ATTEMPTS,
        0L,
        TimeUnit.MILLISECONDS,
        new LinkedBlockingQueue<>(CONCURRENT_ATTEMPTS));
    try {
      List<Callable<Void>> tasks = java.util.Collections.nCopies(CONCURRENT_ATTEMPTS, (Callable<Void>) () -> {
        startGate.await();
        if (store.tryAcquire("t-concurrent", key, "ChangeLevel")) {
          successes.incrementAndGet();
        }
        return null;
      });

      List<Future<Void>> futures = tasks.stream().map(pool::submit).toList();
      startGate.countDown();
      for (Future<Void> future : futures) {
        // get() 会把线程内的异常（如死锁、连接错误）抛到测试线程，而不是被吞掉。
        future.get(60, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(successes.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("租户隔离：把会话租户设为另一租户后，看不到本租户的记录（RLS 生效）")
  void rlsHidesOtherTenantRows() throws Exception {
    IdempotencyStore store = new JdbcIdempotencyStore(dataSource);

    // 租户名必须每次唯一：数据库在多次运行间共享，
    // 固定名字会让断言受其他测试写入的数据影响（曾因此出现偶发失败）。
    String suffix = UUID.randomUUID().toString();
    String tenantA = "t-a-" + suffix;
    String tenantB = "t-b-" + suffix;

    store.tryAcquire(tenantA, UUID.randomUUID().toString(), "ChangeLevel");

    // 关键：以租户 B 的身份读全表计数，而不是带 where 条件。
    // 带 where 的查询即使在没有 RLS 时也返回 0，无法证明策略生效。
    long visibleToB = countAllRowsAsTenant(tenantB);
    long visibleToA = countAllRowsAsTenant(tenantA);

    assertThat(visibleToB).isZero();
    assertThat(visibleToA).isPositive();
  }

  /**
   * 以指定租户身份统计表中的全部行数。
   *
   * @param tenantId 会话租户
   * @return 可见行数
   * @throws Exception 数据库异常
   */
  private long countAllRowsAsTenant(String tenantId) throws Exception {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try (PreparedStatement setTenant =
          connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)")) {
        setTenant.setString(1, tenantId);
        setTenant.execute();
      }
      try (PreparedStatement count =
          connection.prepareStatement("SELECT count(*) FROM agentos.idempotency_record")) {
        try (ResultSet resultSet = count.executeQuery()) {
          resultSet.next();
          long total = resultSet.getLong(1);
          connection.commit();
          return total;
        }
      }
    }
  }
}
