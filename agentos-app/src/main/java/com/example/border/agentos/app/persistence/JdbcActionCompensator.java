// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcActionCompensator.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.bridge.ontology.action.ActionCompensator;
import com.example.border.agentos.spi.postcondition.CompensationRecord;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 记录式补偿实现：把补偿写成不可变的记录，并以唯一约束保证幂等。
 *
 * <p>为什么幂等交给数据库唯一约束而不是先查后写：
 * 先查后写在并发重试下存在窗口，两次补偿都可能通过检查并执行。
 * 唯一约束让第二次插入必然失败，从而只有一次真正生效。
 *
 * <p>为什么这里不真的调用下游撤销接口：
 * 本阶段没有可用的业务系统适配器，补偿动作由部署配置注入。
 * 记录式实现仍然完整承担了「幂等 + 留痕 + 可查」这三件必须有的事，
 * 接入真实适配器时只需替换执行部分，幂等语义不变。
 */
public final class JdbcActionCompensator implements ActionCompensator {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String INSERT_SQL =
      "INSERT INTO agentos.action_compensation"
          + " (tenant_id, action_id, idempotency_key, compensation_action, outcome, detail,"
          + " created_at) VALUES (?,?,?,?,?,?,?)";

  private static final String SELECT_EXISTING_SQL =
      "SELECT action_id, idempotency_key, compensation_action, outcome, detail, created_at"
          + " FROM agentos.action_compensation"
          + " WHERE tenant_id = ? AND idempotency_key = ? AND compensation_action = ?";

  private final DataSource dataSource;

  /**
   * 构造补偿器。
   *
   * @param dataSource 数据源
   */
  public JdbcActionCompensator(DataSource dataSource) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
  }

  @Override
  public CompensationRecord compensate(
      String tenantId,
      String actionId,
      String idempotencyKey,
      String compensationAction,
      String reason) {
    CompensationRecord record =
        new CompensationRecord(
            actionId,
            idempotencyKey,
            compensationAction,
            CompensationRecord.CompensationOutcome.COMPENSATED,
            reason,
            Instant.now());
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId);
        try (PreparedStatement insert = connection.prepareStatement(INSERT_SQL)) {
          insert.setString(1, tenantId);
          insert.setString(2, record.actionId());
          insert.setString(3, record.idempotencyKey());
          insert.setString(4, record.compensationAction());
          insert.setString(5, record.outcome().name());
          insert.setString(6, record.detail());
          insert.setTimestamp(7, java.sql.Timestamp.from(record.createdAt()));
          insert.executeUpdate();
          connection.commit();
          return record;
        } catch (SQLException exception) {
          connection.rollback();
          if ("23505".equals(exception.getSQLState())) {
            // 已补偿过：返回既有结果，绝不二次撤销。
            return existing(tenantId, idempotencyKey, compensationAction);
          }
          throw exception;
        }
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException(
          "补偿记录写入失败: " + exception.getMessage(), exception);
    }
  }

  private CompensationRecord existing(
      String tenantId, String idempotencyKey, String compensationAction) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      applyTenant(connection, tenantId);
      try (PreparedStatement select = connection.prepareStatement(SELECT_EXISTING_SQL)) {
        select.setString(1, tenantId);
        select.setString(2, idempotencyKey);
        select.setString(3, compensationAction);
        try (ResultSet rows = select.executeQuery()) {
          if (!rows.next()) {
            throw new DuplicateKeyException("补偿记录已存在但无法读取");
          }
          CompensationRecord found =
              new CompensationRecord(
                  rows.getString("action_id"),
                  rows.getString("idempotency_key"),
                  rows.getString("compensation_action"),
                  CompensationRecord.CompensationOutcome.ALREADY_COMPENSATED,
                  rows.getString("detail"),
                  rows.getTimestamp("created_at").toInstant());
          connection.commit();
          return found;
        }
      }
    } catch (SQLException exception) {
      throw new CannotGetJdbcConnectionException(
          "补偿记录读取失败: " + exception.getMessage(), exception);
    }
  }

  private static void applyTenant(Connection connection, String tenantId) throws SQLException {
    try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
      set.setString(1, tenantId);
      set.execute();
    }
  }
}
