// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcAuditEventStoreTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.AuditResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 审计存储测试（真实 PostgreSQL）。
 *
 * <p>为什么需要真实数据库：行级安全是数据库行为，
 * 用内存替身测试等于没测隔离。
 */
class JdbcAuditEventStoreTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  // 每轮测试使用独立租户，避免全量回归时其他用例向同一租户追加数据导致计数断言抖动。
  private String tenantA;
  private String tenantB;

  private DataSource dataSource;
  private TenantContext tenantContext;
  private JdbcAuditEventStore store;
  private String uniqueTarget;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    dataSource = pg;
    tenantContext = new TenantContext();
    store = new JdbcAuditEventStore(dataSource, tenantContext);
    String suffix = UUID.randomUUID().toString();
    tenantA = "tenant-a-" + suffix;
    tenantB = "tenant-b-" + suffix;
    // 用唯一目标隔离并行测试的数据，避免跨测试互相干扰。
    uniqueTarget = "target-" + suffix;
  }

  private AuditEvent event(String tenantId, String target, AuditAction action, Instant at,
      String detail) {
    return new AuditEvent(tenantId, "user-1", action, target, AuditResult.SUCCESS, detail, at);
  }

  private void appendIn(String tenantId, AuditEvent event) {
    tenantContext.runInTenant(TenantId.of(tenantId), () -> store.append(event));
  }

  private List<AuditEvent> searchIn(String tenantId, String target, AuditAction action,
      Instant from, Instant to) {
    return tenantContext.callInTenant(
        TenantId.of(tenantId), () -> store.search("user-1", target, action, from, to));
  }

  @Test
  @DisplayName("追加后可检索，计数增加")
  void appendThenSearch() {
    long before = tenantContext.callInTenant(TenantId.of(tenantA), store::count);
    Instant now = Instant.now();

    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED, now, "详情"));

    List<AuditEvent> found = searchIn(tenantA, uniqueTarget, null, null, null);
    assertThat(found).hasSize(1);
    assertThat(found.get(0).target()).isEqualTo(uniqueTarget);
    assertThat(tenantContext.callInTenant(TenantId.of(tenantA), store::count))
        .isEqualTo(before + 1);
  }

  @Test
  @DisplayName("按动作过滤：只返回该动作")
  void filtersByAction() {
    Instant now = Instant.now();
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED, now, "a"));
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.PERMISSION_DENIED, now, "b"));

    List<AuditEvent> found = searchIn(tenantA, uniqueTarget, AuditAction.PERMISSION_DENIED,
        null, null);

    assertThat(found).hasSize(1);
    assertThat(found.get(0).action()).isEqualTo(AuditAction.PERMISSION_DENIED);
  }

  @Test
  @DisplayName("按时间区间过滤")
  void filtersByTimeRange() {
    Instant base = Instant.parse("2026-01-01T00:00:00Z");
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED,
        base.minusSeconds(3600), "早"));
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED, base, "中"));

    List<AuditEvent> found = searchIn(tenantA, uniqueTarget, null,
        base.minusSeconds(60), base.plusSeconds(60));

    assertThat(found).hasSize(1);
    assertThat(found.get(0).detail()).isEqualTo("中");
  }

  @Test
  @DisplayName("跨租户不可见：租户 B 查不到租户 A 的事件")
  void crossTenantInvisible() {
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED, Instant.now(), "a"));

    assertThat(searchIn(tenantB, uniqueTarget, null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("无租户上下文：返回空而不是全部数据")
  void withoutTenantReturnsEmpty() {
    appendIn(tenantA, event(tenantA, uniqueTarget, AuditAction.TOOL_INVOKED, Instant.now(), "a"));

    // 没有租户上下文时策略不匹配任何行。
    assertThat(store.search("user-1", uniqueTarget, null, null, null)).isEmpty();
  }
}
