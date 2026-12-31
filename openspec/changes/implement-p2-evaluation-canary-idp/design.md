# Design: P2 Evaluation / Canary / IdP

## A1 Reuse search (already performed)
| Need | Existing abstraction | Decision |
|---|---|---|
| EvalLab | `EvalLabService` + `EvalLabController`, in-memory `ConcurrentHashMap`, `STORAGE_MODE=in-memory` | Extract `EvalRunStore` port; JDBC impl mirrors `JdbcReleaseRepository`/`JdbcDigitalEmployeeTaskStore` (set_config tenant + RLS) |
| Field telemetry | `FdeService` (in-memory, tenant-isolated) | Dashboard reads it; persistence of telemetry is out of scope (documented) |
| Release/canary | `ReleaseService`, `CanaryRouter`, `JdbcReleaseRepository`, V5 | Promotion reuses `ReleaseService.release` (append-only + audit); no new release rules |
| IdP | `IdpAuthenticator`, `OidcProperties.validate()`, Stage-2 `UnifiedAuthService` | Convergence service only reports/composes; no auth behaviour change |
| Frontend | `EvaluationLabPage`, `api/client.ts` | Additive dashboard cards; failures degrade to hidden section |

Searched `*Eval*Store*`, `*Dashboard*`, `*Promotion*`, `*Convergence*` in agentos-platform: none exist —新建 stated explicitly.

## Decision table
| Decision point | Options | Selected | Reason |
|---|---|---|---|
| Eval persistence shape | JSON blob column / normalised run+result tables | Single `eval_run` table with `results_json` | Runs are immutable append-only records; blob keeps write atomic and read simple, matches audit-style tables |
| Store wiring | همیشه JDBC / config switch | `agentos.evalloab.store` switch: `jdbc` (default when DataSource present in prod config) / `memory` for tests via constructor | Tests stay offline; production bean uses JDBC |
| Promotion guard | Any percent / monotonic increase only | Target must be > current and ≤100 | Prevents accidental canary shrink disguised as promotion; shrink stays via explicit release/rollback |
| Dashboard aggregation | New query service / frontend join | Backend read model `EvaluationDashboardService` | One tenant-scoped contract; frontend stays dumb |

## Transaction notes (Seata AT)
No new global transaction. Eval run persistence is a single local transaction per run (service-local JDBC tx). Canary promotion reuses the existing release append path inside `ReleaseService` environment lock. AT prerequisites unchanged.
