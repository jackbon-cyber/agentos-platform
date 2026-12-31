# Proposal: P2 Evaluation Dashboard, EvalLab Persistence, Canary Promotion, IdP Convergence

## Why
Stage 2 added planner/role-pack/lint/auth. Remaining P2 gaps: EvalLab records live only in memory (`storageMode=in-memory`, lost on restart), there is no single evaluation view across eval runs + field telemetry + release state, canary percent can only be changed by a fresh manual release with no guarded promotion path, and IdP mode (demo vs OIDC) has no convergence status surface for operations.

## What Changes
- **EvalLab persistence (agentos-app)**: `EvalRunStore` port with `InMemoryEvalRunStore` (tests/local) and `JdbcEvalRunStore` (PostgreSQL + RLS, V8 migration `agentos.eval_run`). `EvalLabService` keeps its existing constructor/API; storageMode now reflects the actual store (`jdbc` in production wiring).
- **Unified evaluation dashboard (agentos-app + studio-web)**: `EvaluationDashboardService` aggregates this tenant's eval runs (totals/pass-rate), FDE telemetry (per-type counts) and current release/canary state into one read model; `GET /api/agentos/evaluation/dashboard`; EvaluationLab page shows the aggregate cards.
- **Canary promotion (agentos-release-center)**: `CanaryPromotionService.promote(...)` — guarded percent increase for the current version via the existing `ReleaseService.release` path (append-only history, audit unchanged); invalid targets fail with `INVALID_REQUEST`. Exposed as `POST /api/agentos/releases/promote`.
- **IdP convergence (agentos-app)**: `IdentityConvergenceService` reports IdP mode/enforcement/demo-account count and a `CONVERGED`/`DEMO_ONLY` verdict, `productionReady` only when credentials are enforced; `GET /api/agentos/identity/status`.
- **MAP GraphHarness decision**: ADR-0009 — multi-agent-platform uncommitted files are excluded from the composition scope; they stay untouched with explicit revisit criteria.

## Capabilities
### New
- `eval-lab-persistence`, `evaluation-dashboard`, `canary-promotion`, `idp-convergence`
### Modified
- `eval-lab`: storageMode source changes from hard-coded `in-memory` to the configured store mode (wire-compatible field).

## Impact
Additive only. Existing EvalLab/Release/FDE endpoints and contracts unchanged; old `EvalLabService` constructor preserved. No cross-repo changes (wiki-service/ontology-platform untouched this stage). Frontend change is additive display on EvaluationLab page.
