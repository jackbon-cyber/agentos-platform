# Proposal: 企业 AI 六层组合基线校准与兼容门禁

## Why

`ENTERPRISE_AI_COMPOSITION.md` 对第②④层与回查落地程度判断偏乐观（「80% 已实现」不成立，按六层贯通口径约 50–55% 存量），且 `workbench` 规格仍声明 Integration Hub / Evaluation Lab 不可用，与已实现代码冲突。在启动四阶段全量落地前，必须先把权威基线、术语、分支策略与向后兼容约束固化，防止后续改动破坏 `agent-platform` 跨仓 IT、`ontology-platform` 边检域精确断言与多条在途分支。

## What Changes

- 修订 `docs/ENTERPRISE_AI_COMPOSITION.md`：按代码证据重评六层完成度，写明各阶段目标、统一入口与纳入/排除范畴（排除 MAP 在途 35 个 GraphHarness 文件）。
- 增补 `GLOSSARY.md`：markdown-first、frontmatter、客户域本体包、数字员工岗位包、自主等级、组合根等术语。
- 新增 `docs/adr/0008-composition-compatibility-and-isolation.md`：additive-only、独立本体目录、独立 wiki 路径、双轨鉴权、并发工作树隔离、feature 分支合并策略。
- 校准 `openspec/specs/workbench/spec.md`：Integration Hub 与 Evaluation Lab 已由后端真实端点支持，移除「不可用」断言；保留「后端未提供端点时必须显式标注不可用」的通用要求。
- 建立阶段 0–3 的 OpenSpec 路线图与验收门禁。

无 BREAKING 变更：不改任何现有 HTTP 契约、数据库迁移、MCP 工具集合或鉴权算法。

## Capabilities

### New Capabilities
- `enterprise-composition-baseline`: 六层组合的权威能力基线、阶段划分、纳入/排除范畴与向后兼容门禁。

### Modified Capabilities
- `workbench`: 工作区可用性口径与真实后端能力对齐（Integration Hub / Evaluation Lab 不再标注不可用）。

## Impact

- 文档：`docs/ENTERPRISE_AI_COMPOSITION.md`、`GLOSSARY.md`、`docs/adr/0008-...`、`openspec/specs/workbench/spec.md`。
- 代码：本阶段不改生产代码。
- 受影响既有测试：`agent-platform/HarnessPhase3ProductionPathIT`、`ontology-platform/RealOntologyBranchLineNumberTest`、`agentos-platform` 前端 workspace-registry 测试——均须保持全绿。
