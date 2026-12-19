# Design · 多实例共享登录会话

## 上下文

`SessionTenantFilter` 从 `X-AgentOS-Session` 取令牌，查 `Map<String, Session>`，再经 `TenantResolver` 校验并推导租户。`SsoService` 另持有内存的 `loggedOutTokens` 与 `disabledUsers`。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 存储 | PostgreSQL / Redis | PostgreSQL | 已在部署中，数据量小，复用迁移与备份 | Redis 需新增部署单元、监控与备份；会话量远低于其适用阈值 |
| 共享范围 | 仅映射 / 映射 + 失效 | 映射 + 失效 | 只共享映射时登出在别的实例无效 | 范围最小但留下安全漏洞 |
| 过期清理 | 惰性 / 定时 | 惰性 | 无需调度器，行为可预测 | 定时任务需额外调度与测试；不清理会无限增长 |
| 默认实现 | 数据库 / 内存 | 数据库 | 内存默认会让本地「以为共享了」 | 内存默认更快但易误用 |
| 失效语义 | 删除会话行 / 单独黑名单 | 删除会话行 + 黑名单表 | 删除即失效，登出后不留可用令牌 | 只靠黑名单需额外判断，且过期行仍在 |

## 端口设计

```
SessionStore
  save(Session)          // 登录
  find(String token)     // 读取（惰性删除过期）
  revoke(String token)   // 登出
  revokeAllForUser(String userId)  // 停用账号
  isRevoked(String token)
```

形状参照上游 `AgentSessionStore`（`create` / `find` / `update` / `listAll` / `tryAcquireTurn` / `releaseTurn`），但语义不同：上游是**智能体执行会话**，我们是**登录会话**，因此不直接复用它的类型。

## 数据模型

```sql
CREATE TABLE agentos.session (
  token       VARCHAR(128) PRIMARY KEY,
  user_id     VARCHAR(128) NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  role        VARCHAR(64)  NOT NULL,
  provider    VARCHAR(32)  NOT NULL,
  tenant_id   VARCHAR(128) NOT NULL,
  expires_at  TIMESTAMPTZ  NOT NULL,
  created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE agentos.session_revocation (
  token      VARCHAR(128) PRIMARY KEY,
  user_id    VARCHAR(128),
  revoked_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

行级安全沿用 `agentos.idempotency_record` 的 `app.tenant_id` 策略。注意：登录时尚无租户上下文，因此**认证查询需要以可读全局的方式执行**，这一点必须在策略中显式处理，否则会出现「登录成功但下一个请求查不到会话」。

## 风险

| 风险 | 处置 |
|---|---|
| 每个请求多一次数据库往返 | 接受；必要时在 `SessionStore` 调用处加本地缓存，不改存储 |
| 认证查询与 RLS 冲突 | 为会话表使用不依赖租户的读取路径，并在测试中覆盖「登录后立即请求」 |
| 惰性删除并发冲突 | 删除使用 `DELETE ... WHERE expires_at < now()`，幂等 |
| 多实例测试成本 | 用两个独立的 `ApplicationContext`（不同端口）验证共享，而不是仅测存储类 |

## 验收

- 两个实例共享同一数据库：A 登录 → B 可用；A 登出 → B 拒绝。
- 过期令牌被拒绝且被清理。
- 请求体自报租户仍被忽略（回归）。
- 全部既有测试保持通过。
