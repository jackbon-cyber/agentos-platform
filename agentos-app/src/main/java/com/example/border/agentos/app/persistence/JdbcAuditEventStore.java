// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\persistence\JdbcAuditEventStore.java
package com.example.border.agentos.app.persistence;

import com.example.border.agentos.app.audit.AuditDetailRedactor;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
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

/**
 * 基于 PostgreSQL 的审计存储。
 *
 * <p>为什么只追加：可修改或删除的审计记录在审计意义上不可信，
 * 因此这里不提供任何更新或删除方法，数据库权限也只授予 SELECT/INSERT。
 *
 * <p>为什么每次操作都设置 {@code app.tenant_id}：
 * 行级安全策略依赖它；不设置时策略不匹配任何行，
 * 结果是空而不是全部租户的数据。
 *
 * <p>为什么没有租户上下文时不回退到「查询全部」：
 * 「没有上下文」不等于「可以看所有租户」，那是最严重的一类越权。
 */
public final class JdbcAuditEventStore implements AuditEventStore {

  private static final String SET_TENANT_SQL = "SELECT set_config('app.tenant_id', ?, true)";

  private static final String INSERT_SQL =
      "INSERT INTO agentos.audit_event"
          + " (tenant_id, actor, action, target, result, detail, occurred_at)"
          + " VALUES (?,?,?,?,?,?,?)";

  private static final String BASE_SELECT =
      "SELECT tenant_id, actor, action, target, result, detail, occurred_at"
          + " FROM agentos.audit_event WHERE tenant_id = ?";

  private static final int DEFAULT_LIMIT = 200;

  private final DataSource dataSource;
  private final TenantContext tenantContext;

  /**
   * 构造存储。
   *
   * @param dataSource 数据源
   * @param tenantContext 请求级租户上下文
   */
  public JdbcAuditEventStore(DataSource dataSource, TenantContext tenantContext) {
    if (dataSource == null || tenantContext == null) {
      throw new IllegalArgumentException("数据源与租户上下文不能为空");
    }
    this.dataSource = dataSource;
    this.tenantContext = tenantContext;
  }

  @Override
  public void append(AuditEvent event) {
    if (event == null) {
      throw new IllegalArgumentException("审计事件不能为空");
    }
    Optional<String> tenantId = currentTenantId();
    if (tenantId.isEmpty()) {
      throw new IllegalStateException("写入审计必须处于租户上下文内");
    }
    try (Connection connection = dataSource.getConnection()) {
      // 关闭自动提交：set_config(..., true) 只在当前事务内有效，需要事务边界。
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId.get());
        try (PreparedStatement insert = connection.prepareStatement(INSERT_SQL)) {
          insert.setString(1, tenantId.get());
          insert.setString(2, event.actor());
          insert.setString(3, event.action().name());
          insert.setString(4, event.target());
          insert.setString(5, event.result().name());
          insert.setString(6, AuditDetailRedactor.redact(event.detail()));
          insert.setTimestamp(7, Timestamp.from(
              event.occurredAt() == null ? Instant.now() : event.occurredAt()));
          insert.executeUpdate();
        }
        connection.commit();
      } catch (SQLException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("写入审计失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public List<AuditEvent> search(String actor, String target, AuditAction action,
      Instant from, Instant to) {
    Optional<String> tenantId = currentTenantId();
    if (tenantId.isEmpty()) {
      return List.of();
    }
    StringBuilder sql = new StringBuilder(BASE_SELECT);
    List<Object> parameters = new ArrayList<>();
    parameters.add(tenantId.get());
    if (actor != null && !actor.isBlank()) {
      sql.append(" AND actor = ?");
      parameters.add(actor);
    }
    if (target != null && !target.isBlank()) {
      sql.append(" AND target = ?");
      parameters.add(target);
    }
    if (action != null) {
      sql.append(" AND action = ?");
      parameters.add(action.name());
    }
    if (from != null) {
      sql.append(" AND occurred_at >= ?");
      parameters.add(Timestamp.from(from));
    }
    if (to != null) {
      sql.append(" AND occurred_at <= ?");
      parameters.add(Timestamp.from(to));
    }
    sql.append(" ORDER BY occurred_at DESC LIMIT ").append(DEFAULT_LIMIT);

    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId.get());
        try (PreparedStatement select = connection.prepareStatement(sql.toString())) {
          for (int index = 0; index < parameters.size(); index++) {
            select.setObject(index + 1, parameters.get(index));
          }
          try (ResultSet rows = select.executeQuery()) {
            List<AuditEvent> events = new ArrayList<>();
            while (rows.next()) {
              events.add(new AuditEvent(
                  rows.getString("tenant_id"),
                  rows.getString("actor"),
                  AuditAction.valueOf(rows.getString("action")),
                  rows.getString("target"),
                  io.github.itaudio.agentplatform.spi.governance.AuditResult.valueOf(
                      rows.getString("result")),
                  rows.getString("detail"),
                  rows.getObject("occurred_at", java.time.OffsetDateTime.class).toInstant()));
            }
            return List.copyOf(events);
          }
        }
      } finally {
        connection.rollback();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("检索审计失败: " + exception.getMessage(), exception);
    }
  }

  @Override
  public long count() {
    Optional<String> tenantId = currentTenantId();
    if (tenantId.isEmpty()) {
      return 0L;
    }
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try {
        applyTenant(connection, tenantId.get());
        try (PreparedStatement select = connection.prepareStatement(
            "SELECT count(*) FROM agentos.audit_event WHERE tenant_id = ?")) {
          select.setString(1, tenantId.get());
          try (ResultSet rows = select.executeQuery()) {
            return rows.next() ? rows.getLong(1) : 0L;
          }
        }
      } finally {
        connection.rollback();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("统计审计失败: " + exception.getMessage(), exception);
    }
  }

  private Optional<String> currentTenantId() {
    return tenantContext.current().map(tenant -> tenant.value());
  }

  private static void applyTenant(Connection connection, String tenantId) throws SQLException {
    // 事务级设置（true）：连接回到池中时不残留上一个租户。
    try (PreparedStatement set = connection.prepareStatement(SET_TENANT_SQL)) {
      set.setString(1, tenantId);
      set.execute();
    }
  }
}
