# 模块职责

## agentos-spi

跨平台契约层，**不依赖 Spring**，可被任意协议（REST / MCP / SDK）复用。

| 包 | 内容 |
|---|---|
| `spi.dto` | `BridgeContextRequest/Response`、`BridgeMcpRequest/Response`、`BridgeActionRequest/Response` |
| `spi.error` | `AgentOsErrorCode`（错误码 + HTTP 状态 + 默认消息）、`BridgeException` |
| `spi.validation` | `BridgeRequestValidator`（协议无关的参数校验） |

约束：

- 不得引入 Web / 数据库依赖。
- 新增错误码必须同时给出 HTTP 状态与可读消息。
- DTO 使用 `record`，字段只增不改名；改名属于破坏性变更。

## agentos-ontology-bridge

本体能力适配层：把上游的具体类型转换为 `spi` 契约。

| 类 | 职责 |
|---|---|
| `OntologyContextAdapter` | `ContextPipeline.build` → `BridgeContextResponse` |
| `OntologyMcpAdapter` | `McpServer.call` → `BridgeMcpResponse`，未知工具转 `UNKNOWN_MCP_TOOL` |
| `action.ActionValidationChain` | 授权 → 前置条件 → 幂等占用，短路式 |
| `action.OntologyActionAdapter` | 执行 Action 并映射状态 |
| `action.IdempotencyStore` | 幂等存储端口（由 `app` 提供数据库实现） |

约束：

- 上游类型**不得**越过本层泄漏到 `app` 或控制台。
- 上游枚举必须显式映射，不得透传。
- 事务参与者（Try/Confirm/Cancel、正向/补偿）逻辑与本层主流程分离。

## agentos-release-center

制品发布中心：版本登记、环境发布、灰度比例与回滚。修复评估报告中「唯一完全缺失的核心工作区」。

| 类 | 职责 |
|---|---|
| `ReleaseService` | 发布规则：版本不可覆盖、发布前校验版本存在、回滚到上一生效版本 |
| `ReleaseRepository` | 存储端口：版本增查、`withEnvironmentLock`（加锁读历史 + 回调内写入） |

约束：

- 并发正确性交给数据库：`withEnvironmentLock` 在同一事务内持锁、读历史、写记录，不在应用层先查后写。
- 回滚也记成一条发布记录（`rollback = true`），只有同一张表才能回答「某环境某时刻的生效版本」。
- 发布与回滚必须写审计，且操作者来自服务端会话，不采信请求体。

## agentos-agent-bridge

智能体能力适配层：把 agent-platform 的能力（会话、工具、编排）转换为 `spi` 契约。

当前包含 `OntologySemanticCapability`：以 `AgentCapability` 的形式把本体语义子图注入装配流程。

| 类 | 职责 |
|---|---|
| `OntologySemanticCapability` | `validate` 阶段构建语义子图并在失败时中断；`apply` 注入 `RAG` 优先级提示、注册动作工具、装配子智能体 |
| `OntologySemanticOptions` | 工作空间、模型版本、子智能体名称、提示容量上限 |
| `OntologyActionCatalog` | 可执行动作的目录端口（由本体服务提供实现） |

设计要点：

- 能力标识必须是上游契约值 `rag.ontology`（`CapabilityConfigSchema.CAPABILITY_IDS`），自造标识会被注册表拒绝。
- **失败放在 `validate`**：`apply` 时智能体已部分构建，失败会留下半成品。
- **空子图不注入片段**：空片段只占 token，且让「有语义」与「无语义」无法区分。
- **不自建记忆存储**：复用上游 `ShortTermMemoryPort` / `WorkingMemoryPort` 等端口。

## A2A 发现

| 类 | 职责 |
|---|---|
| `AgentCard` / `AgentSkill` / `AgentCapabilityDescriptor`（`agentos-spi`） | 智能体自描述契约 |
| `AgentCardFactory` | 由真实能力与动作目录生成卡片，避免手写漂移 |
| `AgentCardRegistry` | 注册与按名称发现（不存在返回空） |
| `A2aController` | `GET /api/agentos/a2a/agents[/{name}]`，需会话认证 |

上游 `agent-platform` 提供子智能体执行端口与多智能体能力，但没有 Agent Card 或发现协议，因此这一层由 AgentOS 定义。

## A2UI 界面描述

| 类 | 职责 |
|---|---|
| `UiSurface` / `UiComponent` / `UiComponentType`（`agentos-spi`） | 受限组件描述契约 |
| `UiSurfaceValidator` | 空表面、重复标识、脚本内容、事件处理器属性 |
| `UiSurfaceRenderer` | 按类型分派为纯文本视图 |
| `UiSurfaceController` | `POST /api/agentos/ui/surfaces/validate`，需会话认证 |
| `SurfaceRenderer`（前端） | 按类型白名单渲染，文本一律作为文本节点 |

设计要点：

