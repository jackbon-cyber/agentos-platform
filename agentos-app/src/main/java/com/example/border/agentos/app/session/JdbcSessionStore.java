// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\session\JdbcSessionStore.java
package com.example.border.agentos.app.session;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * 基于 PostgreSQL 的会话存储，使多副本部署共享同一份会话与登出状态。
 *
 * <p>为什么不套用行级安全策略：登录发生在「还不知道租户」的时刻，
 * 认证查询必须先于租户上下文；若策略依赖 {@code app.tenant_id}，
 * 会出现「登录成功、下一个请求却查不到会话」。详见 {@code V2__session.sql}。
 *
 * <p>为什么读取时先删过期行：过期会话必须不可用，同时表不能无限增长。
 * 惰性清理不需要额外的调度器，行为也更可预测。
 *
 * <p>为什么用 {@code ON CONFLICT DO UPDATE} 而不是先查后插：并发登录同一令牌时，
 * 先查后插存在检查与写入之间的窗口，会撞上主键冲突并抛出未处理异常。
 */
public final class JdbcSessionStore implements SessionStore {

  private static final String UPSERT_SQL =
      "INSERT INTO agentos.session "
          + "(token, user_id, workspace_id, role, provider, tenant_id, expires_at) "
          + "VALUES (?, ?, ?, ?, ?, ?, ?) "
          + "ON CONFLICT (token) DO UPDATE SET "
          + "user_id = EXCLUDED.user_id, workspace_id = EXCLUDED.workspace_id, "
          + "role = EXCLUDED.role, provider = EXCLUDED.provider, "
          + "tenant_id = EXCLUDED.tenant_id, expires_at = EXCLUDED.expires_at";

  private static final String CLEAR_REVOCATION_SQL =
      "DELETE FROM agentos.session_revocation WHERE token = ?";

  /** 读取时顺带删除过期行：一条语句同时完成「判定」与「清理」。 */
  private static final String DELETE_EXPIRED_SQL =
      "DELETE FROM agentos.session WHERE token = ? AND expires_at <= ?";

  private static final String SELECT_SQL =
      "SELECT token, user_id, workspace_id, role, provider, tenant_id, expires_at "
          + "FROM agentos.session WHERE token = ?";

  private static final String INSERT_REVOCATION_SQL =
      "INSERT INTO agentos.session_revocation (token, user_id) VALUES (?, ?) "
          + "ON CONFLICT (token) DO NOTHING";

  private static final String DELETE_SESSION_SQL = "DELETE FROM agentos.session WHERE token = ?";

  private static final String SELECT_USER_SQL =
      "SELECT user_id FROM agentos.session WHERE token = ?";

  private static final String REVOKE_ALL_SQL =
      "INSERT INTO agentos.session_revocation (token, user_id) "
          + "SELECT token, user_id FROM agentos.session WHERE user_id = ? "
          + "ON CONFLICT (token) DO NOTHING";

  private static final String DELETE_ALL_SQL = "DELETE FROM agentos.session WHERE user_id = ?";

  private static final String SELECT_REVOKED_SQL =
      "SELECT 1 FROM agentos.session_revocation WHERE token = ?";

  private final DataSource dataSource;
  private final Clock clock;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   */
  public JdbcSessionStore(DataSource dataSource) {
    this(dataSource, Clock.systemUTC());
  }

  JdbcSessionStore(DataSource dataSource, Clock clock) {
    if (dataSource == null) {
      throw new IllegalArgumentException("数据源不能为空");
    }
    this.dataSource = dataSource;
    this.clock = clock;
  }

  @Override
  public void save(LoginSession session) {
    try (Connection connection = dataSource.getConnection()) {
      try (PreparedStatement clear = connection.prepareStatement(CLEAR_REVOCATION_SQL)) {
        // 重新登录必须让旧的撤销记录失效，否则用户登出再登录仍被拒绝。
        clear.setString(1, session.token());
        clear.executeUpdate();
      }
      try (PreparedStatement upsert = connection.prepareStatement(UPSERT_SQL)) {
        upsert.setString(1, session.token());
        upsert.setString(2, session.userId());
        upsert.setString(3, session.workspaceId());
        upsert.setString(4, session.role());
        upsert.setString(5, session.provider());
        upsert.setString(6, session.tenantId());
        upsert.setObject(7, OffsetDateTime.ofInstant(session.expiresAt(), ZoneOffset.UTC));
        upsert.executeUpdate();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("会话写入失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public Optional<LoginSession> find(String token) {
    Instant now = clock.instant();
    try (Connection connection = dataSource.getConnection()) {
      purgeExpired(connection, token, now);
      if (isRevoked(connection, token)) {
        return Optional.empty();
      }
      try (PreparedStatement select = connection.prepareStatement(SELECT_SQL)) {
        select.setString(1, token);
        try (ResultSet rows = select.executeQuery()) {
          if (!rows.next()) {
            return Optional.empty();
          }
          return Optional.of(
              new LoginSession(
                  rows.getString("token"),
                  rows.getString("user_id"),
                  rows.getString("workspace_id"),
                  rows.getString("role"),
                  rows.getString("provider"),
                  rows.getString("tenant_id"),
                  rows.getObject("expires_at", OffsetDateTime.class).toInstant()));
        }
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("会话读取失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public void revoke(String token) {
    try (Connection connection = dataSource.getConnection()) {
      String userId = findUserId(connection, token);
      recordRevocation(connection, token, userId);
      try (PreparedStatement delete = connection.prepareStatement(DELETE_SESSION_SQL)) {
        delete.setString(1, token);
        delete.executeUpdate();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("会话撤销失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public void revokeAllForUser(String userId) {
    try (Connection connection = dataSource.getConnection()) {
      try (PreparedStatement revokeAll = connection.prepareStatement(REVOKE_ALL_SQL)) {
        revokeAll.setString(1, userId);
        revokeAll.executeUpdate();
      }
      try (PreparedStatement deleteAll = connection.prepareStatement(DELETE_ALL_SQL)) {
        deleteAll.setString(1, userId);
        deleteAll.executeUpdate();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("按用户撤销会话失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public boolean isRevoked(String token) {
    try (Connection connection = dataSource.getConnection()) {
      return isRevoked(connection, token);
    } catch (SQLException exception) {
      throw new IllegalStateException("撤销状态读取失败: " + exception.getMessage(), exception);
    }
  }

  private void purgeExpired(Connection connection, String token, Instant now) throws SQLException {
    try (PreparedStatement delete = connection.prepareStatement(DELETE_EXPIRED_SQL)) {
      delete.setString(1, token);
      delete.setObject(2, OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
      delete.executeUpdate();
    }
  }

  private boolean isRevoked(Connection connection, String token) throws SQLException {
    try (PreparedStatement select = connection.prepareStatement(SELECT_REVOKED_SQL)) {
      select.setString(1, token);
      try (ResultSet rows = select.executeQuery()) {
        return rows.next();
      }
    }
  }

  private String findUserId(Connection connection, String token) throws SQLException {
    try (PreparedStatement select = connection.prepareStatement(SELECT_USER_SQL)) {
      select.setString(1, token);
      try (ResultSet rows = select.executeQuery()) {
        return rows.next() ? rows.getString("user_id") : null;
      }
    }
  }

  private void recordRevocation(Connection connection, String token, String userId)
      throws SQLException {
    try (PreparedStatement insert = connection.prepareStatement(INSERT_REVOCATION_SQL)) {
      insert.setString(1, token);
      insert.setString(2, userId);
      insert.executeUpdate();
    }
  }
}
