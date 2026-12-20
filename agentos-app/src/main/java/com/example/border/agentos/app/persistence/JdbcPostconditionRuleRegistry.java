// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcPostconditionRuleRegistry.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 基于 PostgreSQL 的回查规则存储。
 *
 * <p>为什么每次都在事务内设置 {@code app.tenant_id}：行级安全策略依赖它；
 * 不设置时读到的是空集，而不是全部租户的规则。
 *
 * <p>为什么不缓存规则：规则变更必须立即生效。
 * 一条过期的规则会用错误的期望值判定，把正确的结果判成失败，或反之。
 */
public final class JdbcPostconditionRuleRegistry implements PostconditionRuleRegistry {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String SELECT_COLUMNS =
      "SELECT action_id, state_key, expected_value, require_present, compensation_action"
          + " FROM agentos.action_postcondition";

  private static final String SELECT_ONE_SQL =
      SELECT_COLUMNS + " WHERE tenant_id = ? AND action_id = ? AND enabled = true";

  private static final String LIST_SQL =
      SELECT_COLUMNS + " WHERE tenant_id = ? ORDER BY action_id";

  private static final String UPSERT_SQL =
      "INSERT INTO agentos.action_postcondition"
          + " (tenant_id, action_id, state_key, expected_value, require_present,"
          + " compensation_action, enabled, updated_at)"
          + " VALUES (?,?,?,?,?,?,true,now())"
          + " ON CONFLICT (tenant_id, action_id) DO UPDATE SET"
          + " state_key = EXCLUDED.state_key, expected_value = EXCLUDED.expected_value,"
          + " require_present = EXCLUDED.require_present,"
          + " compensation_action = EXCLUDED.compensation_action, updated_at = now()";

  private static final String DELETE_SQL =
      "DELETE FROM agentos.action_postcondition WHERE tenant_id = ? AND action_id = ?";

  private final DataSource dataSource;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   */
  public JdbcPostconditionRuleRegistry(DataSource dataSource) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
  }

  @Override
  public Optional<PostconditionRule> find(String tenantId, String actionId) {
    return inTransaction(
        tenantId,
        connection -> {
          try (PreparedStatement select = connection.prepareStatement(SELECT_ONE_SQL)) {
            select.setString(1, tenantId);
            select.setString(2, actionId);
            try (ResultSet rows = select.executeQuery()) {
              return rows.next() ? Optional.of(mapRule(rows)) : Optional.<PostconditionRule>empty();
            }
          }
        });
  }

  /**
   * 列出某租户的全部规则。
   *
   * @param tenantId 租户标识
   * @return 规则列表
   */
  @Override
  public List<PostconditionRule> list(String tenantId) {
    return inTransaction(
        tenantId,
        connection -> {
          try (PreparedStatement select = connection.prepareStatement(LIST_SQL)) {
            select.setString(1, tenantId);
            try (ResultSet rows = select.executeQuery()) {
              List<PostconditionRule> rules = new ArrayList<>();
              while (rows.next()) {
                rules.add(mapRule(rows));
              }
              return List.copyOf(rules);
            }
          }
        });
  }

  /**
   * 新增或更新规则。
   *
   * <p>为什么用 upsert：同一动作只允许一条规则（唯一约束），
   * 先删后插会在并发下留下空窗，让回查读到「无规则」而误判为未配置。
   *
   * @param tenantId 租户标识
   * @param rule 规则
   */
  @Override
  public void save(String tenantId, PostconditionRule rule) {
    inTransaction(
        tenantId,
        connection -> {
          try (PreparedStatement upsert = connection.prepareStatement(UPSERT_SQL)) {
            upsert.setString(1, tenantId);
            upsert.setString(2, rule.actionId());
            upsert.setString(3, rule.stateKey());
            upsert.setString(4, rule.expectedValue());
            upsert.setBoolean(5, rule.requirePresent());
            upsert.setString(6, rule.compensationAction());
            upsert.executeUpdate();
          }
          return null;
        });
  }

  /**
   * 删除规则。
   *
   * @param tenantId 租户标识
   * @param actionId 动作标识
   * @return 实际删除的行数
   */
  @Override
  public int delete(String tenantId, String actionId) {
    return inTransaction(
        tenantId,
        connection -> {
          try (PreparedStatement delete = connection.prepareStatement(DELETE_SQL)) {
            delete.setString(1, tenantId);
            delete.setString(2, actionId);
            return delete.executeUpdate();
          }
        });
  }

  private static PostconditionRule mapRule(ResultSet rows) throws SQLException {
    return new PostconditionRule(
        rows.getString("action_id"),
        rows.getString("state_key"),
        rows.getString("expected_value"),
        rows.getBoolean("require_present"),
        rows.getString("compensation_action"));
  }

  private <T> T inTransaction(String tenantId, SqlWork<T> work) {
    try (Connection connection = dataSource.getConnection()) {
      // set_config(..., true) 只在当前事务内有效，因此必须显式开启事务。
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId);
        T result = work.run(connection);
        connection.commit();
        return result;
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      } catch (RuntimeException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException(
          "回查规则存储操作失败: " + exception.getMessage(), exception);
    }
  }

  private static void applyTenant(Connection connection, String tenantId) throws SQLException {
    try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
      set.setString(1, tenantId);
      set.execute();
    }
  }

  /** 允许在事务内抛出检查异常的工作单元。 */
  @FunctionalInterface
  private interface SqlWork<T> {
    T run(Connection connection) throws SQLException;
  }
}

