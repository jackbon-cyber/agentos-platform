# Stage 2 Handoff — P1 Role Pack / Semantic Planner / Wiki Lint / Unified Auth (2026-12-31)

Branch: `feature/enterprise-ai-composition` (wiki-service + agentos-platform changed; ontology-platform unchanged in this stage).

## Delivered
- **Wiki Lint (wiki-service)**: `WikiLintRule` strategy + `WikiLintService` with 5 rules (BROKEN_LINK, DUPLICATE_ID, MISSING_TOPIC, EMPTY_BODY, ORPHAN_DOCUMENT); `POST /api/markdown-first/lint`. Bridge: `WikiBridgeClient.lintDocuments` default method (source-compatible) + `HttpWikiBridgeClient` HTTP impl.
- **Semantic Planner (agentos-platform)**: `SemanticPlanner implements Planner` (agent-platform SPI port, via agentos-app direct spi/core deps); VIP goals → checkApproval/ChangeLevel/crmSync/readback, unknown → TemplatePlanner fallback. `DigitalEmployeeRuntime` step 4 now sourced from Planner; trace adds `step4_plan_id`. Old 7-arg constructor preserved (delegates, no role pack = Stage-1 behaviour).
- **Role pack**: `DigitalEmployeeRolePack` (responsibilities/knowledge/skills/tools/permittedActions/workflowSteps, AutonomyLevel L1/L2/L3, KPI targets, 一岗五制 = five lists documented assumption), `RolePackCatalog` presets (customer-vip-operator L2, process-assistant L1), `RolePackAuthorizationChecker implements AuthorizationChecker`. Runtime step 5: pack permission deny → REJECTED_ROLE_PACK; L1 always approval, L2 follows eligibility, L3 never. Default pack wired in Spring config (L2 = Stage-1-equivalent).
- **Unified auth surface**: `UnifiedAuthService` — OIDC_USER track (IdpAuthenticator fail-closed + action checkers, production mode rejects demo IdP) and HMAC_SERVICE track (actor+action); unknown track → UNKNOWN_AUTH_TRACK deny.
- **Endpoints**: `DigitalEmployeeP1Controller` `/api/agentos/digital-employee/role-packs|plan|authz/decide|lint` (new paths only; `/c001` untouched).

## Verification
- wiki-service `mvn -o verify`: BUILD SUCCESS (incl. WikiProductionPathIT).
- agentos-platform `mvn -o test`: 170 tests, 0 failures (incl. DigitalEmployeeP1Test 6, runtime 4-branch tests still green).
- ontology-platform: unchanged this stage (no diff).
- OpenSpec `implement-p1-rolepack-planner-lint-auth` validated --strict; tasks checked.

## Change impact (A5)
- Backward compatible: old runtime constructor, `/api/wiki/**`, `/api/markdown-first/**` existing endpoints, `/c001` contract unchanged. WikiBridgeClient new method is default → existing impls compile unchanged.
- Callers: none must change. New behaviour only when digital-employee enabled (Spring default pack) or P1 beans used directly.
- Transaction: no new @GlobalTransactional; planner/lint read-only, authZ is pre-action gate. AT prerequisites unchanged.

## Known open items
- Frontend `agentos-studio-web` untouched this stage; vitest hang in this env remains pre-existing (Stage-1 handoff).
- RolePackCatalog is in-memory; JDBC persistence deferred.
- SemanticPlanner is deterministic keyword mapping; LLM planner can slot behind same Planner port later.

## Next stage gate
Stop for user confirmation before Stage 3 (P2: unified evaluation dashboard, EvalLab persistence, canary routing, unified IdP convergence, MAP GraphHarness decision, full verification).
