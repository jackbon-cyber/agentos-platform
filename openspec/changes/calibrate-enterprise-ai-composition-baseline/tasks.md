# Tasks

## 1. 术语与 ADR 落盘

- [x] 1.1 在 `GLOSSARY.md` 增补 markdown-first、frontmatter、客户域本体包、组合根、数字员工岗位包、自主等级术语，验证 `git diff` 仅新增术语行
- [x] 1.2 落盘 `docs/adr/0008-composition-compatibility-and-isolation.md`，验证文件存在且含 additive-only、独立本体目录、独立 wiki 路径、双轨鉴权、并发隔离五条约束

## 2. 权威组合文档校准

- [x] 2.1 修订 `docs/ENTERPRISE_AI_COMPOSITION.md` 的六层完成度、②④与⑤评级、50–55% 存量口径、四阶段路线与纳入/排除范畴，验证文档含阶段 0–3 与明确排除 MAP 在途文件
- [x] 2.2 校准 `openspec/specs/workbench/spec.md` 的 Integration Hub / Evaluation Lab 可用性描述，验证 `openspec validate --all --strict` 零错误

## 3. 校验与提交

- [x] 3.1 运行 `openspec validate calibrate-enterprise-ai-composition-baseline --strict`，验证退出码 0
- [x] 3.2 复核三仓回归测试（agentos 后端 159+前端 46、wiki-service 13、ontology-platform 12 模块）均全绿，将阶段 0 文档与 artifact 提交到 `feature/enterprise-ai-composition`，全绿后合并 main 并推送 GitHub

## Workflow follow-up

- 停下等待用户确认后进入阶段 1（P0 六层贯通 + C001）。
- 按 `spec-driven-flow-pro` 第 9 步执行 verify-e2e、归档并向用户确认、写 handoff。

