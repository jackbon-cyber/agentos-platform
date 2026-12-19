# 架构说明

## 定位

AgentOS Platform 是控制面与编排面：它不重新实现业务语义（属于 ontology-platform），也不重新实现智能体运行时（属于 agent-platform），而是承载两者之间的通道，并在其上叠加 AgentOS 层面的能力。

## 分层

```
┌──────────────────────────────────────────────┐
│ agentos-app         REST 入口、异常映射、装配   │
├──────────────────────────────────────────────┤
│ agentos-ontology-bridge   agentos-agent-bridge │
│              （上游能力适配）                  │
├──────────────────────────────────────────────┤
│ agentos-spi         跨平台契约（无框架依赖）     │
└──────────────────────────────────────────────┘
        │                        │
        ▼                        ▼
 ontology-platform        agent-platform
```

依赖规则：

- `spi` 不依赖任何上层模块，也不依赖 Spring。
- `bridge` 依赖 `spi` 与上游构件。
- `app` 依赖 `bridge` 与 `spi`，负责装配。
- 反向依赖一律禁止。

## 关键决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 与上游集成方式 | 复制源码 / 直接依赖 / Maven 构件 | Maven 构件 | 上游演进可随版本升级获得 | 复制源码会分叉；直接依赖源码目录无法独立构建 |
| 工程形态 | 加入已有平台 / 独立工程 | 独立工程 | 职责边界清晰，可独立发布 | 并入任一平台都会破坏其单一职责 |
| 多租户隔离 | 仅应用层过滤 / 数据库 RLS | 应用层 + RLS | 应用层漏写条件时数据库仍兜底 | 仅应用层无法防御遗漏；仅 RLS 难以调试 |
| 幂等存储 | 内存 / 数据库 | 数据库 | 重启后仍能防止副作用重放 | 内存实现重启即失效，带副作用的动作会被重放 |
| 幂等写入方式 | 先查后插 / 插入并捕获冲突 | 插入并捕获唯一冲突 | 唯一约束是原子保证 | 先查后插在并发下存在检查与写入之间的窗口 |
| Action 状态映射 | 直接透传上游枚举 / 显式映射 | 显式映射 | 上游改名不会静默改变对外契约 | 透传会把上游内部枚举泄漏成对外契约 |

## 请求路径

### 语义上下文

```
BridgeController.context
  → OntologyContextAdapter（校验 → 映射）
    → ContextPipeline.build(ContextRequest)
      → ContextPackage
    → BridgeContextResponse
```

### MCP 调用

```
BridgeController.mcp
  → OntologyMcpAdapter
    → McpServer.call(tool, arguments)
      → 未知工具 → BridgeException(UNKNOWN_MCP_TOOL)
```

### Action 执行

```
BridgeController.action
  → OntologyActionAdapter
    → ActionValidationChain
        1. AuthorizationChecker（租户/RBAC）
        2. PreconditionChecker（业务前置）
        3. IdempotencyStore.tryAcquire（数据库唯一约束）
        失败即短路，绝不执行副作用
    → ActionEngine.execute
    → 状态映射 → BridgeActionResponse
```

顺序不可调整：幂等占用必须在副作用之前，授权必须在幂等之前（否则未授权请求也会占用幂等键，导致合法重试被拒）。

## 错误处理

错误码在 `AgentOsErrorCode` 集中定义，HTTP 状态的映射只存在于 `GlobalExceptionHandler` 一处。这样保证同一错误在任意端点返回相同的状态码与 `code`。

## 数据模型

`agentos` schema 独立于上游表，避免迁移脚本与表名冲突。

```sql
CREATE TABLE agentos.idempotency_record (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  action_id VARCHAR(128) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT idempotency_record_tenant_key_uk UNIQUE (tenant_id, idempotency_key)
);
```

唯一约束以 `tenant_id` 为前缀：不同租户使用相同幂等键是合法的。

行级安全策略以会话变量 `app.tenant_id` 为准，写入前由 `JdbcIdempotencyStore` 通过 `set_config(..., true)` 在当前事务内设置。

> 重要：PostgreSQL 中超级用户与表属主**默认绕过** RLS。因此迁移脚本执行 `FORCE ROW LEVEL SECURITY`，并创建非超级用户的应用角色 `agentos_app` 供应用连接使用。以 `postgres` 身份运行时，「启用了 RLS」并不成立。相关测试也以该角色连接，否则无法验证策略真实生效。

## 已知边界

- `ActionValidationChain` 的授权与前置检查在阶段 0 使用可替换的最小实现，接入真实 RBAC 与业务规则时会替换为上游实现。
- 控制台未做鉴权：它假设运行在受信网络内。对外暴露前必须加认证。
