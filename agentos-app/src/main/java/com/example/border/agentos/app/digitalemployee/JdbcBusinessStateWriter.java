// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\JdbcBusinessStateWriter.java
package com.example.border.agentos.app.digitalemployee;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/** 基于 PostgreSQL 的业务状态回写器，显式设置租户以通过 RLS。 */
public final class JdbcBusinessStateWriter implements BusinessStateWriter {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String UPSERT_SQL =
      "INSERT INTO agentos.business_state (tenant_id, state_key, state_value)"
          + " VALUES (?,?,?)"
          + " ON CONFLICT (tenant_id, state_key) DO UPDATE SET"
          + " state_value = EXCLUDED.state_value, updated_at = now()";

  private final DataSource dataSource;

  /**
   * 构造回写器。
   *
   * @param dataSource 数据源
   */
  public JdbcBusinessStateWriter(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @Override
  public void write(String tenantId, String stateKey, String stateValue) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
          set.setString(1, tenantId);
          set.execute();
        }
        try (PreparedStatement upsert = connection.prepareStatement(UPSERT_SQL)) {
          upsert.setString(1, tenantId);
          upsert.setString(2, stateKey);
          upsert.setString(3, stateValue);
          upsert.executeUpdate();
        }
        connection.commit();
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException("回写业务状态失败", exception);
    }
  }
}
