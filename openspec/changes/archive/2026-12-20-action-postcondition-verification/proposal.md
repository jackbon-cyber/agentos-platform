# Proposal · 动作后置校验与回查

## What & Why

Action 执行目前是「调用成功即成功」：`ActionEngine` 持有 `ResultVerifier`，但装配时用的是无参构造，`presenceCheck` 恒为 `result -> true`。评估报告（`docs/FDE_LANDING_ASSESSMENT.md`，风险 R2）明确指出：上游 HTTP 200 并不代表业务状态真的变了，审计链在最后一步断掉。

后果是可判定的：下游系统返回 200 但实际未落库（异步、被业务规则丢弃、写错对象）时，平台会把一次**没有发生**的变更记为成功，操作者据此认为业务已生效。跨系统动作部分失败时也没有任何补偿，数据停在半途。

本项目要提供的是：可配置的回查规则、执行后真实回读业务状态、校验不符时判定失败并执行补偿，全部留痕。

## Non-goals

- 不实现通用的 Saga 编排引擎（只覆盖单动作失败补偿，复杂跨系统编排见后续）。
- 不重写上游 `ActionEngine`；后置校验与补偿在桥接层完成，因为只有那里同时拥有请求参数与业务状态读取能力。
- 不提供业务系统的真实适配器（JDBC/REST 连接器由部署配置注入，本阶段提供可替换端口与一个 JDBC 实现）。
- 不做回查规则的可视化编辑器（工作台只做增删查）。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-spi` | 新增 `PostconditionRule`、`CompensationRequest`、`CompensationRecord`、`PostconditionVerdict` |
| `agentos-ontology-bridge` | 新增回查守卫 `ActionPostconditionGuard` 与端口 `BusinessStateReader`、`ActionCompensator`、`PostconditionRuleRegistry` |
| `agentos-app` 迁移 | `V6__action_postcondition.sql`：`business_state`、`action_postcondition`、`action_compensation`（含 `tenant_id` 与 RLS） |
| `agentos-app` | 新增 `ActionGovernanceController`：回查规则读写、补偿记录查询；JDBC 端口实现 |
| `agentos-app` 装配 | 用带 `presenceCheck` 的 `ResultVerifier` 与回查守卫装配动作链路 |
| `agentos-studio-web` | Action Studio 展示后置校验结论与补偿记录，并支持配置回查规则 |
| 错误码 | 新增 `POSTCONDITION_UNVERIFIED`（422） |
| 测试 | 守卫单测、JDBC 集成（含跨租户）、REST、Playwright 端到端 |

## 影响

- 向后兼容：新增端口与端点，`BridgeActionResponse` 结构不变；未配置规则时行为与今天一致，但结果中显式标注 `verification=NOT_CONFIGURED`。
- 安全影响：回查规则与补偿记录属租户数据，必须 RLS；规则变更与补偿必须写审计。
- 数据影响：新增三张表；`business_state` 是本阶段用于真实回读的业务状态存储，由 `ActionExecutor` 写入、由回读端口读取。
- 失败语义：后置校验不通过时返回 `VERIFICATION_FAILED`，并尽力补偿；补偿失败不得掩盖校验失败，必须同时报告。
