# 架构说明

> 关于「本项目有什么用、能否作为智能体底座」的整体定位，见 [POSITIONING.md](POSITIONING.md)。

> 跨仓库六层组合（Markdown-first + LLM Wiki + Ontology + AI Agent + Harness + 数字员工）、
> 总体驱动入口、统一部署编排与欠缺能力清单，见 [ENTERPRISE_AI_COMPOSITION.md](ENTERPRISE_AI_COMPOSITION.md)。

## 定位

AgentOS Platform 是控制面与编排面：它不重新实现业务语义（属于 ontology-platform），也不重新实现智能体运行时（属于 agent-platform），而是承载两者之间的通道，并在其上叠加 AgentOS 层面的能力。

## 分层

```
┌──────────────────────────────────────────────┐
│ agentos-app         REST 入口、异常映射、装配   │
├──────────────────────────────────────────────┤
│ agentos-release-center   制品发布中心          │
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

## 身份与租户

所有业务端点都需要会话，租户由服务端会话推导。

| 要点 | 说明 |
|---|---|
| 会话头 | `X-AgentOS-Session: <token>` |
| 获取会话 | `POST /api/agentos/auth/login` |
| 登出 | `POST /api/agentos/auth/logout` |
| 公开端点 | `/api/agentos/health`、`/api/agentos/auth/*` |
| 租户来源 | 会话所属 Workspace 的归属，**不采信请求体或请求头中的 tenant** |
| 会话存储 | PostgreSQL（`agentos.session`、`agentos.session_revocation`），多实例共享；`agentos.session.store=memory` 仅用于测试 |

### 认证模式

身份由 `IdpAuthenticator` 决定，模式必须显式配置：

| 模式 | 配置 | 行为 |
|---|---|---|
| `demo`（默认） | `agentos.idp.mode=demo` | **不校验 IdP 令牌**，只认识已登记的演示账号。健康响应与登录页会显式标注 |
| `oidc` | `AGENTOS_IDP_MODE=oidc` 且配置 `issuer`、`client-id` | 验签 + 校验声明，身份取自令牌 `sub` |

OIDC 模式下（`agentos-app/.../security/oidc/`）：

```
解析结构 → 算法白名单 → 验签(JWKS 公钥) → iss/aud/exp/nbf/sub → 映射身份 → 签发会话
```

| 要点 | 说明 |
|---|---|
| 算法 | 只接受 RS256/384/512、ES256/384/512；**拒绝** `none` 与 HMAC（防算法混淆） |
| issuer | 精确匹配，不是前缀匹配 |
| 公钥 | 取自 `agentos.idp.jwks-uri`（缺省为 `<issuer>/.well-known/jwks.json`），TTL 缓存 |
| 身份来源 | 令牌 `sub`；请求体的 `userId` 在 OIDC 模式下被忽略 |
| Workspace / 角色 | 声明或组映射；缺 Workspace 直接拒绝，缺角色降级为 `VIEWER` |
| 会话令牌 | 平台签发的随机令牌，**不是** IdP 令牌（IdP 令牌无法被平台撤销） |

> `oidc` 模式缺少 `issuer` 或 `client-id` 时应用**启动失败**，不会静默回退到演示模式：
> 「以为接了 IdP 其实没有」比启动失败危险得多。

登录示例：


```powershell
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8082/api/agentos/auth/login `
  -ContentType "application/json" `
  -Body '{"userId":"demo-user","idpToken":"demo-idp-token"}'
$headers = @{ "X-AgentOS-Session" = $login.token }
Invoke-RestMethod -Method Post -Uri http://localhost:8082/api/agentos/bridge/context `
  -Headers $headers -ContentType "application/json" `
  -Body '{"workspaceId":"ws-a","task":"查询高风险客户订单","parameters":{}}'
```

> 请求体中的 `tenantId` 即使填写也不会生效：它被过滤器解析出的租户覆盖。

### 控制台（agentos-studio-web）

```
App
  → 未登录：LoginPage
  → 已登录：Workbench
       ├─ WorkbenchHeader      用户 / Workspace / 健康状态
       └─ workspace-registry   八个工作区的唯一注册表
            └─ 每个工作区 render() 对应一个页面组件
```

工作区是**数据驱动**的：导航与内容区都读同一张注册表，因此不会出现「菜单里有、内容区没有」的漂移。
每个工作区显式声明 `availability`：后端没有对应端点的工作区标记为不可用并给出原因，
而不是用示例数据填满界面。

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
    → ActionPostconditionGuard.verify
        读回查规则 → 回读业务状态 → 判定 → 失败则补偿
    → 状态映射 → BridgeActionResponse
```

**后置校验**：`VERIFIED` / `MISMATCH` / `ABSENT` / `NOT_CONFIGURED`。
`NOT_CONFIGURED` 表示动作成功但结果未被验证，**不等同于通过**：
未配置规则时响应与审计都会显式标注，而不是默认通过。
`MISMATCH` 与 `ABSENT` 返回 `POSTCONDITION_UNVERIFIED`（422），并尽力补偿；
补偿失败不会改写主判定，但会一并记录。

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
- 演示账号（`demo-user` / Workspace `ws-a`）由 `SecurityConfiguration` 硬编码，仅用于本地运行。
- 认证模式为 `demo` 时 IdP 令牌**不被校验**：这只是本地运行的便利，不是安全配置。
  生产部署必须设置 `AGENTOS_IDP_MODE=oidc` 并配置 `issuer`、`client-id`。
- 当前前端把 IdP 令牌直接交给后端，浏览器端的授权码（PKCE）重定向流程尚未实现。
