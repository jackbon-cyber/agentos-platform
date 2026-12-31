# Tasks: P2 Evaluation Dashboard, EvalLab Persistence, Canary Promotion, IdP Convergence

## 1. EvalLab persistence
- [x] 1.1 `EvalRunStore` port + `InMemoryEvalRunStore` + `JdbcEvalRunStore`; V8 migration (both copies).
- [x] 1.2 `EvalLabService` uses store (old constructor preserved); `FdeConfiguration` wires JDBC store.
- [x] 1.3 Tests: in-memory store round-trip + tenant isolation; JDBC store against PostgreSQL.

## 2. Evaluation dashboard
- [x] 2.1 `EvaluationDashboardService` aggregate (eval totals/pass-rate, telemetry counts, current release).
- [x] 2.2 `GET /api/agentos/evaluation/dashboard`; frontend cards on EvaluationLab page.
- [x] 2.3 Tests: aggregation happy path + empty-tenant path.

## 3. Canary promotion
- [x] 3.1 `CanaryPromotionService` in release-center + `POST /releases/promote`.
- [x] 3.2 Tests: monotonic promote works, non-increasing/too-large targets rejected, routing reflects new percent.

## 4. IdP convergence
- [x] 4.1 `IdentityConvergenceService` + `GET /api/agentos/identity/status` + `agentos.auth.production` property.
- [x] 4.2 Tests: demo IdP → DEMO_ONLY/not production-ready; enforcing IdP → CONVERGED.

## 5. MAP decision & verification
- [x] 5.1 ADR-0009 for MAP GraphHarness exclusion (files untouched).
- [x] 5.2 Full agentos-platform tests + openspec validate; commit/push, handoff, stop.

