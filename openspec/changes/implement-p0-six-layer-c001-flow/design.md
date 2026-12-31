# Design: P0 Six-Layer C001 End-to-End Flow

## Context

Stage 0 confirmed reusable stock: `RawSourceIngestionService` + HMAC wiki endpoints, the seven-element ontology engine + `ActionEngine`, `OntologyActionAdapter` + `ActionPostconditionGuard`, `ExecutionUnit` checkpoints/resume, and `AppendOnlyAuditStore`. P0 adds only the missing connectors, domain pack, content, and orchestration while keeping all existing contracts byte-compatible.

## Decision Table (ADR-0008 guardrails)

| Decision point | Options | Selected | Reason | Rejected alternatives |
|---|---|---|---|---|
| Layer 1 placement | wiki-service additive module / new knowledge service | `wiki-service` `/api/markdown-first/**` | Reuses `RawSourceIngestionService` and HMAC security; no new deployment unit | New service adds auth surface and violates A1 reuse |
| Frontmatter parser | Minimal Java parser / new YAML dependency | Minimal deterministic parser | Zero new dependencies; offline Maven works; schema is fixed and small | SnakeYAML adds transitive risk to existing IT |
| Customer ontology isolation | Extend `order-exception` / independent `customer-vip` directory | Independent `customer-vip` directory + `ontology.active-domain` | Default `order-exception` stays intact, so `RealOntologyBranchLineNumberTest` and IT remain green | Extending default domain breaks baseline tests |
| Composition root | `agentos-platform` / new orchestrator repo | `agentos-platform` `agentos-app` | Already deploys bridges, audit, release-center, and frontend | New repo has no entry, violates Stage 0 decision |
| Wiki linkage | Replace wiki HMAC with OIDC / dual-track | Retain HMAC, sign outbound calls with shared secret | `HarnessPhase3ProductionPathIT` depends on HMAC; ADR-0008 dual-track | In-place auth replacement breaks existing IT |
| CRM sync | Real external connector / deterministic stub | Stub recorded in `business_state` + audit | P0 verifies readback deterministically without external dependency | Real CRM not available in CI |

## Architecture

```text
DigitalEmployeeRuntime (agentos-app)
  ├─ agentos-wiki-bridge → wiki-service /api/markdown-first/** (HMAC)
  ├─ OntologyMcpAdapter  → ontology-platform /api/mcp/call (signed token)
  └─ ActionPostconditionGuard → JdbcBusinessStateReader(agentos.business_state)
```

Nine steps for C001: read knowledge → link knowledge → query Customer C001 → plan → permission/approval gate → `ChangeLevel` action → CRM sync stub → readback verification → feedback/audit archive.

## Four Branches

1. **Insufficient**: eligibility function fails → no action executed; task archived as `REJECTED_INSUFFICIENT`.
2. **Approval required**: high-value upgrade → approval gate blocks until approved; task `WAITING_APPROVAL`, then resumes.
3. **Interrupted/resume**: checkpoint saved at step 5; runtime resumes from persisted state with idempotency key; action executes once.
4. **Verification failed**: postcondition readback mismatch → compensation action recorded, task `VERIFICATION_FAILED`.

## Compatibility and Isolation

- No existing REST path, HMAC token format, `undo_log`/schema table, or ontology default domain is modified.
- New DB writes use additive tables only (`agentos.digital_employee_task`); no migration alters existing tables.
- `multi-agent-platform` 35 uncommitted GraphHarness files and other repos' worktrees are untouched.
