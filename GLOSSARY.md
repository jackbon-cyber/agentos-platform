# 术语表

| 术语 | 英文 | 含义 |
|---|---|---|
| 本体 | Ontology | 业务领域的概念、属性与关系的显式模型。本项目中由 ontology-platform 提供。 |
| 语义子图 | Semantic Subgraph | 针对一个具体任务，从完整本体中裁剪出的相关对象、规则与关系子集。 |
| 上下文包 | Context Package | 语义子图加上证据链、阶段记录后的产物，是 Agent 决策的输入。 |
| 证据链 | Evidence Chain | 每个对象「为什么被包含」的来源与模型版本记录。 |
| 语义桥 | Semantic Bridge | AgentOS 中连接本体与智能体的适配层（`agentos-ontology-bridge`）。 |
| 工作空间 | Workspace | 本体模型的加载单位；不同工作空间可有不同模型版本。 |
| 租户 | Tenant | 数据隔离单位。所有业务表以 `tenant_id` 为隔离维度。 |
| 行级安全 | Row Level Security (RLS) | PostgreSQL 特性：按会话变量过滤行，即使应用层漏写条件也不会跨租户泄漏。 |
| 动作 | Action | 会改变业务状态的操作，区别于只读查询。 |
| 幂等键 | Idempotency Key | 标识「一笔业务」的唯一键。相同键的重复请求必须被拒绝或返回首次结果。 |
| 幂等 | Idempotency | 同一操作执行多次与执行一次的效果相同。 |
| 空回滚 | Empty Rollback | 补偿操作在正向操作从未执行时被调用，需要安全地什么都不做。 |
| 全局事务 | Global Transaction | 跨服务的事务，由 Seata 等协调者统一提交或回滚。 |
| AT / TCC / Saga / XA | — | Seata 的四种事务模式，按「通用 → 资金核心 → 长流程 → 强一致兜底」的优先级选择。 |
| 智能体 | Agent | 能感知上下文并调用工具完成任务的程序实体。 |
| Agent Card | Agent Card | 描述智能体能力的元数据，用于 A2A 互操作。 |
| A2A | Agent-to-Agent | 智能体之间的通信协议。 |
| A2UI | Agent-to-UI | 智能体驱动界面渲染的协议。 |
| MCP | Model Context Protocol | 模型调用外部工具的协议；本项目通过 `McpServer` 暴露本体工具。 |
| SPI | Service Provider Interface | 可被实现替换的契约层（`agentos-spi`）。 |
| 控制面 | Control Plane | 负责编排、策略与管理的部分，不直接承载业务数据。 |
| 推理面 / 数据面 | Data Plane | 实际处理请求与数据的部分。 |
| 规格驱动 | Spec-Driven | 先写规格（proposal / spec / design / tasks），再实现并验证的流程。 |
| OpenSpec | — | 本项目使用的规格管理工具与目录约定。 |

## 命名约定

- 类名与方法名使用完整英文单词组合，禁止拼音。
- Boolean 字段不加 `is` 前缀：`deleted`、`enabled`、`paid`。
- 常量全大写下划线分隔。
- 错误码使用 `大写下划线` 并保持语义稳定（属于对外契约）。
