# Proposal · 技能策展装配

## What & Why

上游 `agent-platform` 已提供完整的技能栈：`SkillRepository`（file/git/jdbc 三种适配器）、`SkillScanner`、`SkillRepositoryRegistry`、`SkillScannerRegistry`、`SkillCuratorService`（晋升与审批）、`SkillUsageTracker`（用量与闲置识别）以及 `SkillCapability`。

AgentOS 仓库里目前**没有任何技能装配**。缺的是宿主侧的决定：

1. 技能从哪里加载（AgentOS 使用 `agentos` schema，而上游 JDBC 适配器默认查询 `agent_skill` 表）。
2. 哪些 Bean 进入上下文，以及默认是否启用。
3. 技能内容属于不可信输入，必须先过安全扫描才能晋升。

## Non-goals

- 不重写技能仓库、扫描器或策展服务（上游已提供）。
- 不实现新的技能格式或解析器。
- 不做技能市场、跨组织分发或计费。
- 不自动晋升技能：晋升必须有审批路径。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-app` 迁移 | 新增 `agentos.agent_skill` 表（含租户列） |
| `agentos-app` 配置 | `SkillCapabilityConfiguration`：注册仓库、扫描器注册表、能力 |
| 配置项 | `agentos.skill.*`：启用开关、最大技能数、失败策略、需审批 |
| 测试 | 仓库加载、装配（启用/禁用）、扫描器拒绝不安全内容、审批路径 |

## 影响

- 向后兼容：全部为新增。
- 安全影响：技能内容会被注入模型上下文，因此**默认启用安全扫描**，且不安全的候选不会被晋升。
