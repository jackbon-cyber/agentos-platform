# 变更提案 · Ontology↔Agent 语义桥

## Why

企业已经有 `ontology-platform`（业务语义层：Object / Property / Link / Action / Event / Metric，含 Action 执行、上下文管道、多租户与审计）和 `agent-platform`（智能体底座：17 层可插拔架构、模型网关、Harness、Memory、Skill、MCP、Sandbox、Multi-Agent、权限与追踪）。

但两者之间没有通道：Agent 能检索知识（RAG），却不能理解业务语义（Ontology），也无法在执行业务动作前做统一的规则与权限校验。结果是 Agent 只能「回答问题」，不能「安全地办业务」。

## What Changes

- **新增** `agentos-platform` 独立工程，以 Maven 依赖引用两个上游平台，不复制源码。
- **新增** `agentos-ontology-bridge`：把 `ContextPipeline` 的语义子图转成 Agent 可消费的上下文，把本体能力经 `McpServer` 暴露给 Agent，并在 Action 执行前做规则/权限/前置条件/幂等校验。
- **新增** `agentos-app`：REST 入口，提供上下文构建、MCP 调用、Action 执行三个端点。
- **新增** `agentos-studio-web`：React + Vite + AntD 控制台，可视化语义子图、证据链、Action 校验结果。
- **新增** 测试基座：单元测试、后端端到端（真实 PostgreSQL + pgvector）、前后端联调（Playwright）。

## Non-goals

- 不做 A2UI 交互运行时、指令中心、事件中心。
- 不做 A2A / Agent Card 跨系统 Agent 互操作。
- 不做 Reflection 闭环与 Skill Evolution。
- 不做 AI Infra（GPU/NPU、微调、推理服务）。
- 不修改上游平台的既有职责边界。

## Impact

- 影响仓库：新增 `agentos-platform`；上游只读依赖，不改动。
- 向后兼容：不涉及上游 API 变更。
- 调用方：无既有调用方（新工程）。
- 前置条件：需先把 `ontology-platform` 与 `agent-platform` 安装到本地 Maven 仓库。

## Success Criteria

- 语义子图端点返回的上下文只包含当前租户/workspace 且经权限过滤的对象。
- MCP 端点能调用本体 12 个标准工具中的业务相关工具，未知工具返回明确错误。
- Action 端点在校验失败时给出可定位原因；重复幂等键返回冲突。
- 前端控制台可展示上述三类结果。
- `mvn verify`、后端 IT、`npm run test:e2e` 全部通过。
