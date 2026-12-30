# Design · 审计轨迹持久化

## 上下文

现有 `InMemoryActionAudit` 重启即丢、多副本不可见。审计是事后追责的唯一依据，丢失等于无法回答「发生过什么」。

上游已定义治理契约（`AuditEvent`、`AuditEventStore`、`GovernanceAuditRecorder`、`RedactionPolicy`、`ApprovalGate`），缺的是持久化实现与受控检索。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 是否自建审计契约 | 自建 / 复用上游 | 复用上游 | `AuditEvent`/`AuditEventStore` 已定义完整语义 | 自建会让审计在两个体系间分裂 |
| 存储 | 内存 / PostgreSQL | PostgreSQL | 审计必须跨重启与跨副本可见 | 内存实现在重启后无法追责 |
| 可变性 | 可更新 / 只追加 | 只追加 | 可修改的审计记录在法律与审计意义上不可信 | 可更新等于给了抹除证据的入口 |
| 脱敏位置 | 读取时 / 写入时 | 写入时 | 明文一旦落盘，任何读取路径（含备份、导出）都会泄漏 | 只在读取时脱敏，落盘仍是明文 |
| 脱敏失败 | 放行 / 拒绝 | 不写入原文 | 宁可记录掩码，也不能落明文 | 放行等于把敏感信息写进审计 |
| 租户隔离 | 应用层过滤 / RLS | RLS + 应用层 | 应用层忘拼条件时数据库仍是最后防线 | 只靠应用层，一次遗漏就是跨租户泄漏 |
| 无租户上下文 | 返回全部 / 返回空 | 返回空 | 「没有上下文」不等于「可以看所有租户」 | 返回全部是最严重的一类越权 |
| 检索端点 | 公开 / 认证 | 认证 | 审计含主体与目标，属敏感信息 | 公开会泄漏内部动作与人员 |
| 保留策略 | 永久 / 可配置 | 可配置（默认 365 天） | 无限增长会拖慢检索；合规通常有最短保留要求 | 永久保存需要归档方案，超出本变更 |

## 结构

```
agentos-app
  db/migration/V4__audit.sql
      CREATE TABLE agentos.audit_event (
        id BIGSERIAL PK, tenant_id, actor, action, target, result,
        detail, occurred_at)
      ALTER TABLE ... ENABLE/FORCE ROW LEVEL SECURITY
      策略: tenant_id = current_setting('app.tenant_id', true)

  persistence/JdbcAuditEventStore implements AuditEventStore
      append(event)  // detail 已经过脱敏
      search(actor, target, action, from, to)
      count()

  web/AuditController
      GET /api/agentos/audit/events   // 认证 + 租户作用域
```

## 关键取舍

- **脱敏在写入时**：明文一旦落盘，备份与导出都是泄漏面。
- **RLS + 应用层双保险**：`current_setting('app.tenant_id', true)` 在未设置时返回空，策略因此不匹配任何行，得到空结果而不是全量。
- **只追加**：不提供更新/删除端点，也不为应用角色授予 UPDATE/DELETE。

## 风险

| 风险 | 处置 |
|---|---|
| 审计写入失败影响主流程 | 记录失败但不吞掉：写入异常必须记录日志；由调用方决定是否阻断 |
| 表无限增长 | 保留天数配置 + 按 `occurred_at` 建索引 |
| 详情含敏感信息 | 写入前经 `RedactionPolicy` |
| 应用角色越权读取 | RLS FORCE + 非属主角色（沿用 V1 约定） |

## 验收

- 追加、检索（按动作/时间/目标）、计数正确。
- 含密码的详情不落明文。
- 跨租户不可见；无租户上下文返回空。
- REST：已认证 200、未认证 401、只有读端点。
- 非法保留天数启动失败。
