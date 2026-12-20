# Proposal · 记忆作用域装配

## What & Why

上游 `agent-platform` 已经提供完整的记忆栈：短期、工作、情景、长期四类能力（`ShortTermMemoryCapability`、`WorkingMemoryCapability`、`EpisodicMemoryCapability`、`LongTermMemoryCapability`），以及 pgvector / mem0 存储适配器与巩固调度。

但记忆必须**按租户与所有者隔离**才有意义：`MemoryScope(tenantId, ownerKey)` 是上游定义的隔离单位，而解析它的 `ScopeResolver.currentScope()` 只是一个接口——**上游不提供实现**，因为它不知道宿主如何确定「当前是谁」。

AgentOS 恰好有这个信息：`TenantContext.requireCurrent()` 在请求进入时由 `TenantResolver` 从已认证会话填充。这一变更就是把两者接起来。

## Non-goals

- 不重写任何记忆能力或存储适配器（上游已提供）。
- 不新建一套记忆抽象或平行端口。
- 不改变租户解析规则（仍只来自服务端会话）。
- 不做跨租户的记忆迁移或共享。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-agent-bridge` | 新增 `TenantScopeResolver`，实现上游 `ScopeResolver` |
| `agentos-app` | 在能力装配中注册 `ScopeResolver` 与记忆能力 Bean |
| 配置 | `agentos.memory.*`：启用开关、topK、半衰期、最小权重 |
| 测试 | 作用域解析（有/无租户）、装配（启用/禁用）、租户隔离 |

## 影响

- 向后兼容：全部为新增；记忆能力默认按配置启用。
- 安全影响：**正面**。此前记忆若被启用，作用域无从确定；现在作用域强制来自服务端会话推导的租户。
