# ADR-0009: multi-agent-platform（MAP）不纳入企业 AI 组合范围

> 状态：Accepted（2026-12-31）
> 适用范围：`feature/enterprise-ai-composition` 阶段 0–3 组合落地

## 背景

企业 AI 六层组合以 `agentos-platform` 为唯一 Composition Root，阶段 1–3 已在
`wiki-service`、`ontology-platform`、`agentos-platform` 三仓以同名分支
`feature/enterprise-ai-composition` 落地并推送。

`multi-agent-platform`（MAP）为独立工程，其工作区存在与组合无关的在途未提交文件
（GraphHarness 相关及其它本地未提交改动）。按 ADR-0008「并发工作树隔离」约束，
不得触碰在途分支与未提交文件；将未审查代码纳入组合入口会破坏可复现性与回滚边界。

## 决策

1. **排除范围**：MAP 不纳入本组合的 Composition Root、部署清单与全量验证矩阵；
   本阶段不读取、不修改、不提交 MAP 工作区任何文件。
2. **隔离方式**：MAP 保持独立仓库、独立分支演进；组合侧仅通过既有桥接/契约
   （如 wiki HMAC、SPI 接口）与之交互，不引入 MAP 源码依赖。
3. **重新纳入条件**（全部满足后另行立项评审）：
   - MAP 在途改动已由其所有者提交并推送，工作区干净；
   - GraphHarness 能力边界、SPI 契约与测试矩阵已文档化；
   - 通过 ADR-0008 兼容性评审（端点/字段/迁移只增不改）后，再以新 OpenSpec change 纳入。

## 放弃的备选

- 直接把 MAP 未提交文件拷入 `agentos-platform`：污染组合入口、无法回滚、责任不清。
- 在本阶段顺带审查/提交 MAP：违反并发隔离，且与阶段 3（评估/灰度/IdP）无关。

## 验证门禁

阶段 3 全量验证只覆盖三仓（`agentos-platform`、`wiki-service`、`ontology-platform`）；
MAP 不在验证矩阵内，其在途状态由本 ADR 记录在案，后续纳入需另行过门禁。
