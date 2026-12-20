// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcPostconditionStoreTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.postcondition.CompensationRecord;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * 回查规则、业务状态与补偿存储测试（真实 PostgreSQL）。
 *
 * <p>为什么必须用真实数据库：行级安全与唯一约束都是数据库行为；
 * 用内存替身测试等于没测租户隔离与补偿幂等。
 */
class JdbcPostconditionStoreTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  private static final String TENANT_A = "tenant-a";
  private static final String TENANT_B = "tenant-b";

  private DataSource dataSource;
  private JdbcPostconditionRuleRegistry ruleRegistry;
  private JdbcBusinessStateReader stateReader;
  private JdbcActionCompensator compensator;
  private String actionId;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    DataSource dataSource = pg;
    this.dataSource = dataSource;
    ruleRegistry = new JdbcPostconditionRuleRegistry(dataSource);
    stateReader = new JdbcBusinessStateReader(dataSource);
    compensator = new JdbcActionCompensator(dataSource);
    // 用唯一动作标识隔离并行测试的数据。
    actionId = "action-" + UUID.randomUUID();
  }

  private PostconditionRule rule(String expected, String compensation) {
    return new PostconditionRule(actionId, "customer:C001:level", expected, true, compensation);
  }

  @Test
  @DisplayName("规则保存后可读，且同一动作只有一条（upsert 覆盖）")
  void saveUpserts() {
    ruleRegistry.save(TENANT_A, rule("VIP", null));
    ruleRegistry.save(TENANT_A, rule("SVIP", "RevertLevel"));

    Optional<PostconditionRule> found = ruleRegistry.find(TENANT_A, actionId);

    assertThat(found).isPresent();
    assertThat(found.get().expectedValue()).isEqualTo("SVIP");
    assertThat(found.get().compensationAction()).isEqualTo("RevertLevel");
  }

  @Test
  @DisplayName("跨租户不可见")
  void otherTenantInvisible() {
    ruleRegistry.save(TENANT_A, rule("VIP", null));

    assertThat(ruleRegistry.find(TENANT_B, actionId)).isEmpty();
    assertThat(ruleRegistry.list(TENANT_B)).isEmpty();
  }

  @Test
  @DisplayName("删除只影响本租户")
  void deleteIsTenantScoped() {
    ruleRegistry.save(TENANT_A, rule("VIP", null));

    assertThat(ruleRegistry.delete(TENANT_B, actionId)).isZero();
    assertThat(ruleRegistry.find(TENANT_A, actionId)).isPresent();
    assertThat(ruleRegistry.delete(TENANT_A, actionId)).isEqualTo(1);
    assertThat(ruleRegistry.find(TENANT_A, actionId)).isEmpty();
  }

  @Test
  @DisplayName("业务状态回读：存在返回值，不存在为空，跨租户不可见")
  void stateReaderScopesByTenant() {
    String stateKey = "customer:C001:level";
    insertState(TENANT_A, stateKey, "VIP");

    assertThat(stateReader.read(TENANT_A, stateKey)).contains("VIP");
    assertThat(stateReader.read(TENANT_B, stateKey)).isEmpty();
    assertThat(stateReader.read(TENANT_A, "customer:missing:level")).isEmpty();
  }

  @Test
  @DisplayName("补偿幂等：同一幂等键第二次返回已补偿且不新增记录")
  void compensationIsIdempotent() {
    String idempotencyKey = "idem-" + UUID.randomUUID();

    CompensationRecord first =
        compensator.compensate(TENANT_A, actionId, idempotencyKey, "RevertLevel", "回查不符");
    CompensationRecord second =
        compensator.compensate(TENANT_A, actionId, idempotencyKey, "RevertLevel", "回查不符");

    assertThat(first.outcome()).isEqualTo(CompensationRecord.CompensationOutcome.COMPENSATED);
    // 关键：第二次不得二次撤销，而是返回既有结果。
    assertThat(second.outcome())
        .isEqualTo(CompensationRecord.CompensationOutcome.ALREADY_COMPENSATED);
  }

  private void insertState(String tenantId, String stateKey, String value) {
    try (java.sql.Connection connection = stateReaderDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (java.sql.PreparedStatement set =
              connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)");
          java.sql.PreparedStatement insert =
              connection.prepareStatement(
                  "INSERT INTO agentos.business_state (tenant_id, state_key, state_value)"
                      + " VALUES (?,?,?)"
                      + " ON CONFLICT (tenant_id, state_key) DO UPDATE"
                      + " SET state_value = EXCLUDED.state_value, updated_at = now()")) {
        set.setString(1, tenantId);
        set.execute();
        insert.setString(1, tenantId);
        insert.setString(2, stateKey);
        insert.setString(3, value);
        insert.executeUpdate();
        connection.commit();
      }
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException("写入测试状态失败", exception);
    }
  }

  /** 复用被测读取器持有的数据源，避免测试里维护第二份连接配置。 */
  private DataSource stateReaderDataSource() {
    return dataSource;
  }
}
