# 设计 · Ontology↔Agent 语义桥

## 1. 背景与约束

- 上游 `ontology-platform` 已提供：`ContextPipeline`、`McpServer`、`BusinessService`、`ActionEngine`、`ContextPermissionFilter`、多租户与 RLS。
- 上游 `agent-platform` 已提供：17 层端口架构、`AgentCapability` 扩展点、`CapabilityContext#contributePrompt`、Harness、Memory、Skill、MCP、Sandbox。
- Java 21；Spring Boot；PostgreSQL 16 + pgvector。
- 本变更**不复制上游源码**，只依赖其公开类型。

## 2. 模块划分

```
agentos-platform
├── agentos-bom               依赖版本统一
├── agentos-spi               跨平台契约（Bridge 请求/响应、错误码）
├── agentos-ontology-bridge   本体能力适配：上下文、MCP、Action 校验
├── agentos-agent-bridge      智能体能力适配：Capability 注册、上下文注入
├── agentos-app               Spring Boot 入口 + REST 控制器
├── agentos-studio-web        React + Vite + AntD 控制台
└── agentos-e2e               Playwright 联调 + Docker Compose
```

依赖方向：`app → bridge → spi`，`bridge → 上游`。`spi` 不依赖上游。

## 3. 关键设计决策

### D1：桥接层只做适配，不重写业务

`agentos-ontology-bridge` 内部只调用 `BusinessService`（REST/MCP/SDK 的单一实现入口），不得直接访问数据库或重写 `ContextPipeline` 逻辑。

**理由**：上游已经把业务语义收敛到一个实现入口，下游再写一份就会分叉。

### D2：上下文注入走 `CapabilityContext#contributePrompt`

`agentos-agent-bridge` 实现 `AgentCapability`，在 `apply` 阶段把语义子图渲染成提示词片段，优先级使用 `PromptPriority` 既有枚举。

**理由**：能力是加法的，不污染上游装配；提示词由合成器统一渲染，顺序可复现。

### D3：Action 校验前置，失败不落副作用

Action 请求进入 `ActionEngine` 前，依次执行：权限 → 前置条件 → 幂等键 → 规则。任一失败立即返回，不调用 `ActionExecutor`。

**理由**：副作用一旦发生就不可撤销，校验必须在执行前。

### D4：幂等键持久化

幂等键记录存 PostgreSQL（与业务数据同库，复用 RLS 租户隔离），唯一约束 `(tenant_id, idempotency_key)`。

**理由**：内存存储在重启后失效，会重复执行有副作用的操作。

### D5：错误码集中定义

`agentos-spi` 中定义 `AgentOsErrorCode` 枚举（如 `TASK_REQUIRED`、`WORKSPACE_REQUIRED`、`UNKNOWN_MCP_TOOL`、`IDEMPOTENCY_CONFLICT`、`PRECONDITION_FAILED`、`UNAUTHORIZED`）。

**理由**：避免魔法字符串，前端可据此本地化。

## 4. 数据流

```
前端 / 外部调用方
   │  POST /api/agentos/bridge/context
   ▼
BridgeController (agentos-app)
   ▼
OntologyContextAdapter
   ▼
BusinessService#buildContext  ──► ContextPipeline ──► ContextPermissionFilter
   ▼
ContextPackage → BridgeContextResponse (DTO)
   ▼
前端可视化
```

```
POST /api/agentos/bridge/action
   ▼
OntologyActionAdapter
   ├── AuthorizationChecker  (失败 → UNAUTHORIZED)
   ├── PreconditionChecker   (失败 → PRECONDITION_FAILED)
   ├── IdempotencyStore      (冲突 → IDEMPOTENCY_CONFLICT)
   └── RuleEvaluator         (失败 → RULE_VIOLATED)
   ▼
ActionEngine#execute → ActionOutcome
```

## 5. 接口契约

### POST /api/agentos/bridge/context

请求：

```json
{ "tenantId": "t-1", "workspaceId": "ws-a", "task": "查询高风险客户订单", "parameters": {} }
```

响应：

```json
{
  "workspaceId": "ws-a",
  "stages": ["TASK_ANALYSIS", "..."],
  "modelVersion": "ontology-v3",
  "generatedAt": "2026-12-19T08:00:00Z",
  "objects": [ { "id": "C001", "type": "Customer", "properties": {} } ],
  "rules": ["high_risk"],
  "evidence": [ { "subject": "Customer:C001", "source": null, "modelVersion": "ontology-v3" } ]
}
```

错误：

| 场景 | 状态码 | 错误码 |
|---|---|---|
| task 为空 | 400 | `TASK_REQUIRED` |
| workspaceId 为空 | 400 | `WORKSPACE_REQUIRED` |
| 未授权 | 403 | `UNAUTHORIZED` |

### POST /api/agentos/bridge/mcp

请求：`{ "tool": "build_context", "arguments": { ... } }`
响应：`{ "success": true, "data": { ... } }`
错误：未知工具 → 400 `UNKNOWN_MCP_TOOL`。

### POST /api/agentos/bridge/action

请求：

```json
{ "actionId": "ChangeLevel", "idempotencyKey": "uuid", "parameters": { "customerId": "C001", "level": "VIP" } }
```

响应：`{ "actionId": "ChangeLevel", "status": "EXECUTED", "result": { ... } }`

错误：

| 场景 | 状态码 | 错误码 |
|---|---|---|
| 未授权 | 403 | `UNAUTHORIZED` |
| 前置条件不满足 | 409 | `PRECONDITION_FAILED` |
| 幂等键重复 | 409 | `IDEMPOTENCY_CONFLICT` |
| 规则拒绝 | 422 | `RULE_VIOLATED` |

## 6. 测试策略

| 层级 | 范围 | 工具 |
|---|---|---|
| 单元测试 | Adapter、DTO 转换、错误码映射、幂等存储 | JUnit 5 + AssertJ |
| 后端端到端 | 真实 HTTP + 真实 PostgreSQL，覆盖租户隔离、幂等、权限、异常 | Spring Boot Test + Testcontainers / Docker PostgreSQL |
| 前后端联调 | 控制台提交 → 断言接口与页面 | Playwright |
| 流程门禁 | OpenSpec artifact / validate / tasks | `verify-e2e.js` |

每条失败路径都必须有对应测试；不允许只有 happy path。

## 7. 风险

| 风险 | 影响 | 缓解 |
|---|---|---|
| 上游 SNAPSHOT 漂移 | 构建不可重现 | 记录上游 commit；后续收敛到版本矩阵 |
| 上游 API 变更 | 桥接层编译失败 | 只依赖公开稳定类型；CI 每次全量构建 |
| 语义子图过大 | 上下文溢出 | 由 `ContextPipeline` 规划阶段裁剪；桥接层不额外注入全量 schema |
| 幂等表膨胀 | 存储增长 | 定期归档过期幂等记录（后续变更） |

## 8. 变更影响

- 影响的已有类/接口：无（新工程）。
- 是否破坏向后兼容：否。
- 调用方需配合的修改：无。
- 旧代码能否与新代码共存：可以，上游未改动。
