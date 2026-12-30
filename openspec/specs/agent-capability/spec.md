# agent-capability Specification

## Purpose
TBD - created by archiving change agent-capability-bridge. Update Purpose after archive.

## Requirements

### Requirement: 本体语义子图必须注入智能体提示

能力 SHALL 在装配时通过 `CapabilityContext.contributePrompt` 注入本体语义子图，使用 `RAG` 优先级，使语义知识位于当前任务之前、基础指令之后。

#### Scenario: 装配时注入语义片段

- **WHEN** 能力被施加到装配上下文
- **THEN** 上下文中 MUST 出现至少一个优先级为 `RAG` 的提示片段
- **AND** 片段内容 MUST 包含本体上下文中的对象类型或规则

#### Scenario: 空子图不注入空片段

- **WHEN** 本体上下文返回空对象与空规则
- **THEN** 能力 MUST NOT 注入内容为空的提示片段

### Requirement: 本体动作必须注册为可调用工具

能力 SHALL 为语义子图中的每个可执行动作注册工具，工具名由动作标识确定，重复注册时以同一名称覆盖而不产生重复项。

#### Scenario: 注册动作工具

- **WHEN** 子图包含动作 `ChangeLevel`
- **THEN** `AgentBuilder` MUST 收到名为 `ChangeLevel` 的工具注册

#### Scenario: 重复动作不重复注册

- **WHEN** 子图两次包含同一动作
- **THEN** 该工具 MUST 只注册一次

### Requirement: 上下文不可用时必须在 validate 阶段失败

能力 SHALL 在 `validate` 阶段校验本体上下文可用性；不可用时抛出异常并指明原因，MUST NOT 让装配继续产生半成品智能体。

#### Scenario: 上游上下文构建失败

- **WHEN** 本体上下文构建抛出异常
- **THEN** `validate` MUST 抛出异常
- **AND** `apply` MUST NOT 被调用

#### Scenario: 缺少工作空间参数

- **WHEN** 能力配置缺少工作空间标识
- **THEN** `validate` MUST 抛出异常，消息说明缺少的配置项

### Requirement: 能力的标识必须来自上游契约

能力 SHALL 使用上游 `CapabilityConfigSchema` 中的合法标识（`rag.ontology`），MUST NOT 自造标识。能力 SHALL NOT 声明并不存在的上游能力依赖。

#### Scenario: 标识可被注册表接受

- **WHEN** 能力被注册到 `DefaultCapabilityRegistry`
- **THEN** 注册 MUST 成功
- **AND** `CapabilityConfigSchema.isKnownCapability(id())` MUST 为真

#### Scenario: 不声明虚构依赖

- **WHEN** 读取能力的 `requires()`
- **THEN** 返回集合 MUST 只包含上游真实存在的标识（当前为空）

### Requirement: 能力必须被应用容器装配

应用 SHALL 在启动时注册该能力，使其可被装配流程取得。

#### Scenario: 容器中存在能力 Bean

- **WHEN** 应用上下文启动
- **THEN** 必须能按 `AgentCapability` 类型取得该能力
- **AND** 其标识 MUST 为 `rag.ontology`

### Requirement: 能力依赖与冲突必须显式声明

能力 SHALL 通过 `requires()` 与 `conflictsWith()` 声明装配约束，装配器 MUST 在施加前据其校验。

#### Scenario: 依赖缺失

- **WHEN** 装配时缺少能力声明的前置依赖
- **THEN** 装配 MUST 失败并指明缺失的能力

### Requirement: 子智能体与记忆必须来自上游端口

能力 SHALL 通过 `PlatformAgentBuilder` 装配子智能体声明与记忆端口，MUST NOT 自建记忆存储实现。

#### Scenario: 装配子智能体声明

- **WHEN** 能力配置声明了子智能体
- **THEN** `PlatformAgentBuilder.subagents` MUST 收到对应声明
- **AND** 每个声明 MUST 有非空名称与描述

#### Scenario: 绑定短期记忆端口

- **WHEN** 装配上下文提供短期记忆端口
- **THEN** 能力 MUST 将其绑定到 `PlatformAgentBuilder.shortTermMemory`
