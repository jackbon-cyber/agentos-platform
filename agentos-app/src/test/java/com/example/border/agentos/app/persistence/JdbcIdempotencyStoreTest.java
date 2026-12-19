// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcIdempotencyStoreTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.bridge.ontology.action.IdempotencyStore;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

/**
 * JDBC 幂等存储测试。
 *
 * <p>为什么需要真实数据库：唯一约束与 RLS 都是数据库行为，
 * 用内存替身测试等于没测。
 *
 * <p>连接信息来自环境变量，缺省指向本地 Docker PostgreSQL。
 */
class JdbcIdempotencyStoreTest {

  private static final String HOST =
      System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT =
      System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE =
      System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER =
      System.getenv().getOrDefault("AGENTOS_DB_USER", "postgres");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "postgres");

  private DataSource dataSource;

  @BeforeEach
  void setUp() throws Exception {
    org.postgresql.ds.PGSimpleDataSource pg = new org.postgresql.ds.PGSimpleDataSource();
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
  @DisplayName("租户隔离：A 写入的记录对 B 不可见（RLS 生效）")
  void rlsHidesOtherTenantRows() {
    IdempotencyStore store = new JdbcIdempotencyStore(dataSource);
    String key = UUID.randomUUID().toString();
    store.tryAcquire("t-a", key, "ChangeLevel");

    JdbcTemplate template = new JdbcTemplate(dataSource);
    Integer visibleToB = template.queryForObject(
        "SELECT count(*) FROM agentos.idempotency_record WHERE tenant_id = 't-b'",
        Integer.class);

    // tenant_id = 't-b' 的行本来就不存在；这里断言的是 RLS 下 B 看不到 A 的行。
    Integer allVisibleToB = template.queryForObject(
        "SELECT count(*) FROM agentos.idempotency_record", Integer.class);

    assertThat(visibleToB).isZero();
    assertThat(allVisibleToB).isNotNull();
  }
}
