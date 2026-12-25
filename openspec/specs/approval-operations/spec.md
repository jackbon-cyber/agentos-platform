# approval-operations Specification

## Purpose

定义 AgentOS 侧审批操作的权威来源与 HTTP 入口：远端账本（data-agent）是审批结论的唯一权威，本地 tickets 仅为缓存，进程重启后必须可从远端重建；平台须提供待审查询、批准并执行、拒绝三个运维端点，且租户与审批人只能取自已认证会话。

## Requirements

### Requirement: 远程审批单必须可从远端账本重建

`RemoteApprovalWorkflow` SHALL 在本地 tickets 缺失时从远端账本同步重建审批单；`isApproved`、`approve`、`reject`、`pending` MUST 以远端记录状态为准。远端不可用时 MUST 抛错（fail-closed），不得返回已批准或空待审列表。

#### Scenario: 进程重启后已批准单可查

- **WHEN** 某审批单已在远端账本批准，`agentos-app` 进程重启、本地无此单
- **THEN** `isApproved(ticketId)` 返回 true，而不是抛「审批单不存在」

#### Scenario: 待审列表包含跨重启的待审单

- **WHEN** 远端账本存在 PENDING 记录且本地无对应 tickets
- **THEN** `pending()` 包含该单

### Requirement: 必须提供审批操作 HTTP 入口

平台 SHALL 提供待审列表、批准并执行、拒绝三个端点（`ActionGovernanceController`，基路径 `/api/agentos/action-governance`）。批准并执行 MUST 先同步远端批准结论，再经引擎执行并做后置校验；未批准不得执行。租户与审批人 MUST 取自已认证会话，不得采信请求体自报值。

#### Scenario: 批准后执行高风险动作

- **WHEN** 操作者调用批准并执行端点，审批单已在远端批准
- **THEN** 动作被执行，响应状态按引擎结果映射（EXECUTED / VERIFICATION_FAILED）

#### Scenario: 未批准拒绝执行

- **WHEN** 操作者调用批准并执行端点，但审批单尚未批准
- **THEN** 返回 409（`APPROVAL_NOT_APPROVED`），执行器不被调用

#### Scenario: 拒绝待审单不产生副作用

- **WHEN** 操作者以理由拒绝待审单
- **THEN** 远端账本拒绝理由落库，待审列表不再包含该单
