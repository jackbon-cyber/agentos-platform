# Design · 智能体能力桥接

## 上下文

`agentos-agent-bridge` 为空模块。要做的是实现上游 `AgentCapability`：

```java
public interface AgentCapability {
  String id();
  default Set<String> requires() { ... }
  default Set<String> conflictsWith() { ... }
  default void onAssemblyStart() { ... }
  void validate(CapabilityContext context);
  void apply(CapabilityContext context, AgentBuilder builder);
}
```

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 语义入提示的优先级 | `RAG` / `CURRENT_TASK` / `BASE` | `RAG` | 语义知识属于检索知识，应位于基础指令之后、当前任务之前 | `CURRENT_TASK` 会与任务描述混淆；`BASE` 会让语义压过系统身份 |
| 失败时机 | `validate` / `apply` / 降级 | `validate` | 装配前失败不留半残智能体；降级会让智能体在缺少语义时静默运行 | `apply` 失败时已部分装配；降级掩盖配置错误 |
| 空子图处理 | 注入空片段 / 跳过 | 跳过 | 空片段只占 token，没有任何作用 | 注入空片段会污染提示并让测试无法区分「有语义」与「无语义」 |
| 工具注册 | 每个动作一次 / 去重 | 去重 | 重复工具会导致运行时不明确该调哪个 | 重复注册在上游是覆盖语义，依赖它等于依赖未声明的行为 |
| 记忆实现 | 自建 / 复用上游端口 | 复用端口 | 上游已有 `InMemoryTaskMemoryStore`、`FrameworkShortTermMemoryPort` 等 | 自建会出现第二份记忆口径 |
| 子智能体 | 自建声明 / `SubAgentDeclaration` | 上游记录 | 上游类型是装配契约的一部分 | 自建类型无法被上游装配器识别 |

## 结构

```
agentos-agent-bridge
  capability
    OntologySemanticCapability      // AgentCapability 实现，validate + apply
    OntologySemanticOptions         // 工作空间、模型版本、子智能体配置
  assembly
    OntologyAgentAssembly           // 组合：上下文 → 提示 + 工具 + 子智能体 + 记忆
```

## 依赖流

```
ContextPipeline (上游)  ──►  OntologyContextAdapter (ontology-bridge)
                                   │
                                   ▼
                         OntologySemanticCapability
                            │        │        │
                            ▼        ▼        ▼
                    contributePrompt  tool()  subagents()/memory ports
```

## 风险

| 风险 | 处置 |
|---|---|
| 上游 `CapabilityContext` 为接口，测试需实现替身 | 写一个最小测试替身，只实现被调用的方法 |
| `PlatformAgentBuilder` 只在特定实现上可用 | `apply` 检查 `instanceof PlatformAgentBuilder`，否则只做基础装配并在日志说明 |
| 语义子图过大导致提示膨胀 | 配置最大对象数与最大规则数，超出截断并在审计中记录 |

## 验收

- 装配后提示中包含 `RAG` 片段，且内容来自本体上下文。
- 动作被注册为工具，重复动作只注册一次。
- 上下文不可用时 `validate` 抛异常，`apply` 未被调用。
- 子智能体声明与记忆端口被正确传递。
- 全部测试通过，既有模块不受影响。
