# Proposal · 智能体能力桥接

## What & Why

`agentos-agent-bridge` 目前只有 `pom.xml`，没有任何实现；而 `agentos-ontology-bridge` 已经能把本体的语义上下文与动作校验提供给调用方。缺的一环是：**智能体平台在装配一个智能体时，如何拿到本体的语义子图。**

上游 `agent-platform` 已经提供了完整的装配契约：

| 上游契约 | 作用 |
|---|---|
| `AgentCapability`（`id` / `validate` / `apply`） | 能力插件：装配时校验并施加影响 |
| `CapabilityContext`（`spec` / `tenantId` / `contributePrompt` / `child`） | 装配上下文 |
| `AgentBuilder` / `PlatformAgentBuilder`（`tool` / `mcpTools` / `subagents` / `shortTermMemory` / `workingMemory`） | 装配目标 |
| `CapabilityRegistry.assemble` | 装配入口 |
| `SubAgentDeclaration` / `ShortTermMemoryPort` / `WorkingMemoryPort` | 子智能体与记忆 |

本次要做的就是实现一个 `AgentCapability`，把语义子图注入提示、把本体动作注册为工具、把子智能体与记忆接上，并失败在 `validate` 阶段。

## Non-goals

- 不重新实现上游的装配器、会话管理或记忆存储。
- 不改动 `agentos-ontology-bridge` 的既有适配器语义。
- 不做模型调用或提示词编排策略（上游 `ContextPipeline` 负责）。
- 不新增前端界面。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-agent-bridge` | 新增 `OntologySemanticCapability`（`AgentCapability` 实现） |
| `agentos-agent-bridge` | 新增装配门面与配置，串联上下文、工具、子智能体、记忆 |
| `agentos-agent-bridge` | 单元测试：正常装配、上下文不可用时 `validate` 失败 |

## 影响

- 向后兼容：`agentos-agent-bridge` 此前为空，无既有调用方。
- 调用方需配合：应用层需注册该能力（下一变更接入）。
- 与旧代码共存：不修改既有模块。
