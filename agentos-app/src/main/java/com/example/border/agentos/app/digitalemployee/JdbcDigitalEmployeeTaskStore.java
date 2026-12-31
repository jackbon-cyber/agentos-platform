// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\JdbcDigitalEmployeeTaskStore.java
package com.example.border.agentos.app.digitalemployee;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 基于 PostgreSQL 的任务检查点存储，读写前显式设置 {@code app.tenant_id} 以通过 RLS。
 *
 * <p>为什么用 upsert：恢复与重复提交必须落到同一行，避免检查点分叉。
 */
public final class JdbcDigitalEmployeeTaskStore implements DigitalEmployeeTaskStore {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String SELECT_SQL =
      "SELECT task_id, tenant_id, customer_code, idempotency_key, status, checkpoint_step"
          + " FROM agentos.digital_employee_task WHERE tenant_id = ? AND task_id = ?";

  private static final String UPSERT_SQL =
      "INSERT INTO agentos.digital_employee_task"
          + " (task_id, tenant_id, customer_code, idempotency_key, status, checkpoint_step,"
          + " approval_id, verification, compensation_note)"
          + " VALUES (?,?,?,?,?,?,?,?,?)"
          + " ON CONFLICT (tenant_id, task_id) DO UPDATE SET"
          + " status = EXCLUDED.status, checkpoint_step = EXCLUDED.checkpoint_step,"
          + " approval_id = COALESCE(EXCLUDED.approval_id, agentos.digital_employee_task.approval_id),"
          + " verification = EXCLUDED.verification,"
          + " compensation_note = EXCLUDED.compensation_note, updated_at = now()";

  private final DataSource dataSource;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   */
  public JdbcDigitalEmployeeTaskStore(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @Override
  public Optional<TaskState> find(String tenantId, String taskId) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        setTenant(connection, tenantId);
        try (PreparedStatement select = connection.prepareStatement(SELECT_SQL)) {
          select.setString(1, tenantId);
          select.setString(2, taskId);
          try (ResultSet rows = select.executeQuery()) {
            Optional<TaskState> found = rows.next()
                ? Optional.of(mapState(rows)) : Optional.empty();
            connection.commit();
            return found;
          }
        }
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException("读取任务检查点失败", exception);
    }
  }

  @Override
  public TaskState create(String tenantId, String taskId, String customerCode, String idempotencyKey) {
    TaskState initial = new TaskState(taskId, tenantId, customerCode, idempotencyKey, "CREATED", 0);
    checkpoint(initial, "CREATED", 0, null, null, null);
    return initial;
  }

  @Override
  public void checkpoint(
      TaskState state, String status, int step,
      String approvalId, String verification, String compensationNote) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        setTenant(connection, state.tenantId());
        try (PreparedStatement upsert = connection.prepareStatement(UPSERT_SQL)) {
          upsert.setString(1, state.taskId());
          upsert.setString(2, state.tenantId());
          upsert.setString(3, state.customerCode());
          upsert.setString(4, state.idempotencyKey());
          upsert.setString(5, status);
          upsert.setInt(6, step);
          upsert.setString(7, approvalId);
          upsert.setString(8, verification);
          upsert.setString(9, compensationNote);
          upsert.executeUpdate();
        }
        connection.commit();
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException("写入任务检查点失败", exception);
    }
  }

  private static TaskState mapState(ResultSet rows) throws SQLException {
    return new TaskState(rows.getString("task_id"), rows.getString("tenant_id"),
        rows.getString("customer_code"), rows.getString("idempotency_key"),
        rows.getString("status"), rows.getInt("checkpoint_step"));
  }

  private static void setTenant(Connection connection, String tenantId) throws SQLException {
    try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
      set.setString(1, tenantId);
      set.execute();
    }
  }
}
