# Tasks

- [x] 1.1 `RemoteApprovalWorkflow` 以远端账本为权威：缺单重建、pending 同步、fail-closed
- [x] 1.2 `OntologyActionAdapter` 新增 executeApproved / pendingApprovals / rejectApproval，PENDING 回 approval_id
- [x] 1.3 `ActionGovernanceController` 新增待审/批准并执行/拒绝端点，会话取租户与操作者
- [x] 1.4 `AgentOsErrorCode` 新增 APPROVAL_NOT_FOUND / APPROVAL_NOT_APPROVED
- [x] 1.5 测试：适配器、远程重建、治理端点 happy + failure
- [x] 1.6 三仓测试通过后归档
