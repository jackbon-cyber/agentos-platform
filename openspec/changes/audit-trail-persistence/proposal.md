# Proposal · 审计轨迹持久化

## What & Why

AgentOS 目前的动作审计是内存实现（`InMemoryActionAudit`）：进程重启即丢，多副本之间也互不可见。审计轨迹是事后追责的唯一依据，丢失意味着「发生过什么」无法回答。

上游 `agent-platform` 已提供治理契约：`AuditEvent`（租户、主体、动作、目标、结果、详情、时间）、`AuditEventStore`（append/search/count）、`GovernanceAuditRecorder`、`RedactionPolicy`（敏感键脱敏）与 `ApprovalGate`。AgentOS 缺的是**持久化实现与检索端点**。

审计数据本身是敏感信息：详情里可能带凭据或个人信息。因此写入前必须脱敏，且读取必须受租户隔离。

## Non-goals

- 不重写上游审计契约或审批闸门。
- 不做审计数据的归档到冷存储（上游 `AuditSinkPort.archiveBefore` 已定义，后续可接）。
- 不做实时告警或指标聚合。
- 不允许修改或删除已写入的审计记录。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-app` 迁移 | `V4__audit.sql`：`agentos.audit_event`（含租户列与 RLS） |
| `agentos-app` | `JdbcAuditEventStore implements AuditEventStore` |
| `agentos-app` | `GET /api/agentos/audit/events`：按动作/时间/目标检索 |
| 配置 | `agentos.audit.enabled`、保留天数 |
| 测试 | 追加/检索/计数、脱敏、租户隔离、REST、未认证 401 |

## 影响

- 向后兼容：全部为新增；`InMemoryActionAudit` 保留用于测试。
- 安全影响：审计表启用 RLS；写入前经 `RedactionPolicy` 脱敏；只追加，不提供更新/删除端点。
