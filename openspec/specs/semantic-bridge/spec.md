# semantic-bridge Specification

## Purpose
TBD - created by archiving change ontology-agent-semantic-bridge. Update Purpose after archive.

## Requirements

### Requirement: 语义子图上下文构建

系统 SHALL 通过 `agentos-ontology-bridge` 把任务上下文请求转交给 ontology-platform 的 `ContextPipeline`，并返回可被智能体消费的语义子图。

返回结果 MUST 包含：对象子集、规则子集、证据链、已执行阶段列表。
返回结果 MUST NOT 包含未经 `ContextPermissionFilter` 过滤的对象。

#### Scenario: 正常构建上下文

- **WHEN** 调用方提交 `workspaceId=ws-a`、`task=查询高风险客户订单`、`tenantId=t-1`
- **THEN** 返回 `ContextPackage`，其中 `objects` 非空、`stages` 包含 `PERMISSION_FILTERING`、`evidence` 非空

#### Scenario: 任务描述为空

- **WHEN** 调用方提交 `task=""`
- **THEN** 返回 400，错误信息说明任务描述不能为空

#### Scenario: workspace 为空

- **WHEN** 调用方提交 `workspaceId=""`
- **THEN** 返回 400，不调用 `ContextPipeline`

### Requirement: 本体能力经 MCP 暴露

系统 SHALL 通过 `McpServer` 把本体能力暴露给智能体，工具集合 MUST 来自 `McpServer.STANDARD_TOOLS`，不得自建平行工具名。

#### Scenario: 调用已注册工具

- **WHEN** 调用方请求 `build_context` 工具并给出合法参数
- **THEN** 返回 `McpResult`，`success=true`，`data` 为该工具的返回内容

#### Scenario: 调用未注册工具

- **WHEN** 调用方请求 `unknown_tool`
- **THEN** 返回错误，错误信息包含未知工具名，且不执行任何业务逻辑

### Requirement: Action 执行前校验

系统 SHALL 在执行本体 Action 之前校验业务规则、权限、前置条件与幂等键，任一不满足 MUST 拒绝执行。

#### Scenario: 校验通过执行成功

- **WHEN** 调用方提交合法 `action_id`、唯一 `idempotency_key`、满足前置条件
- **THEN** 返回 `ActionOutcome`，包含 `action_id` 与执行结果

#### Scenario: 幂等键重复

- **WHEN** 调用方使用已使用过的 `idempotency_key` 再次提交
- **THEN** 返回冲突，且不重复执行副作用

#### Scenario: 前置条件不满足

- **WHEN** 前置条件校验返回 false
- **THEN** 返回 `PreconditionException` 对应的错误，不执行 Action

#### Scenario: 无权执行

- **WHEN** 当前主体没有该 Action 的授权
- **THEN** 返回授权错误，不执行 Action

### Requirement: 前端控制台可视化

系统 SHALL 提供 `agentos-studio-web`，用于展示语义子图、证据链与 Action 校验结果。

#### Scenario: 展示上下文结果

- **WHEN** 用户在控制台选择 workspace 并输入任务后提交
- **THEN** 页面展示对象列表、规则、证据链与阶段列表

#### Scenario: 展示 Action 校验失败

- **WHEN** 用户提交一个会被拒绝的 Action
- **THEN** 页面展示可定位的失败原因，且不显示「执行成功」
