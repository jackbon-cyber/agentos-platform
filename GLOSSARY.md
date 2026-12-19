# AgentOS 术语表（GLOSSARY）

> 本文件只收录「本次新增或改义」的术语。跨角色叫法不一致的，以本表为准。

## 平台与工程

| 术语 | 定义 |
|---|---|
| AgentOS | 面向智能体的统一基础设施：运行时、能力接入、任务编排、上下文管理、记忆、安全控制与可观测。不是一个具体的 Agent 框架，而是「控制面 + 编排面」。 |
| agentos-platform | 承载 AgentOS 控制面与编排面的独立工程，通过 Maven 依赖引用 ontology-platform 与 agent-platform，不复制其源码。 |
| ontology-platform | 已有本体平台，提供业务语义模型（Object / Property / Link / Action / Event / Metric）、Action 执行、上下文管道、多租户与 RLS。 |
| agent-platform | 已有智能体底座，提供 17 层可插拔架构、模型网关、Harness 长程执行、Memory、Skill、MCP、Sandbox、Multi-Agent、权限与追踪。 |
| 上游平台（upstream） | 指 ontology-platform 与 agent-platform 两者。 |

## 语义桥

| 术语 | 定义 |
|---|---|
| Ontology Bridge | 把本体语义能力接入智能体运行时的适配层，位于 `agentos-ontology-bridge`。 |
| 语义子图（Semantic Subgraph） | 针对当前任务，从完整本体中裁剪出的相关对象类型、属性、关系与动作集合，用于注入模型上下文。 |
| 上下文包（Context Package） | ontology-platform `platform-context` 的产出：语义子图 + 证据 + 权限过滤后的结果，作为 Agent Perception/Planning 的输入。 |
| 业务语义层 | Ontology 提供的 Object / Property / Link / Action 抽象，使 Agent 不必直接面对数据库表结构。 |
| Action 前置校验 | 在执行本体 Action 之前，校验业务规则、权限、前置条件与幂等键。 |

## 测试与交付

| 术语 | 定义 |
|---|---|
| 单元测试门禁 | 新增公共类/方法必须同时覆盖 happy path 与至少一条失败路径。 |
| 后端端到端 | 真实 HTTP 入口 + 真实 PostgreSQL/pgvector 依赖，覆盖租户隔离、幂等、权限、异常路径。 |
| 前后端联调 | Playwright 驱动真实前端，断言后端接口返回与页面状态。 |
| 流程门禁 | spec-driven-flow-pro 的 verify-e2e 自检：artifact 齐全、validate 零错、tasks 全勾选。 |
| 双线审查 | 每个任务完成后的审查：规范合规（spec 线）+ 代码质量（质量线），无 Critical/Important 方可进入下一任务。 |

## 命名规范

| 规则 | 说明 |
|---|---|
| 包名 | `com.example.border.agentos.<module>` |
| 禁止 | 拼音命名、`is` 前缀 Boolean 字段、魔法值 |
| 日期格式 | `yyyy-MM-dd HH:mm:ss`（小写 `yyyy`） |
| 金额 | `BigDecimal`，禁止 `double` / `float` |
