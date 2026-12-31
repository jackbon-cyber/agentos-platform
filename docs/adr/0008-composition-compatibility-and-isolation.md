# ADR-0008: 六层组合落地的向后兼容与并发隔离约束

> 状态：Accepted（2026-12-31）
> 适用范围：阶段 0–3 全部跨仓变更（`agentos-platform`、`wiki-service`、`ontology-platform` 及后续阶段涉及的 `agent-platform`）

## 背景

六层组合落地涉及多个已有稳定工程与多条并发在途分支。若直接修改既有本体目录、Wiki 契约端点或鉴权算法，会破坏其他工程已通过的测试与在途工作。因此先定兼容边界，再动代码。

## 决策

1. **只做增量（additive-only）**：既有 HTTP 端点、请求/响应字段、HMAC 签名算法、MCP 标准工具集（12 个）、数据库迁移文件 V1–V6 均不得就地修改或删除；新能力走新路径、新表、新配置开关。
2. **客户域本体独立目录**：客户 VIP 本体包置于 `ontology-platform/platform-app/src/main/resources/ontology/customer-vip/`，不修改仓库根 `ontology/`（边检域，被 `RealOntologyBranchLineNumberTest` 精确断言）。运行期通过 `ontology.active-domain` 选择，默认保持 `order-exception`。
3. **markdown-first 独立模块与路径**：在 `wiki-service` 内新增 markdown-first 摄入包，暴露 `/api/markdown-first/**`，写独立表；不改 `/api/wiki/**` 契约、`AGENTS.md` 主版本与 HMAC 鉴权。`agent-platform` 的 `HarnessPhase3ProductionPathIT` 依赖上述契约。
4. **统一 IdP 双轨并存**：`agentos-platform` 新入口 `DigitalEmployeeRuntime` 使用 OIDC；wiki 的 HMAC 与 MAP 静态 Key 默认保持开启，仅通过可选配置收敛，禁止就地替换。
5. **并发工作树隔离**：不触碰 `agent-platform/.worktrees/agent-platform-loop`、`multi-agent-platform/.worktrees/*`、MAP 35 个未提交 GraphHarness 文件、`data-agent` 与 `BMA` 的在途分支。
6. **分支策略**：三仓同名 `feature/enterprise-ai-composition` 分支开发，各阶段全绿后合并 main 并推送 GitHub；每阶段停下确认。

## 放弃的备选

- 直接把客户域加入根 `ontology/`：破坏边检域引用一致性测试与精确行号断言。
- 直接升级 `AGENTS.md` 与 `/api/wiki/**`：破坏 `agent-platform` 跨仓生产路径 IT。
- 直接替换 wiki HMAC 为 OIDC：同上，且破坏现有部署。
- 直接在 main 上改：违反并发隔离与 skill 纪律。

## 验证门禁

每阶段结束必须执行：受影响仓全量单测、跨仓 E2E、前端 Playwright/Vitest、`openspec validate --all --strict`；任何既有测试失败即回退该阶段变更。
