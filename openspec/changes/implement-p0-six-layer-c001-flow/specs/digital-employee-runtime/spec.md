# Spec: Digital Employee Runtime

## ADDED Requirements

### Requirement: Nine-Step C001 Composition
`DigitalEmployeeRuntime` SHALL orchestrate knowledge load, knowledge linking, customer query, planning, permission/approval gate, `ChangeLevel` execution, CRM sync, readback verification, and feedback/audit archive.

#### Scenario: Eligible customer upgraded
- **WHEN** C001 meets VIP rules and no approval is required
- **THEN** all nine steps complete and the task is archived as `COMPLETED`

#### Scenario: Insufficient eligibility
- **WHEN** C001 fails VIP eligibility
- **THEN** no `ChangeLevel` action executes and the task is archived as `REJECTED_INSUFFICIENT`

### Requirement: Four-Branch Handling
The runtime SHALL support approval required, interruption/resume with idempotency, and verification failure with compensation.

#### Scenario: Approval required
- **WHEN** the customer requires manual approval
- **THEN** the task pauses at the approval gate and resumes after approval without duplicate execution

#### Scenario: Interrupted and resumed
- **WHEN** a task is interrupted after checkpoint and resumed with the same idempotency key
- **THEN** execution continues from checkpoint and the `ChangeLevel` action applies once

#### Scenario: Verification failed
- **WHEN** business state readback does not match the expected level
- **THEN** compensation is recorded and the task is archived as `VERIFICATION_FAILED`

### Requirement: Postcondition Readback
The runtime SHALL treat `NOT_CONFIGURED` as unverified and SHALL require a configured presence/expected-value rule plus real `business_state` readback before marking a task completed.

#### Scenario: Missing rule blocks completion
- **WHEN** no postcondition rule is configured for `ChangeLevel`
- **THEN** the task cannot be marked `COMPLETED`
