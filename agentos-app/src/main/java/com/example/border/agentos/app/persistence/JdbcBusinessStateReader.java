// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcBusinessStateReader.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.bridge.ontology.action.BusinessStateReader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 从 {@code agentos.business_state} 回读业务状态。
 *
 * <p>为什么这一层必须设置租户：状态表启用 RLS，
 * 未设置租户时读到的永远是空，于是每个动作都会被判成 ABSENT 并触发不该发生的补偿。
 */
public final class JdbcBusinessStateReader implements BusinessStateReader {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String SELECT_SQL =
      "SELECT state_value FROM agentos.business_state WHERE tenant_id = ? AND state_key = ?";

  private final DataSource dataSource;

  /**
   * 构造读取器。
   *
   * @param dataSource 数据源
   */
  public JdbcBusinessStateReader(DataSource dataSource) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
  }

  @Override
  public Optional<String> read(String tenantId, String stateKey) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId);
        try (PreparedStatement select = connection.prepareStatement(SELECT_SQL)) {
          select.setString(1, tenantId);
          select.setString(2, stateKey);
          try (ResultSet rows = select.executeQuery()) {
            Optional<String> value =
                rows.next() ? Optional.ofNullable(rows.getString("state_value")) : Optional.empty();
            connection.commit();
            return value;
          }
        }
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException(
          "业务状态回读失败: " + exception.getMessage(), exception);
    }
  }

  private static void applyTenant(Connection connection, String tenantId) throws SQLException {
    try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
      set.setString(1, tenantId);
      set.execute();
    }
  }
}
