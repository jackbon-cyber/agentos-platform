# a2a-agent-card Specification

## Purpose
定义 A2A 智能体卡片的自描述结构与校验规则：卡片必须声明名称、描述、版本、能力与技能列表，非法字段在构造时被拒绝，使调用方无需硬编码即可发现并校验 Agent 能力。

## Requirements

### Requirement: Agent Card 必须自描述且可校验

Agent Card SHALL 包含名称、描述、版本、能力列表与技能列表；构造时 MUST 校验必填字段，非法值 MUST 被拒绝并指明字段。

#### Scenario: 合法卡片

- **WHEN** 以非空名称、描述、版本构造卡片
- **THEN** 构造 MUST 成功
- **AND** 各字段 MUST 原样保留

#### Scenario: 名称为空

- **WHEN** 名称为空白
- **THEN** 构造 MUST 抛出 `IllegalArgumentException`
- **AND** 消息 MUST 包含 `name`

#### Scenario: 技能列表不可变

- **WHEN** 调用方试图修改传入的技能列表
- **THEN** 卡片的技能列表 MUST 不受影响

### Requirement: 技能必须声明标识与输入模式

每个技能 SHALL 声明唯一标识、描述与输入模式名称；同一卡片内技能标识 MUST 唯一。

#### Scenario: 重复技能标识

- **WHEN** 同一卡片包含两个相同标识的技能
- **THEN** 构造 MUST 失败并指明重复的标识

#### Scenario: 技能标识为空

- **WHEN** 技能标识为空白
- **THEN** 构造 MUST 失败

### Requirement: 必须支持按名称发现

注册表 SHALL 支持注册与按名称查找；未注册的名称 MUST 返回空而不是抛出异常。

#### Scenario: 查找已注册卡片

- **WHEN** 注册名为 `reviewer` 的卡片后按 `reviewer` 查找
- **THEN** MUST 返回该卡片

#### Scenario: 查找未注册卡片

- **WHEN** 按 `missing` 查找
- **THEN** MUST 返回空结果
- **AND** MUST NOT 抛出异常

#### Scenario: 重复注册同名卡片

- **WHEN** 以相同名称注册两次
- **THEN** 注册表 MUST 只保留一份
- **AND** 后注册的 MUST 覆盖先前的

### Requirement: 必须通过 REST 暴露发现接口

系统 SHALL 提供 `GET /api/agentos/a2a/agents` 与 `GET /api/agentos/a2a/agents/{name}`，并且 MUST 要求已认证会话。

#### Scenario: 列出卡片

- **WHEN** 已认证调用方请求列表
- **THEN** MUST 返回 200 与卡片数组

#### Scenario: 查询不存在的卡片

- **WHEN** 已认证调用方请求不存在的名称
- **THEN** MUST 返回 404

#### Scenario: 未认证

- **WHEN** 请求未携带会话
- **THEN** MUST 返回 401
