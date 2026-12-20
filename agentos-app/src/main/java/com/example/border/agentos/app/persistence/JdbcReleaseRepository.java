// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcReleaseRepository.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.spi.release.ArtifactKind;
import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.platform.model.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import javax.sql.DataSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 基于 PostgreSQL 的发布存储。
 *
 * <p>为什么并发正确性交给数据库：先查后写在并发下存在检查与写入之间的窗口。
 * 发布时用 {@code pg_advisory_xact_lock} 按 (制品, 环境) 串行化，锁随事务结束自动释放，
 * 不需要额外的锁表，也不会因异常路径漏放锁。
 *
 * <p>为什么每次都设置 {@code app.tenant_id}：行级安全策略依赖它；
 * 不设置时策略不匹配任何行，结果是空而不是全部租户的数据。
 */
public final class JdbcReleaseRepository implements ReleaseRepository {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String LOCK_SQL = "SELECT pg_advisory_xact_lock(hashtext(?))";

  private static final String INSERT_VERSION_SQL =
      "INSERT INTO agentos.artifact_version"
          + " (tenant_id, artifact_id, artifact_kind, version, content_ref, description, created_at)"
          + " VALUES (?,?,?,?,?,?,?)";

  private static final String SELECT_VERSION_SQL =
      "SELECT artifact_id, artifact_kind, version, content_ref, description, created_at"
          + " FROM agentos.artifact_version WHERE tenant_id = ? AND artifact_id = ? AND version = ?";

  private static final String LIST_VERSIONS_SQL =
      "SELECT artifact_id, artifact_kind, version, content_ref, description, created_at"
          + " FROM agentos.artifact_version WHERE tenant_id = ? AND artifact_id = ?"
          + " ORDER BY created_at DESC, id DESC";

  private static final String INSERT_RELEASE_SQL =
      "INSERT INTO agentos.release_record"
          + " (tenant_id, artifact_id, version, environment, canary_percent, operator, rollback,"
          + " released_at) VALUES (?,?,?,?,?,?,?,?)";

  private static final String LIST_RELEASES_SQL =
      "SELECT artifact_id, version, environment, canary_percent, operator, rollback, released_at"
          + " FROM agentos.release_record"
          + " WHERE tenant_id = ? AND artifact_id = ? AND environment = ?"
          + " ORDER BY released_at DESC, id DESC";

  private final DataSource dataSource;
  private final TenantContext tenantContext;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   * @param tenantContext 请求级租户上下文
   */
  public JdbcReleaseRepository(DataSource dataSource, TenantContext tenantContext) {
    if (dataSource == null || tenantContext == null) {
      throw new IllegalArgumentException("数据源与租户上下文不能为空");
    }
    this.dataSource = dataSource;
    this.tenantContext = tenantContext;
  }

  @Override
  public void saveVersion(ArtifactVersion version) {
    String tenantId = requireTenant();
    inTransaction(
        connection -> {
          try (PreparedStatement insert = connection.prepareStatement(INSERT_VERSION_SQL)) {
            insert.setString(1, tenantId);
            insert.setString(2, version.artifactId());
            insert.setString(3, version.artifactKind().name());
            insert.setString(4, version.version());
            insert.setString(5, version.contentRef());
            insert.setString(6, version.description());
            insert.setTimestamp(7, Timestamp.from(version.createdAt()));
            insert.executeUpdate();
          } catch (SQLException exception) {
            if (isUniqueViolation(exception)) {
              throw new DuplicateKeyException("版本已存在: " + version.version(), exception);
            }
            throw exception;
          }
          return null;
        });
  }

  @Override
  public Optional<ArtifactVersion> findVersion(String artifactId, String version) {
    String tenantId = requireTenant();
    return inTransaction(
        connection -> {
          try (PreparedStatement select = connection.prepareStatement(SELECT_VERSION_SQL)) {
            select.setString(1, tenantId);
            select.setString(2, artifactId);
            select.setString(3, version);
            try (ResultSet rows = select.executeQuery()) {
              return rows.next() ? Optional.of(mapVersion(rows)) : Optional.<ArtifactVersion>empty();
            }
          }
        });
  }

