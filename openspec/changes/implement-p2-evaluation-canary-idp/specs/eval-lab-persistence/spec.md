# Spec: EvalLab Persistence

## ADDED Requirements
### Requirement: Durable Eval Runs
Eval runs SHALL be stored through the `EvalRunStore` port; the JDBC implementation SHALL persist runs tenant-isolated (RLS) so records survive restart.

#### Scenario: Run survives via store
- **WHEN** a run completes and is read back through the same store
- **THEN** the returned record equals the completed record, including per-sample results

#### Scenario: Cross-tenant invisible
- **WHEN** another tenant lists or gets a run
- **THEN** it is absent / `RESOURCE_NOT_FOUND`, never leaked

### Requirement: Honest Storage Mode
The run record's `storageMode` SHALL name the configured store (`jdbc` or `in-memory`), never a hard-coded promise.

#### Scenario: JDBC wiring reports jdbc
- **WHEN** the service is wired with the JDBC store
- **THEN** new run records carry `storageMode=jdbc`
