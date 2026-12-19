# ADR-0002 · 阶段 0 首个变更只做 Ontology↔Agent 语义桥

- 状态：Accepted
- 日期：2026-12-19

## 背景

AgentOS 目标能力跨度很大（交互层、A2UI、A2A、Reflection、Skill Evolution、运营治理、AI Infra）。
一次性建完不现实，且价值不明确。需要选一个「复用最多、风险最低、能立刻验证 Agent 是否真正懂业务」的起点。

## 决策

首个 OpenSpec 变更限定为 **Ontology↔Agent 语义桥**：

- 把 ontology-platform 的 `ContextPipeline` 语义子图作为 Agent Perception/Planning 的输入。
- 通过 MCP 暴露本体能力（对象、属性、关系、动作）。
- 在 Action 执行前做业务规则、权限、前置条件与幂等校验。
- 前端新建 `agentos-studio-web`（React + Vite + AntD），可视化语义子图与 Action 校验结果。

不在本变更内：Reflection 闭环、A2UI 交互运行时、A2A、Skill Evolution、运营治理、AI Infra。

## 备选方案

| 方案 | 取舍 |
|---|---|
| A. 只做语义桥（选定） | 复用现有抽象最多；可端到端验证；风险最低 |
| B. 语义桥 + Reflection | 价值更大；但 Reflection 当前两侧都缺，范围膨胀、验收变模糊 |
| C. 语义桥 + A2UI 骨架 | 交互层是最大缺口；但 A2UI 运行时是全新设计，会拖长首个变更 |
| D. 先做 A2A | 协议清晰；但缺少语义与执行底座时价值有限 |

## 后果

- 正向：首个变更可以做到「后端 E2E + 前后端联调」全绿，建立工程基线。
- 负向：AgentOS 整体仍是长期路线图，不能宣称「已完成 AgentOS」。
- 后续：按阶段推进，每个阶段一次 OpenSpec 变更，独立归档。

## 相关

- ADR-0001
- openspec/changes/ontology-agent-semantic-bridge/