  @Override
  public List<ArtifactVersion> listVersions(String artifactId) {
    String tenantId = requireTenant();
    return inTransaction(
        connection -> {
          try (PreparedStatement select = connection.prepareStatement(LIST_VERSIONS_SQL)) {
            select.setString(1, tenantId);
            select.setString(2, artifactId);
            try (ResultSet rows = select.executeQuery()) {
              List<ArtifactVersion> versions = new ArrayList<>();
              while (rows.next()) {
                versions.add(mapVersion(rows));
              }
              return List.copyOf(versions);
            }
          }
        });
  }

  @Override
  public <T> T withEnvironmentLock(
      String artifactId, ReleaseEnvironment environment, Function<List<ReleaseRecord>, T> work) {
    String tenantId = requireTenant();
    return inTransaction(
        connection -> {
          // 按 (租户, 制品, 环境) 加排他锁：锁随事务结束释放，读取与写入在同一临界区内。
          try (PreparedStatement lock = connection.prepareStatement(LOCK_SQL)) {
            lock.setString(1, tenantId + ":" + artifactId + ":" + environment.name());
            lock.execute();
          }
          List<ReleaseRecord> history = new ArrayList<>();
          try (PreparedStatement select = connection.prepareStatement(LIST_RELEASES_SQL)) {
            select.setString(1, tenantId);
            select.setString(2, artifactId);
            select.setString(3, environment.name());
            try (ResultSet rows = select.executeQuery()) {
              while (rows.next()) {
                history.add(mapRelease(rows));
              }
            }
          }
          return work.apply(List.copyOf(history));
        });
  }

  @Override
  public void appendRelease(ReleaseRecord record) {
    String tenantId = requireTenant();
    inTransaction(
        connection -> {
          try (PreparedStatement insert = connection.prepareStatement(INSERT_RELEASE_SQL)) {
            insert.setString(1, tenantId);
            insert.setString(2, record.artifactId());
            insert.setString(3, record.version());
            insert.setString(4, record.environment().name());
            insert.setInt(5, record.canaryPercent());
            insert.setString(6, record.operator());
            insert.setBoolean(7, record.rollback());
            insert.setTimestamp(8, Timestamp.from(record.releasedAt()));
            insert.executeUpdate();
          }
          return null;
        });
  }

  private static ArtifactVersion mapVersion(ResultSet rows) throws SQLException {
    return new ArtifactVersion(
        rows.getString("artifact_id"),
        ArtifactKind.valueOf(rows.getString("artifact_kind")),
        rows.getString("version"),
        rows.getString("content_ref"),
        rows.getString("description"),
        rows.getObject("created_at", java.time.OffsetDateTime.class).toInstant());
  }

  private static ReleaseRecord mapRelease(ResultSet rows) throws SQLException {
    return new ReleaseRecord(
        rows.getString("artifact_id"),
        rows.getString("version"),
        ReleaseEnvironment.valueOf(rows.getString("environment")),
        rows.getInt("canary_percent"),
        rows.getString("operator"),
        rows.getBoolean("rollback"),
        rows.getObject("released_at", java.time.OffsetDateTime.class).toInstant());
  }

  private static boolean isUniqueViolation(SQLException exception) {
    // 23505 = unique_violation
    return "23505".equals(exception.getSQLState());
  }

  private String requireTenant() {
    // 「没有上下文」不等于「可以看所有租户」：宁可失败，也不回退到全量。
    return tenantContext
        .current()
        .map(tenant -> tenant.value())
        .orElseThrow(() -> new IllegalStateException("发布操作必须处于租户上下文内"));
  }

  private <T> T inTransaction(SqlWork<T> work) {
    try (Connection connection = dataSource.getConnection()) {
      // set_config(..., true) 只在当前事务内有效，因此必须显式开启事务。
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, requireTenant());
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
      throw new CannotGetJdbcConnectionException("发布存储操作失败: " + exception.getMessage(),
          exception);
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
