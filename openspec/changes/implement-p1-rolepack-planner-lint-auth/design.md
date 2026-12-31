# Design: P1 Role Pack / Planner / Lint / Unified Auth

## A1 Reuse search (already performed)
| Need | Existing abstraction found | Decision |
|---|---|---|
| Planning | `io.github.itaudio.agentplatform.spi.planning.Planner` + `TemplatePlanner`, reachable via `agentos-agent-bridge` | Implement `SemanticPlanner implements Planner`; fall back to `TemplatePlanner` |
| AuthN | `IdpAuthenticator` (OIDC + Demo), `ClaimMapper.MappedIdentity` | Compose, never bypass; failures throw (fail-closed) |
| Action authZ | `AuthorizationChecker` (ontology-bridge), no production impl | `RolePackAuthorizationChecker implements AuthorizationChecker` |
| Knowledge | `FrontmatterParser.ParsedDocument`, `MarkdownNavigationService`, `WikiBridgeClient` | Lint consumes `ParsedDocument`; bridge gains default `lintDocuments` |
| Runtime | `DigitalEmployeeRuntime` (7-arg ctor used by tests/config) | Keep old ctor delegating to new one (planner + optional pack) |

Searched `*Lint*`, `*Planner*` (only agent-platform TemplatePlanner), `*RolePack*`, `*UnifiedAuth*` in the three repos: no reusable Lint/RolePack/UnifiedAuth abstraction exists —新建 stated explicitly.

## Decision table
| Decision point | Options | Selected | Reason |
|---|---|---|---|
| Lint extensibility | if-chain in service / rule strategy list | `WikiLintRule` strategy + `List<WikiLintRule>` injection | A3: new rule = new class, no dispatcher edit |
| Planner semantics | LLM call / deterministic mapping | Deterministic keyword mapping + template fallback | Offline, reproducible, auditable; LLM planner can slot in later behind same port |
| 一岗五制 definition | Invented proper nouns / five lists | 职责清单、知识清单、技能清单、权限清单、考核清单(=KPI) | Matches ENTERPRISE_AI_COMPOSITION.md field list; documented assumption |
| Autonomy L1-L3 | Free string / enum | Enum `AutonomyLevel` L1 assisted (always approval), L2 semi (approval when eligibility says so), L3 autonomous (no approval unless pack forbids) | Runtime gate logic stays two booleans |
| Unified auth | Replace HMAC with OIDC / dual-track policy | Dual-track: OIDC for user surface, HMAC-signed service token for machine surface, unknown = deny | ADR-0008; `WikiProductionPathIT` depends on HMAC |

## Transaction notes (Seata AT)
No new global transaction. Planner and lint are read-only/compute; role-pack authZ is a pre-action gate inside the existing runtime entry point. Compensation unchanged (Stage-1 `VERIFICATION_FAILED` path). AT prerequisites unchanged: relational DBs with `undo_log`.
