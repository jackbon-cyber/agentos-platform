# Tasks: P0 Six-Layer C001 End-to-End Flow

## 1. Layer 1 — Markdown-first (`wiki-service`)
- [x] 1.1 Add `FrontmatterParser`, `MarkdownNavigationService`, `MarkdownFirstIngestionService`, `MarkdownFirstController` under `/api/markdown-first/**` (reuse `RawSourceIngestionService` + HMAC interceptor).
- [x] 1.2 Commit enterprise knowledge fixtures under `wiki-service/knowledge/` (VIP rules, tiers, benefits, approval policy, `AGENTS.md`, `index.md`).
- [x] 1.3 Unit + IT tests: frontmatter validation, navigation, topic-scoped context, idempotent ingestion, `/api/wiki/**` unchanged.

## 2. Layer 3 — Customer VIP Ontology (`ontology-platform`)
- [x] 2.1 Add `ontology/customer-vip/` pack: Customer/Order/Contract/Product objects, relations, VIP eligibility function, `ChangeLevel` action, roles.
- [x] 2.2 Add `ontology.active-domain` switch defaulting to `order-exception` and CRM stub connector with readable state.
- [x] 2.3 Unit tests: strict pack load, eligibility function, `ChangeLevel` execution and CRM readback, default domain unchanged.

## 3. Layers 5 & 6 — Composition Root (`agentos-platform`)
- [x] 3.1 Add `agentos-wiki-bridge` module and wire into `agentos-app`.
- [x] 3.2 Implement `DigitalEmployeeRuntime` + `agentos.digital_employee_task` additive table + config-driven postcondition rule for `ChangeLevel`.
- [x] 3.3 Unit tests for nine steps and all four C001 branches; verify readback and `NOT_CONFIGURED` behavior.

## 4. Deployment
- [x] 4.1 Add `wiki-service/Dockerfile`.
- [x] 4.2 Add `agentos-platform/deploy/docker-compose.yml`, `.env.example`, `release-manifest.yaml`.

## 5. Verification & Handoff
- [x] 5.1 Run full unit tests across `wiki-service`, `ontology-platform`, `agentos-platform` (backend + frontend).
- [x] 5.2 Run cross-repo C001 E2E verification (`verify-e2e.js` + runtime IT).
- [x] 5.3 Commit and push `feature/enterprise-ai-composition` across the three repos, write handoff, stop for confirmation.