- **类型是枚举白名单**：智能体输出不可信，未知类型一律拒绝，不做「尽力渲染」。
- **非法表面返回 200 + `valid=false`**：这是校验结果而非请求错误，调用方需要逐条原因。
- **绝不用 `dangerouslySetInnerHTML`**：后端校验 + 前端文本节点，双重防护。

上游 `agent-platform` 无任何 A2UI 契约（已核对全部 jar）。

## 记忆作用域

| 类 | 职责 |
|---|---|
| `TenantScopeResolver`（`agentos-agent-bridge`） | 实现上游 `ScopeResolver`，租户来自 `TenantContext` |
| `MemoryCapabilityConfiguration` | 条件化装配四类记忆能力与解析器 |

设计要点：

- **不自建记忆抽象**：上游已有四类能力、pgvector/mem0 存储与巩固调度，重造会分裂记忆语义。
- **唯一真正缺口是 `ScopeResolver`**：上游只定义接口，因为它不知道宿主如何确定「当前是谁」。
- **无租户上下文时失败**，不退化到默认租户——退化会把多个租户的记忆静默混在一起。
- **默认关闭**（`agentos.memory.enabled`）：记忆持久化用户内容，默认开启等于默认收集。
- **条件化 Bean 而非「存在但不用」**：存在的 Bean 会被其他组件误注入。

## 技能策展

| 类 | 职责 |
|---|---|
| `ContentRequiredSkillRepository` | 装饰器：过滤无内容的技能 |
| `SkillCapabilityConfiguration` | 注册 JDBC 仓库（读 `agentos.agent_skill`）、扫描器注册表与 `SkillCapability` |
| `V3__skill.sql` | `agentos.agent_skill`（含 `tenant_id`） |

设计要点：

- **复用上游**：仓库适配器、扫描器、策展服务与用量追踪均已由 `agent-platform` 提供。
- **必须自定义查询**：上游 `DEFAULT_QUERY` 读 `agent_skill`，在 AgentOS 中该表不存在，沿用会得到「表不存在」而非「技能为空」。
- **空内容过滤放在宿主侧**：上游 JDBC 仓库会返回空内容行；空技能只占预算无信息。
- **安全扫描默认开启，晋升默认需审批**：技能内容直接进入模型上下文，是不可信输入。
- **查询失败抛异常而非返回空列表**：否则「配置错了」会表现为「没有技能」。

## 审计轨迹

| 类 | 职责 |
|---|---|
| `V4__audit.sql` | `agentos.audit_event`，启用并 FORCE 行级安全 |
| `JdbcAuditEventStore` | 实现上游 `AuditEventStore`：只追加、按租户作用域读写 |
| `AuditDetailRedactor` | 写入前遮蔽敏感键的值 |
| `AuditController` | `GET /api/agentos/audit/events`，需会话认证 |

设计要点：

- **只追加**：数据库只授予 `SELECT/INSERT`，不提供更新或删除端点——可修改的审计记录不可信。
- **写入时脱敏**：明文一旦落盘，备份与导出都是泄漏面。
- **不用 `RedactionPolicy.forText`**：它为日志设计，会截断并附加摘要，审计详情必须无损；只复用其敏感键判定与掩码常量。
- **无租户上下文返回空**：「没有上下文」不等于「可以看所有租户」。
- **必须显式事务**：`set_config(..., true)` 只在当前事务有效，需 `setAutoCommit(false)`（与 `JdbcIdempotencyStore` 一致）。

## agentos-app

装配与协议入口。

| 类 | 职责 |
|---|---|
| `AgentOsApplication` | 启动类 |
| `web.BridgeController` | 三个桥接端点，只做委托 |
| `web.HealthController` | 健康探针 |
| `web.GlobalExceptionHandler` | 错误码 → HTTP 状态的**唯一**映射处 |
| `config.BridgeConfiguration` | 生产装配（含数据库幂等实现） |
| `config.WebCorsConfiguration` | 显式允许来源的跨域配置 |
| `persistence.JdbcIdempotencyStore` | 基于唯一约束的幂等存储 |

约束：

- 控制器不得直接注入 Repository。
- 不得在控制器内做业务分支。
- Entity / 上游类型不得直接作为响应体。

## agentos-studio-web

控制台（React + Vite + Ant Design + TypeScript）。

| 目录 | 内容 |
|---|---|
| `api/` | 类型定义与 HTTP 客户端、错误码本地化 |
| `components/` | `ObjectTable`、`EvidenceList`、`ErrorAlert` |
| `pages/` | `ContextPage`、`McpPage`、`ActionPage` |
| `test/` | 测试环境初始化 |

约束：

- 失败状态**不得**渲染成功标记。
- 错误必须同时展示「码」与「人话」。
- 组件测试必须覆盖 happy path 与至少一条失败路径。

## agentos-e2e

前后端联调（Playwright）。

- 由 `webServer` 负责拉起后端与控制台，避免只跑了一半。
- 断言页面真实显示了后端返回的内容，而不仅是「没报错」。
- 使用系统 Chrome（`channel: 'chrome'`），避免重复下载浏览器。
