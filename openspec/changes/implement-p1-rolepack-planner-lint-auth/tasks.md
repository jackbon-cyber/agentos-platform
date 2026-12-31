# Tasks: P1 Role Pack, Semantic Planner, Wiki Lint, Unified Auth

## 1. Wiki Lint (wiki-service)
- [x] 1.1 `WikiLintRule` strategy + rules: broken link, orphan, duplicate id, missing topic, empty body; `WikiLintService` aggregator.
- [x] 1.2 `POST /api/markdown-first/lint` endpoint; `WikiBridgeClient.lintDocuments` (default method + HTTP impl).
- [x] 1.3 Tests: each rule happy+failure path, clean corpus passes.

## 2. Semantic Planner (agentos-platform)
- [x] 2.1 `SemanticPlanner implements Planner` (agent-platform port) with template fallback.
- [x] 2.2 Wire into `DigitalEmployeeRuntime` step 4 (old constructor preserved).
- [x] 2.3 Tests: C001 goal mapping, unknown goal fallback, runtime still passes 4 branches.

## 3. Role Pack (agentos-platform)
- [x] 3.1 `DigitalEmployeeRolePack`, `AutonomyLevel`, `KpiTarget`, `RolePackCatalog` + presets, `RolePackAuthorizationChecker`.
- [x] 3.2 Runtime step-5 gate honours pack (L1 always approval; action not in permissions = reject).
- [x] 3.3 Tests: pack validation, presets completeness (five lists + KPI non-empty), authZ allow/deny, L1 gate.

## 4. Unified Auth Surface (agentos-platform)
- [x] 4.1 `UnifiedAuthService` + `AuthTrack` (OIDC_USER / HMAC_SERVICE), fail-closed unknown track, production-mode requires enforcing IdP.
- [x] 4.2 Beans in `DigitalEmployeeP1Configuration`; endpoints for role-packs / plan / authz decision.
- [x] 4.3 Tests: OIDC identity + authorised action allowed; unknown action denied; demo-mode production denial.

## 5. Verification & Handoff
- [x] 5.1 Full tests: wiki-service, ontology-platform (unchanged), agentos-platform.
- [x] 5.2 Commit + push `feature/enterprise-ai-composition`, handoff doc, stop for confirmation.

