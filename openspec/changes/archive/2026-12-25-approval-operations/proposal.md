# Proposal

## Why

跨仓审批链已打通（ADR-006 / `RemoteApprovalWorkflow`），但：① `agentos-app` 没有任何审批操作 HTTP 入口，`approveAndExecute` 只能在单元测试中调用，运维无法在平台内批准/拒绝/执行待审高风险动作；② `RemoteApprovalWorkflow` 本地 tickets 为内存缓存，进程重启后 `isApproved` 因 `require(id)` 直接抛错，远端账本里已批准的记录查不到，`pending()` 也只统计本进程创建的单。

## What Changes

- `RemoteApprovalWorkflow` 以远端账本为权威：本地缺单时从 `GET /api/platform/approvals` 重建 tickets；`approve/reject/isApproved/pending` 均先同步远端状态，远端不可用仍 fail-closed。
- `OntologyActionAdapter` 新增 `executeApproved`（审批通过后执行 + 后置校验，复用既有响应构建）、待审列表与拒绝委托；`PENDING_APPROVAL` 响应新增 `approval_id` 字段。
- `ActionGovernanceController` 新增审批端点：待审列表、批准并执行、拒绝；租户取自会话、审批人取自会话操作者，不采信请求体。
- `AgentOsErrorCode` 新增 `APPROVAL_NOT_FOUND`(404)、`APPROVAL_NOT_APPROVED`(409)。

## Non-goals

- 不改 `ActionEngine` 核心状态机与校验链；不引入新的持久化存储（远端账本即权威）。
- 不做审批人 RBAC 细粒度策略（沿用会话操作者即审批人）。
