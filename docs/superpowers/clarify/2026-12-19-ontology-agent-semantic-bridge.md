# 阶段 0 · 需求澄清结论（01 grill）

- 日期：2026-12-19
- 变更：`ontology-agent-semantic-bridge`

## 1. 需求陈述

**给谁用**：已经部署了多个业务 Agent，但 Agent 无法真正理解企业业务语义的团队。

**为什么**：RAG 能找到知识，但不能让 Agent 理解「订单属于客户、合同关联订单、客户等级可变更」这类业务关系，也不能安全地执行业务动作。
现有 `ontology-platform` 已经提供业务语义层、Action 执行、上下文管道、多租户与审计；`agent-platform` 已经提供智能体运行时、Harness、Memory、Skill、MCP、Sandbox。
两者之间缺少一条通道，所以 Agent 仍然不懂业务。

**本变更要做的**：把 Ontology 的语义子图、Action 校验、MCP 能力接入到 Agent 运行时，并提供可视化控制台与企业级测试。

## 2. 目标与非目标

### 目标

- G1：Agent 的 Perception/Planning 能拿到「当前任务相关的本体子图」，而不是全量 schema。
- G2：本体能力通过 MCP 暴露给 Agent（对象查询、图遍历、规则评估、Action 执行）。
- G3：Action 执行前强制校验业务规则、权限、前置条件、幂等键。
- G4：前端控制台可查看语义子图、Action 校验结果、执行轨迹。
- G5：单元测试、后端端到端、前后端联调、自动化测试全部通过。

### 非目标

- N1：不做 A2UI 交互运行时。
- N2：不做 A2A / Agent Card。
- N3：不做 Reflection 闭环与 Skill Evolution。
- N4：不做 AI Infra（GPU/NPU、微调、推理服务）。
- N5：不修改上游平台的既有职责边界（只在其公开端口上扩展）。

### 反目标（明确避免）

- A1：不复制上游源码，避免双份维护。
- A2：不让 Agent 绕过 `BusinessService` 直接访问数据库。
- A3：不让语义子图泄漏无权对象（保持 `ContextPermissionFilter` 在打包前生效）。
- A4：不为「看起来完整」而写不改行为的空配置键或空实现。

## 3. Approaches 对比（已由用户选定）

| 方案 | 做法 | 取舍 | 结论 |
|---|---|---|---|
| A. 独立工程 + Maven 依赖（选定） | 新建 `agentos-platform`，`mvn install` 上游后按依赖引用 | 边界清晰、可独立发布；需维护版本矩阵 | ✅ 用户选定 |
| B. 源码模块聚合 | multi-module 直接包含两个平台源码目录 | 调试方便；构建耦合、边界模糊 | ✗ |
| C. Git submodule | 子模块引入上游仓库 | 源码可见；指针管理复杂、CI 易漂移 | ✗ |

| 方案 | 阶段 0 范围 | 结论 |
|---|---|---|
| A. 只做语义桥（选定） | 子图 + MCP + Action 校验 + 控制台 | ✅ 用户选定 |
| B. 语义桥 + Reflection | 价值更大，但范围膨胀、验收模糊 | ✗ |
| C. 语义桥 + A2UI 骨架 | 交互层是最大缺口，但运行时是全新设计 | ✗ |

## 4. 关键约束（既有系统的既成事实）

| 约束 | 事实 | 来源 |
|---|---|---|
| Java 版本 | 21（`maven.compiler.release=21`） | 两侧 `pom.xml` |
| 本体坐标 | `com.example.border:ontology-platform:0.1.0-SNAPSHOT` | `ontology-platform/pom.xml` |
| 智能体坐标 | `io.github.itaudio.agentplatform:agent-platform-parent:0.1.0-SNAPSHOT` | `agent-platform/pom.xml` |
| 上下文入口 | `ContextPipeline#build(ContextRequest) → ContextPackage` | `platform-context` |
| 权限过滤 | `ContextPermissionFilter` 在打包前生效 | `ContextPipeline` 第 44–48 行 |
| MCP 入口 | `McpServer#call(tool, arguments) → McpResult`，12 个标准工具 | `platform-agent` |
| 单一业务入口 | `BusinessService`（REST/MCP/SDK 共用） | `platform-agent` |
| 能力扩展点 | `AgentCapability` + `CapabilityContext#contributePrompt` | `agent-platform-spi` |
- 数据库 | PostgreSQL 16 + pgvector（Docker） | 两侧运行时 |
- 租户 | `TenantContext` / RLS | 两侧 |
- 前端 | React + Vite + Ant Design 5 | studio-web |

## 5. 验收入口（公开入口 + 输入 + 期望结果）

| 编号 | 公开入口 | 输入 | 期望结果 |
|---|---|---|---|
| AC1 | `POST /api/agentos/bridge/context` | `workspaceId`、`task`、`tenantId` | 返回语义子图 + 证据链 + 执行阶段列表；无权对象不出现 |
| AC2 | `POST /api/agentos/bridge/mcp` | MCP 工具名 + 参数 | 返回 `McpResult`；未知工具返回错误 |
| AC3 | `POST /api/agentos/bridge/action` | Action 请求（含幂等键） | 校验通过与失败两类结果；重复幂等键返回冲突 |
| AC4 | 前端 `/bridge` 页面 | 选择 workspace + 输入任务 | 展示子图、证据、Action 校验结果 |
| AC5 | `mvn verify` | — | 单元测试 + 后端 IT 全绿 |
| AC6 | `npm run test:e2e` | — | Playwright 联调全绿 |

## 6. 用户已批准的待澄清项

| 问题 | 选定 |
|---|---|
| 依赖方式 | Maven 安装到本地仓库后引用 |
| 首个变更范围 | 只做语义桥 |
| 数据库 | Docker PostgreSQL + pgvector |
| 前端 | 新建 `agentos-studio-web`（React + Vite + AntD） |
