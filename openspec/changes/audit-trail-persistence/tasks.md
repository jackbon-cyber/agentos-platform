# Tasks · 审计轨迹持久化

## 依赖关系

```
T1 ─► T2 ─► T3 ─┬─► T4
                └─► T5
```

## 1. 表与迁移

- [x] 1.1 `V4__audit.sql`：`agentos.audit_event`（含 `tenant_id`、`occurred_at` 索引）
- [x] 1.2 启用并 FORCE 行级安全，策略基于 `app.tenant_id`
- [x] 1.3 只授予 `SELECT, INSERT`（无 UPDATE/DELETE）

## 2. 持久化存储

- [x] 2.1 `JdbcAuditEventStore implements AuditEventStore`
- [x] 2.2 `append`：设置租户上下文；详情写入前经 `RedactionPolicy`
- [x] 2.3 `search`：按主体、目标、动作、时间区间过滤
- [x] 2.4 `count`
- [x] 2.5 单元测试：追加后可检索、计数、动作过滤、时间过滤、跨租户不可见、无租户上下文返回空

## 3. 脱敏

- [x] 3.1 敏感键（password/token/secret/key）值被替换为掩码
- [x] 3.2 单元测试：含密码的详情不落明文；普通详情原样

## 4. REST 检索

- [x] 4.1 `AuditController`：`GET /api/agentos/audit/events`
- [x] 4.2 查询参数：`action`、`from`、`to`、`target`
- [x] 4.3 单元测试：空条件返回全部、按动作过滤、非法动作返回 400

## 5. 认证与回归

- [x] 5.1 端到端：未认证 401；已认证 200（`agentos-e2e/tests/audit-trail.spec.ts`）
- [x] 5.2 端到端：只有读端点（无更新/删除）（同上，POST 返回 404/405）
- [x] 5.3 参数校验：负数保留天数启动失败
- [x] 5.4 全量后端测试通过
- [x] 5.5 文档同步并推送
