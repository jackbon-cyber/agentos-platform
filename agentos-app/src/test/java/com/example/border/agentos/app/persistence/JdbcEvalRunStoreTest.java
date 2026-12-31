// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcEvalRunStoreTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.fde.EvalLabService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * JDBC 评估运行存储测试：连真实 PostgreSQL（RLS 表 agentos.eval_run，V8）。
 * 每用例用随机 run_id/租户，避免相互污染。
 */
class JdbcEvalRunStoreTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  private JdbcEvalRunStore store;
  private String tenant;
  private String runId;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    DataSource dataSource = pg;
    store = new JdbcEvalRunStore(dataSource);
    tenant = "tenant-eval-" + UUID.randomUUID();
    runId = "run-" + UUID.randomUUID();
  }

  private EvalLabService.EvalRunRecord record(String tenantId, String id) {
    return new EvalLabService.EvalRunRecord(
        id, tenantId, Instant.now().truncatedTo(ChronoUnit.MICROS), 2, 1,
        List.of(new EvalLabService.EvalSampleResult("s1", true, "ok 摘要", null, null),
            new EvalLabService.EvalSampleResult("s2", false, "", "UPSTREAM_FAILURE", "boom")),
        JdbcEvalRunStore.MODE);
  }

  @Test
  @DisplayName("保存后可按租户读回，明细完整往返、storageMode 如实为 jdbc")
  void savesAndReadsBack() {
    EvalLabService.EvalRunRecord saved = record(tenant, runId);
    store.save(tenant, saved);

    assertThat(store.mode()).isEqualTo("jdbc");
    EvalLabService.EvalRunRecord found = store.get(tenant, runId).orElseThrow();
    assertThat(found.total()).isEqualTo(2);
    assertThat(found.passed()).isEqualTo(1);
    assertThat(found.storageMode()).isEqualTo("jdbc");
    assertThat(found.results()).hasSize(2);
    assertThat(found.results().get(0).actualSummary()).isEqualTo("ok 摘要");
    assertThat(found.results().get(1).errorCode()).isEqualTo("UPSTREAM_FAILURE");
    assertThat(store.list(tenant)).extracting(EvalLabService.EvalRunRecord::runId)
        .contains(runId);
  }

  @Test
  @DisplayName("跨租户不可见：他租户 get 为空、list 为空")
  void crossTenantInvisible() {
    store.save(tenant, record(tenant, runId));

    String other = "tenant-other-" + UUID.randomUUID();
    assertThat(store.get(other, runId)).isEmpty();
    assertThat(store.list(other)).isEmpty();
  }
}
