# 交接 · 企业 AI 六层组合落地（阶段 0 完成）

更新时间：2026-12-31 15:10
当前分支：`feature/enterprise-ai-composition`（agentos-platform / wiki-service / ontology-platform 三仓同名并已推送 GitHub）
最新提交：agentos-platform `f3b21a8`；wiki-service `a48ce10`；ontology-platform `d862fbe`
进度：阶段 0 OpenSpec `calibrate-enterprise-ai-composition-baseline` 6/6 卡完成；四阶段路线 0/4 完成

## 1. 已确认结论（不要再讨论的）
- 分支模型：多仓统一同名分支 `feature/enterprise-ai-composition` 并推 GitHub；每阶段全绿后合并 main 且保留分支承载后续阶段（用户拍板 + ADR-0008）。
- 落地范围：阶段 0→1→2→3 四段推进，每段独立 OpenSpec 变更 + 全量测试 + 停下确认；P2 全部纳入（用户拍板）。
- 兼容门禁：additive-only；客户域本体独立目录 `customer-vip` 默认不激活；markdown-first 独立 `/api/markdown-first/**`；OIDC/HMAC 双轨并存；不碰在途 worktree 与 MAP 35 个未提交 GraphHarness 文件（ADR-0008）。
- 术语口径：组合根 = `agentos-platform`；六层贯通口径约 50–55% 存量、45–50% 待建/待配置。

## 2. 做到哪一步
- 已完成：阶段 0 全部 6 卡（GLOSSARY 增补、ADR-0008、组合文档校准、workbench spec 校准、OpenSpec 校验、三仓统一分支推送）。
- 验证绿灯：`agentos-platform` 后端 6 模块 159 测试（PostgreSQL localhost:55432 healthy）、前端 14 文件 46 测试（vitest）、`openspec validate --all --strict` 15 项通过、`verify-e2e.js` canArchive=true。
- 未开始：阶段 1（P0 六层贯通 + C001）、阶段 2（P1）、阶段 3（P2）。

## 3. 未解决问题
| 问题 | 已排除的可能 | 下一步怎么验 |
|---|---|---|
| 上一轮 maven 全量失败 52 errors | 不是代码问题；PostgreSQL `agentos-postgres` 容器退出导致 localhost:55432 拒绝连接 | 保持 `docker start agentos-postgres` healthy 后重跑已全绿 |
| 阶段 1 客户域本体与边检域共存 | 不修改根 `ontology/`，独立 `customer-vip` 目录 + 配置开关 | 阶段 1 分别断言两域可加载且既有测试全绿 |
| MAP 35 个 GraphHarness 未提交文件 | 本轮不碰、不纳入组合范畴 | 阶段 3 单独裁决 |

## 4. 下一步（可直接执行）
1. 用户确认后启动阶段 1：在 `agentos-platform` 建 OpenSpec 变更 `implement-p0-six-layer-c001-flow`（proposal / specs / design / tasks + validate）。
2. 按依赖顺序实现：wiki-service markdown-first 摄入 → ontology-platform `customer-vip` 域包 → agentos-platform `agentos-wiki-bridge` + `DigitalEmployeeRuntime` + 后置校验规则/状态回写 → 全栈 compose/`.env`/版本清单/Dockerfile。
3. 每卡 TDD 红绿重构 + 双线审查；阶段末跑三仓单测、C001 九步四分支跨仓 E2E、前端 Playwright/Vitest，全绿后合并 main 推送并停下确认。

## 5. 相关链接
- 权威组合方案：docs/ENTERPRISE_AI_COMPOSITION.md
- ADR：docs/adr/0008-composition-compatibility-and-isolation.md
- 阶段 0 变更：openspec/changes/calibrate-enterprise-ai-composition-baseline/
- 术语表：GLOSSARY.md
