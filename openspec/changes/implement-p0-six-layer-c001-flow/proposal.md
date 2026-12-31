# Proposal: Implement P0 Six-Layer C001 End-to-End Flow

## Why

Stage 0 calibrated the six-layer composition baseline and established `feature/enterprise-ai-composition`, but the C001 VIP-upgrade flow still has no knowledge content, customer domain ontology, composition runtime, or full-stack deployment. P0 must make the nine-step C001 chain verifiable end to end across `wiki-service`, `ontology-platform`, and `agentos-platform` without breaking any existing contracts or concurrent worktrees.

## What Changes

- **Layer 1 (Markdown-first, `wiki-service`)**: additive `/api/markdown-first/**` module that parses YAML frontmatter, validates required metadata, builds `AGENTS.md`/`index.md` navigation, loads context on demand, and ingests Markdown documents into the existing `RawSourceIngestionService` (preserving `/api/wiki/**` HMAC contracts verbatim).
- **Layer 1 content fixtures**: enterprise knowledge Git documents for VIP rules, customer tiers, benefits, and approval policy under `wiki-service/knowledge/`.
- **Layer 3 (Customer VIP domain, `ontology-platform`)**: independent ontology pack under `platform-app/src/main/resources/ontology/customer-vip/` with Customer, Order, Contract, Product objects, VIP eligibility function, `ChangeLevel` action, CRM stub connector, and `ontology.active-domain` switch whose default remains `order-exception`.
- **Layers 5 & 6 (Composition Root, `agentos-platform`)**: `agentos-wiki-bridge` module, `DigitalEmployeeRuntime` nine-step task orchestrator, C001 four-branch acceptance (insufficient, approval required, interruption/resume, verification failed), postcondition presence rules, and `business_state` readback feed.
- **Deployment**: full-stack `docker-compose.yml`, `.env.example`, `release-manifest.yaml`, and `wiki-service/Dockerfile`.

## Capabilities

### New Capabilities

- `markdown-first-ingestion`: frontmatter validation, navigation generation, on-demand context loading, and ingestion of Markdown knowledge into the wiki.
- `customer-vip-ontology`: customer VIP object model, eligibility computation, controlled `ChangeLevel` action, CRM synchronization stub, and domain switching.
- `digital-employee-runtime`: nine-step composition orchestration, four-branch C001 behavior, wiki bridge, and postcondition verification feed.
- `full-stack-composition-deployment`: single-stack compose, environment template, and cross-repo release manifest.

### Modified Capabilities

- `workbench`: no contract change; deployment documentation now describes the staged full-stack composition.

## Impact

- All changes are additive and gated behind new paths/configuration; default runtime behavior of `/api/wiki/**`, `order-exception` ontology, `agentos-app` endpoints, and existing tests remains unchanged (ADR-0008).
- Affected repositories on `feature/enterprise-ai-composition`: `wiki-service`, `ontology-platform`, `agentos-platform`. No other repo or concurrent worktree is touched.
