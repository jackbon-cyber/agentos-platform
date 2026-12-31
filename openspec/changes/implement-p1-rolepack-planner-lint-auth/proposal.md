# Proposal: P1 Role Pack, Semantic Planner, Wiki Lint, Unified Auth

## Why
Stage 1 (P0) made C001 nine steps run with a hard-coded step-4 plan, no knowledge quality gate, no reusable digital-employee role definition, and auth split across OIDC (user), HMAC (service-to-service) and action-level `AuthorizationChecker` with no single decision point. P1 adds those four capabilities additively without changing any Stage-1 contract.

## What Changes
- **Wiki Lint (wiki-service)**: strategy-based lint rules over parsed Markdown-first documents (broken links, orphan documents, duplicate ids, missing topics, empty body), exposed at `POST /api/markdown-first/lint`; bridged via `WikiBridgeClient.lintDocuments`.
- **Semantic Planner (agentos-platform)**: `SemanticPlanner` implementing the existing agent-platform `Planner` port; deterministic keyword-to-step mapping for recognised goals, template fallback otherwise. `DigitalEmployeeRuntime` step 4 now comes from the planner instead of a hard-coded list.
- **Digital-employee role pack (agentos-platform)**: `DigitalEmployeeRolePack` (responsibilities, knowledge topics, skills, tools, permissions, workflow, autonomy L1/L2/L3, five lists — 一岗五制 interpreted as 职责/知识/技能/权限/考核五清单, KPI targets) with an in-memory catalog and presets; `RolePackAuthorizationChecker` implements the existing `AuthorizationChecker` port.
- **Unified auth surface (agentos-platform)**: `UnifiedAuthService` composing `IdpAuthenticator` (OIDC/demo, fail-closed) + action `AuthorizationChecker`s + role-pack gate into one decision; service-HMAC remains the machine track (ADR-0008), user-OIDC the human track, unknown tracks fail closed.

## Capabilities
### New
- `wiki-lint`, `semantic-planner`, `digital-employee-role-pack`, `unified-auth-surface`
### Modified
- `digital-employee-runtime`: step-4 plan sourced from `Planner`; optional role-pack gate at step 5 (null pack = Stage-1 behaviour).

## Impact
Additive only. `/api/wiki/**` HMAC, `/api/markdown-first/**` existing endpoints, ontology default domain, and all Stage-1 tests unchanged. `WikiBridgeClient` gains a default method (binary/source compatible for existing implementers).
