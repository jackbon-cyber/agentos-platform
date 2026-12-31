# Design

## Context

三仓当前均处于 `main` 干净基线（`agentos-platform` 7050264、`wiki-service` a48ce10、`ontology-platform` d862fbe），且已建立同名 `feature/enterprise-ai-composition` 分支。周边工程存在多条并发在途分支与工作树：`agent-platform/.worktrees/agent-platform-loop`、`multi-agent-platform/.worktrees/*` 及 35 个未提交 GraphHarness 文件、`data-agent` 的 `harden-production-boundaries`、`BMA` 的 `impl-s0-s2`。

既有跨仓硬约束来自真实测试：`agent-platform/HarnessPhase3ProductionPathIT` 启动真实 wiki jar 并依赖 `/api/wiki/**` 与 HMAC 签名；`ontology-platform/RealOntologyBranchLineNumberTest` 直接加载根 `ontology/` 并精确断言引用一致性错误与行号；`ontology-platform` 的 `McpServerTest` 固定 12 工具。

## Goals / Non-Goals

**Goals:**
- 让权威组合文档与代码证据一致，明确四阶段路线与纳入/排除范畴。
- 把向后兼容门禁固化为 ADR 与可校验的 OpenSpec 契约。
- 在不触碰在途工作的前提下，为后续每阶段建立统一验收口径。

**Non-Goals:**
- 本阶段不修改生产代码、不改数据库迁移、不改 MCP 工具集。
- 不裁决或合并 `multi-agent-platform` 在途 GraphHarness 文件（留阶段 3）。

## Decisions

| 决策 | 选定 | 放弃的备选 | 理由 |
|---|---|---|---|
| 客户域本体落点 | `platform-app/src/main/resources/ontology/customer-vip/`，由 `ontology.active-domain` 切换，默认 `order-exception` | 直接扩展根 `ontology/` | 保住 `RealOntologyBranchLineNumberTest` 的精确断言与边检域完整性 |
| markdown-first 落点 | `wiki-service` 新增包 + `/api/markdown-first/**` + 独立表 | 修改 `/api/wiki/**` 与 `AGENTS.md` 主版本 | 保住 `agent-platform` 跨仓生产路径 IT |
| 鉴权收敛 | OIDC/HMAC 双轨并存，仅新入口使用 OIDC | 直接替换 wiki HMAC | 保住跨仓 IT 与现有部署 |
| 分支与集成 | 三仓同名 feature 分支，阶段全绿后合并 main 并推送 | 直接在 main 修改 | 遵守 skill 纪律与并发隔离 |

## Risks / Trade-offs

- [风险] 阶段 1 之后 wiki-service 同时承载两套摄入路径 → 缓解：markdown-first 只做 Git/frontmatter 规范化，落库后调用现有 `RawSourceIngestionService`，避免两套编译逻辑。
- [风险] 客户域与边检域共存导致运行期加载歧义 → 缓解：`ontology.active-domain` 显式选择，默认不变，测试中分别断言两域各自可加载。
- [风险] 文档口径与前端现状漂移 → 缓解：以本阶段 `workbench` 校准为起点，后续每阶段同步更新组合文档与 handoff。

## Migration Plan

1. 修订文档与 ADR，提交到 feature 分支。
2. `openspec validate calibrate-enterprise-ai-composition-baseline --strict`。
3. 复核既有测试未受影响（本阶段无生产代码变更）。
4. 合并 main 并推送三仓（同步 feature 分支状态），停下等待用户确认后进入阶段 1。
5. 回滚策略：文档与 OpenSpec artifact 可通过 git revert 回退，无数据迁移。

## Open Questions

无（阶段 2/3 的具体技术方案在各自 OpenSpec 变更中展开）。
