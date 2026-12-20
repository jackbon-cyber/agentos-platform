# Design · A2A Agent Card

## 上下文

上游 `agent-platform` 有子智能体执行端口与多智能体能力，但没有「智能体对外自描述」的契约。Agent Card 是 A2A 协作的发现入口，属于 AgentOS 该定义的部分。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 契约位置 | `agentos-spi` / `agentos-agent-bridge` | `agentos-spi` | DTO 是跨模块契约，前端与桥接层都要用 | 放在桥接层会让前端依赖实现模块 |
| 不可变性 | 可变列表 / 不可变副本 | 不可变副本 | 卡片是跨线程共享的元数据，可变会导致难以复现的串数据 | 可变列表在并发下会出现「查到一半变了」 |
| 发现语义 | 不存在抛异常 / 返回空 | 返回空 | 查找是常规路径，不存在是正常结果 | 抛异常会迫使每个调用方写 try-catch |
| 同名重复注册 | 拒绝 / 覆盖 | 覆盖 | 部署时同名卡片来自同一来源，覆盖符合「最新声明为准」 | 拒绝会让重启注册失败 |
| 端点认证 | 公开 / 需会话 | 需会话 | 卡片暴露能力清单，属于内部信息 | 公开会泄漏智能体拓扑 |
| 是否引入上游类型 | 是 / 否 | 否 | SPI 模块不依赖 agent-platform，保持可独立发布 | 依赖上游会让契约随上游版本漂移 |

## 结构

```
agentos-spi
  a2a/AgentCard            // name, description, version, capabilities, skills
  a2a/AgentSkill           // id, description, inputSchema
  a2a/AgentCapabilityDescriptor  // id, description

agentos-agent-bridge
  a2a/AgentCardFactory     // 由配置生成卡片
  a2a/AgentCardRegistry    // 注册与发现

agentos-app
  web/A2aController        // GET /api/agentos/a2a/agents[/{name}]
```

## 风险

| 风险 | 处置 |
|---|---|
| 卡片与真实能力不一致（声明了不存在的技能） | 工厂只从已注册的能力与动作目录生成，不手写 |
| 端点泄漏内部拓扑 | 要求会话认证；测试覆盖未认证返回 401 |
| 后续接真实 A2A 传输时契约不够 | 保留 `version` 与能力描述符，扩展时不必改字段语义 |

## 验收

- 卡片与技能校验覆盖全部失败路径。
- 发现接口：已注册可查、未注册 404、未认证 401。
- 全量测试通过。
