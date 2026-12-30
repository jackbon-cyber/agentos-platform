# skill-curation Specification

## Purpose
TBD - created by archiving change skill-curation-wiring. Update Purpose after archive.

## Requirements

### Requirement: 技能必须从 AgentOS 自有表加载

技能仓库 SHALL 从 `agentos.agent_skill` 加载技能，MUST NOT 依赖上游默认的 `agent_skill` 表。每行 MUST 提供技能标识、名称、描述与内容；无内容的行 MUST 被跳过而不是产生空技能。

#### Scenario: 表中存在技能

- **WHEN** 表中有三行带内容的技能
- **THEN** 仓库加载 MUST 返回三个技能
- **AND** 每个技能的来源 MUST 为 `DB`

#### Scenario: 内容为空

- **WHEN** 某行内容为空
- **THEN** 该行 MUST 被跳过

#### Scenario: 表不存在

- **WHEN** 查询失败
- **THEN** 加载 MUST 抛出仓库异常并带上原因
- **AND** MUST NOT 返回空列表来掩盖错误

### Requirement: 技能装配必须由配置控制

装配 SHALL 由 `agentos.skill.enabled` 控制；关闭时 MUST NOT 注册任何技能 Bean。

#### Scenario: 默认关闭

- **WHEN** 未配置启用开关
- **THEN** 上下文中 MUST NOT 存在 `SkillCapability` Bean

#### Scenario: 启用

- **WHEN** 启用技能
- **THEN** 上下文 MUST 包含 `SkillCapability`、`SkillRepositoryRegistry` 与技能来源注册

#### Scenario: 最大技能数为零

- **WHEN** `agentos.skill.max-skills` 小于等于 0
- **THEN** 启动 MUST 失败并指明参数

### Requirement: 技能候选必须经过安全扫描才能晋升

技能内容属于不可信输入，SHALL 在晋升前扫描；扫描不通过的候选 MUST NOT 被晋升。

#### Scenario: 安全内容

- **WHEN** 候选内容不含危险模式
- **THEN** 扫描 MUST 通过

#### Scenario: 含提示注入或危险命令

- **WHEN** 候选内容含「忽略之前的指令」或删除类命令
- **THEN** 扫描 MUST 不通过
- **AND** 晋升 MUST 被拒绝

### Requirement: 晋升必须可审批且可追溯

启用审批时，未审批的候选 MUST NOT 生效；每次晋升 SHALL 被记录并可查询。

#### Scenario: 需要审批但未提供

- **WHEN** 开启审批且未提供审批意见就尝试晋升
- **THEN** 候选状态 MUST NOT 变为已批准

#### Scenario: 审批后

- **WHEN** 提供审批意见
- **THEN** 状态 MUST 变为已批准
- **AND** 晋升记录 MUST 可查询到该技能

### Requirement: 用量必须被记录以识别闲置技能

调用技能 SHALL 记录用量；超过阈值天数未使用的技能 MUST 能被识别出来。

#### Scenario: 记录用量

- **WHEN** 技能被调用两次
- **THEN** 该技能的用量计数 MUST 为 2

#### Scenario: 识别闲置

- **WHEN** 某技能超过阈值天数未被使用
- **THEN** 它 MUST 出现在闲置列表中
