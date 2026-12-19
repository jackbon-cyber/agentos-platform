// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcIdempotencyStore.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.bridge.ontology.action.IdempotencyStore;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * 基于 PostgreSQL 的幂等键存储。
 *
 * <p>为什么用「插入并捕获唯一冲突」而不是先查后插：
 * 先查后插在并发下存在检查与写入之间的窗口，两个请求会同时通过检查。
 * 唯一约束是数据库层面的原子保证。
 *
 * <p>为什么每条语句都要设置 {@code app.tenant_id}：
 * 表启用了行级安全策略，策略以该会话变量为准；不设置则会因策略不匹配而写入失败，
 * 这比「忘记加 where 条件」更早地暴露问题。
 */
public class JdbcIdempotencyStore implements IdempotencyStore {

  /** 行级安全策略读取的会话变量。 */
  static final String TENANT_SETTING = "app.tenant_id";

  private static final String INSERT_SQL =
      "INSERT INTO agentos.idempotency_record (tenant_id, idempotency_key, action_id) "
          + "VALUES (?, ?, ?)";

  private static final String SET_TENANT_SQL = "SELECT set_config('" + TENANT_SETTING + "', ?, true)";

  /** PostgreSQL 唯一约束冲突的错误码。 */
  private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

  private final DataSource dataSource;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   */
  public JdbcIdempotencyStore(DataSource dataSource) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
  }

  @Override
  public boolean tryAcquire(String tenantId, String idempotencyKey, String actionId) {
    if (tenantId == null || tenantId.isBlank()
        || idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new IllegalArgumentException("租户与幂等键不能为空");
    }
    try (Connection connection = dataSource.getConnection()) {
      // 关闭自动提交：set_config(..., true) 只在当前事务内有效，需要事务边界。
      connection.setAutoCommit(false);
      try {
        try (PreparedStatement setTenant = connection.prepareStatement(SET_TENANT_SQL)) {
          setTenant.setString(1, tenantId);
          setTenant.execute();
        }
        try (PreparedStatement insert = connection.prepareStatement(INSERT_SQL)) {
          insert.setString(1, tenantId);
          insert.setString(2, idempotencyKey);
          insert.setString(3, actionId);
          insert.executeUpdate();
        }
        connection.commit();
        return true;
      } catch (SQLException exception) {
        connection.rollback();
        if (UNIQUE_VIOLATION_SQL_STATE.equals(exception.getSQLState())) {
          // 重复即「已经执行过」，返回 false 由上层转成 IDEMPOTENCY_CONFLICT。
          return false;
        }
        throw exception;
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("幂等记录写入失败: " + exception.getMessage(), exception);
    }
  }
}
