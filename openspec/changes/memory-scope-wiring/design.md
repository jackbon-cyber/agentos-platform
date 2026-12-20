# Design · 记忆作用域装配

## 上下文

上游已提供四类记忆能力、pgvector/mem0 存储、巩固调度与 `ScopeResolver` 接口，但**不提供 `ScopeResolver` 实现**：它不知道宿主如何确定「当前是谁」。AgentOS 的 `TenantContext` 在请求进入时由 `TenantResolver` 从已认证会话填充，正是该接口需要的来源。

因此这里只做接线，不重造任何记忆抽象。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 是否自建记忆抽象 | 自建 / 复用上游 | 复用上游 | 上游已有四类能力与存储适配器，重造会产生两套语义 | 自建会让记忆在两个体系间分裂，且必须自行维护巩固与衰减 |
| 实现位置 | `agentos-spi` / `agentos-agent-bridge` | `agentos-agent-bridge` | 它依赖上游 `ScopeResolver`，而 SPI 不依赖 agent-platform | 放 SPI 会让 SPI 被迫依赖上游 |
| 租户来源 | 请求头 / 请求体 / TenantContext | `TenantContext` | 采信客户端自报租户等于放弃隔离 | 请求头租户可被任意伪造 |
| 无租户时行为 | 默认租户 / 空作用域 / 失败 | 失败 | 退化到默认租户会把多个租户的记忆混在一起，且静默 | 静默混合是最难排查的一类数据泄漏 |
| 所有者键 | 原样 / 归一化 | 去空白后归一化 | 会话来源的大小写与空白不稳定，会导致同一用户出现多个作用域 | 原样保存会让记忆「看起来丢了」 |
| 默认开关 | 开 / 关 | 关 | 记忆会持久化用户内容，默认开启等于默认收集 | 默认开启需要先有明确的存储与保留策略 |
| 装配方式 | 直接 new / 条件化 Bean | 条件化 Bean | 关闭时必须真的不存在 Bean，而不是存在但不用 | 「存在但不用」会被其他代码误注入 |

## 结构

```
agentos-agent-bridge
  memory/TenantScopeResolver implements ScopeResolver
      currentScope() -> new MemoryScope(
          tenantContext.requireCurrent().value(),
          normalize(ownerKey))

agentos-app
  config/MemoryCapabilityConfiguration
      @ConditionalOnProperty(agentos.memory.enabled)
      ScopeResolver, ShortTermMemoryCapability,
      WorkingMemoryCapability, EpisodicMemoryCapability,
      LongTermMemoryCapability
```

## 风险

| 风险 | 处置 |
|---|---|
| 后台线程（巩固调度）没有租户上下文 | 巩固任务按存储层作用域运行，不依赖请求上下文；解析器在无上下文时失败而非猜测 |
| 所有者键来源变更导致作用域漂移 | 归一化集中在一处，测试覆盖空白与大小写 |
| 默认关闭导致「以为已启用」 | 文档写明默认关闭；启用测试断言四类能力齐全 |
| 内存存储重启丢失 | 长期与情景存储使用上游 pgvector/mem0 适配器，内存实现仅用于测试 |

## 验收

- 有租户：作用域租户正确；请求头自报租户被忽略。
- 无租户：失败，不退化为默认租户。
- 所有者键归一化；空值失败；跨租户作用域不相等。
- 默认关闭时无 Bean；启用时四类能力与解析器齐全；非法参数启动失败。
