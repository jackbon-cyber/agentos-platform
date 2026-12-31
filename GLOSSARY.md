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
| 制品 | Artifact | 可发布的交付单元：本体模型、Agent 配置、Action 定义、Policy 等。 |
| 发布 | Release | 把某个制品的一个版本推到某个环境的受控动作，必须可回滚、可审计。 |
| 环境 | Environment | 发布目标（如 dev / staging / prod），同一环境同一制品同时只允许一个生效版本。 |
| 灰度发布 | Canary Release | 先向部分流量或部分租户生效，再全量的发布方式。 |
| 回滚 | Rollback | 把环境恢复到上一个已发布版本，本身也是一次受审计的操作。 |
| 制品版本 | Artifact Version | 制品的一次不可变快照，已发布版本不得就地修改。 |
| 后置校验 | Postcondition Verification | 执行后回查目标系统确认副作用真实存在，而不是只看 HTTP 200。 |
| 回查规则 | Presence Check | 注入给 `ResultVerifier` 的谓词，定义“怎样算业务上真的成功”。 |
| Markdown-first 知识底座 | Markdown-first Knowledge Base | 以版本化 Markdown 文件与 YAML frontmatter 为知识源，配合 `AGENTS.md`/`index.md` 导航，按任务按需加载上下文的知识工程底座。 |
| Frontmatter 元数据 | Frontmatter Metadata | Markdown 文件头部的 YAML 元数据块，承载页面类型、来源、版本、生效范围与权限标签，供摄入与校验器消费。 |
| 客户域本体包 | Customer Domain Ontology Pack | 独立于边检域的本体内容目录，定义 Customer/Order/Contract/Product 对象、VIP 规则 Function 与 ChangeLevel Action，由配置切换激活。 |
| 组合根 | Composition Root | 唯一对外暴露入口并负责装配各层桥接与运行期驱动的服务；本方案中为 `agentos-platform`。 |
| 数字员工岗位包 | Digital Employee Role Pack | 岗位化配置单元，聚合职责、知识、Skill、工具、权限、流程与 L1–L3 自主等级，按岗位复用同一六层底座。 |
| 自主等级 | Autonomy Level (L1–L3) | 数字员工在人工监督下可执行任务的授权梯度：L1 建议、L2 审批后执行、L3 在既定边界内自主执行并接受事后审计。 |
| OIDC | OpenID Connect | 基于 OAuth2 的身份协议；本项目校验签名的 id_token 并从 claims 取租户与角色。 |
| 声明 | Claim | id_token 中的身份信息键值对（如 `sub`、`tenant_id`、`roles`）。 |

## 命名约定

- 类名与方法名使用完整英文单词组合，禁止拼音。
- Boolean 字段不加 `is` 前缀：`deleted`、`enabled`、`paid`。
- 常量全大写下划线分隔。
- 错误码使用 `大写下划线` 并保持语义稳定（属于对外契约）。
