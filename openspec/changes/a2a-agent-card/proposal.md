# Proposal · A2A Agent Card

## What & Why

智能体之间协作时，调用方需要先知道「对方是谁、能做什么、怎么调用」。目前 AgentOS 没有任何描述智能体对外能力的元数据，只能靠调用方硬编码。

上游 `agent-platform` 提供了子智能体执行端口（`SubAgentExecutorPort`、`SubAgentExecutionRequest`）与多智能体能力（`MultiAgentCapability`），但**没有** Agent Card 或发现协议。因此这一层由 AgentOS 定义。

## Non-goals

- 不实现完整 A2A 传输协议（JSON-RPC over HTTP 的 push/pull、流式事件）。
- 不替换上游子智能体执行器。
- 不做跨组织的智能体市场或计费。
- 不做 A2UI（下一变更）。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-spi` | 新增 `AgentCard`、`AgentSkill`、`AgentCapabilityDescriptor` 契约 |
| `agentos-agent-bridge` | 新增 `AgentCardFactory`（从规范生成卡片）与 `AgentCardRegistry`（按名称发现） |
| `agentos-app` | 新增 `GET /api/agentos/a2a/agents`、`GET /api/agentos/a2a/agents/{name}` |
| 测试 | 契约校验、工厂、注册表、REST 端点 |

## 影响

- 向后兼容：全部为新增，不改既有接口。
- 调用方需配合：无。
