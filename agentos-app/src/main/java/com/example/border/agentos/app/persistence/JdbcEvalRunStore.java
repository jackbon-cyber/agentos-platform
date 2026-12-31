// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcEvalRunStore.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.app.fde.EvalLabService;
import com.example.border.agentos.app.fde.EvalRunStore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 基于 PostgreSQL 的评估运行存储，读写前显式设置 {@code app.tenant_id} 以通过 RLS。
 *
 * <p>为什么明细用 JSONB 单列：运行记录不可变、只追加，
 * 整单写入/整单读取天然原子，无需为每次运行拆多表事务。
 */
public final class JdbcEvalRunStore implements EvalRunStore {

  public static final String MODE = "jdbc";

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String INSERT_SQL =
      "INSERT INTO agentos.eval_run"
          + " (tenant_id, run_id, created_at, total, passed, storage_mode, results_json)"
          + " VALUES (?,?,?,?,?,?,?::jsonb)";

  private static final String LIST_SQL =
      "SELECT run_id, tenant_id, created_at, total, passed, storage_mode, results_json"
          + " FROM agentos.eval_run WHERE tenant_id = ? ORDER BY created_at DESC, id DESC";

  private static final String GET_SQL =
      "SELECT run_id, tenant_id, created_at, total, passed, storage_mode, results_json"
          + " FROM agentos.eval_run WHERE tenant_id = ? AND run_id = ?";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final DataSource dataSource;

  /**
   * 构造 JDBC 存储。
   *
   * @param dataSource 数据源
   */
  public JdbcEvalRunStore(DataSource dataSource) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
  }

  @Override
  public String mode() {
    return MODE;
  }

  @Override
  public void save(String tenantId, EvalLabService.EvalRunRecord record) {
    String tenant = tenantId == null ? "" : tenantId;
    inTransaction(tenant, connection -> {
      try (PreparedStatement insert = connection.prepareStatement(INSERT_SQL)) {
        insert.setString(1, tenant);
        insert.setString(2, record.runId());
        insert.setTimestamp(3, Timestamp.from(record.createdAt()));
        insert.setInt(4, record.total());
        insert.setInt(5, record.passed());
        insert.setString(6, MODE);
        insert.setString(7, toJson(record.results()));
        insert.executeUpdate();
      }
      return null;
    });
  }

  @Override
  public List<EvalLabService.EvalRunRecord> list(String tenantId) {
    String tenant = tenantId == null ? "" : tenantId;
    return inTransaction(tenant, connection -> {
      try (PreparedStatement select = connection.prepareStatement(LIST_SQL)) {
        select.setString(1, tenant);
        try (ResultSet rows = select.executeQuery()) {
          List<EvalLabService.EvalRunRecord> records = new ArrayList<>(16);
          while (rows.next()) {
            records.add(mapRecord(rows));
          }
          return List.copyOf(records);
        }
      }
    });
  }

  @Override
  public Optional<EvalLabService.EvalRunRecord> get(String tenantId, String runId) {
    if (runId == null) {
      return Optional.empty();
    }
    String tenant = tenantId == null ? "" : tenantId;
    return inTransaction(tenant, connection -> {
      try (PreparedStatement select = connection.prepareStatement(GET_SQL)) {
        select.setString(1, tenant);
        select.setString(2, runId);
        try (ResultSet rows = select.executeQuery()) {
          return rows.next() ? Optional.of(mapRecord(rows)) : Optional.<EvalLabService.EvalRunRecord>empty();
        }
      }
    });
  }

  private static EvalLabService.EvalRunRecord mapRecord(ResultSet rows) throws SQLException {
    Instant createdAt = rows.getTimestamp("created_at").toInstant();
    return new EvalLabService.EvalRunRecord(
        rows.getString("run_id"),
        rows.getString("tenant_id"),
        createdAt,
        rows.getInt("total"),
        rows.getInt("passed"),
        fromJson(rows.getString("results_json")),
        rows.getString("storage_mode"));
  }

  private static String toJson(List<EvalLabService.EvalSampleResult> results) {
    try {
      return MAPPER.writeValueAsString(results);
    } catch (Exception exception) {
      throw new IllegalStateException("评估结果序列化失败", exception);
    }
  }

  private static List<EvalLabService.EvalSampleResult> fromJson(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return MAPPER.readValue(json, new TypeReference<>() {});
    } catch (Exception exception) {
      throw new IllegalStateException("评估结果反序列化失败", exception);
    }
  }

  private <T> T inTransaction(String tenantId, SqlWork<T> work) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
          set.setString(1, tenantId);
          set.execute();
        }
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
      throw new CannotGetJdbcConnectionException("评估运行存储操作失败: " + exception.getMessage(), exception);
    }
  }

  @FunctionalInterface
  private interface SqlWork<T> {
    T run(Connection connection) throws SQLException;
  }
}
