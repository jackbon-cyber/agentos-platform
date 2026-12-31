# Stage 3 Handoff — P2 EvalLab Persistence / Evaluation Dashboard / Canary Promotion / IdP Convergence (2026-12-31)

Branch: `feature/enterprise-ai-composition` (agentos-platform only changed this stage; wiki-service / ontology-platform unchanged).

## Delivered
- **EvalLab persistence**: `EvalRunStore` port + `InMemoryEvalRunStore` (test/local) + `JdbcEvalRunStore` (PostgreSQL, RLS `agentos.eval_run`, results JSONB, tenant set via `app.tenant_id` transaction-local setting). `EvalLabService` uses the store; old single-arg constructor preserved (delegates to in-memory) for backward compatibility. `FdeConfiguration` wires JDBC by default (`agentos.evallab.store=jdbc`, `memory` only for tests). V8 migration added in both copies (`agentos-app/src/main/resources/db/migration/` and `deploy/k8s/base/migrations/`), registered in k8s kustomization/migrate-job. New table only; no existing schema modified (ADR-0008).
- **Unified evaluation dashboard**: `EvaluationDashboardService` aggregates eval run totals/pass-rate, FDE telemetry counts by type, and current release/canary percent in one backend read model; `GET /api/agentos/evaluation/dashboard` (session tenant only). Frontend: `getEvaluationDashboard` client + dashboard card on `EvaluationLabPage` (`agentos-studio-web`), `npm run build` green.
- **Canary promotion**: `CanaryPromotionService` (agentos-release-center) reuses `ReleaseService` (existence, env lock, append-only audit record); only monotonic percent increase to ≤100 allowed, otherwise `INVALID_REQUEST`; never-released → `RELEASE_VERSION_NOT_FOUND`. Exposed as `POST /api/agentos/releases/promote` with audit recorder via existing controller path.
- **IdP convergence**: `IdentityConvergenceService` reports `CONVERGED` vs `DEMO_ONLY` + `productionReady` (enforcing IdP && `agentos.auth.production`); `GET /api/agentos/identity/status`. Read-only status: demo mode remains a legitimate local choice, no auth behaviour changed.
- **MAP decision**: ADR-0009 — `multi-agent-platform` excluded from composition scope; its uncommitted/in-flight files untouched (verified: MAP on `main` @ `84444c6`, working tree dirty, not read/modified/committed by this stage).

## Verification
- agentos-platform `mvn test` (full reactor, after fixing one stale assertion): **BUILD SUCCESS** — agentos-spi 54, agentos-release-center 19 (incl. `CanaryPromotionServiceTest` 2), agentos-ontology-bridge 31, agentos-agent-bridge 35, agentos-wiki-bridge 2, agentos-app 176 (incl. `JdbcEvalRunStoreTest` 2 against real PostgreSQL `agentos-postgres:55432`, `EvaluationDashboardServiceTest` 2, `IdentityConvergenceServiceTest` 2). Total 317 tests, 0 failures.
- Note: first run exposed `relation "agentos.eval_run" does not exist` because local test DB had not applied V8; applied V8 to the local `agentos-postgres` container (table created), JDBC tests then pass. Production/K8s apply V8 via existing migrate job. One existing E2E assertion (`Phase4And5EndToEndTest`) updated from `storageMode=in-memory` to `jdbc` to reflect the new default — intentional behaviour change, recorded here.
- Frontend `agentos-studio-web`: `npm run build` (tsc + vite) SUCCESS. Vitest hang in this local env remains pre-existing (Stage-1/2 handoffs); not run/blocking.
- OpenSpec `implement-p2-evaluation-canary-idp` validated `--strict`; tasks.md all checked.

## Change impact (A5)
- Backward compatible: `EvalLabService` old constructor, all existing endpoints/fields unchanged; new endpoints are additive (`/evaluation/dashboard`, `/identity/status`, `/releases/promote`). Default eval storage changed in-memory → jdbc: callers must ensure V8 applied (migrate job) or set `agentos.evallab.store=memory` for local/test without DB.
- No new `@GlobalTransactional` in this stage; no Seata involvement. Canary promotion is append-only release records with existing env lock; rollback = explicit release/rollback path, not promote.
- Transaction/consistency: eval run writes are single-row appends inside one JDBC transaction with RLS tenant check; no cross-service transaction added.

## Known open items
- Local test DB requires V8 applied before `JdbcEvalRunStoreTest` (documented above); CI should run migrations before persistence tests.
- Frontend vitest/playwright not re-run in this env (pre-existing hang); build verified instead.
- MAP re-inclusion requires its owner to commit/push in-flight work first, then a new OpenSpec change (ADR-0009 conditions).

## Next gate
Stage 3 complete. Stop for user confirmation before any merge to `main` or further stage.
