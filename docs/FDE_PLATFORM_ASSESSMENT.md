# 评估报告 · Ontology + Agent Runtime + Action + FDE 工作台 的落地可行性

> 评估对象：微信文章《企业 AI 如何真正落地？Ontology + Agent Runtime + Action + FDE 工作台完整架构揭秘》
> 配图：`F:\本体+FDE+ontology图` 下 8 张（已 OCR，脚本见 `scripts/ocr_fde_images.py`）
> 依据：`agent-platform`、`ontology-platform`、`agentos-platform` 三个仓库的实际模块与类，而非文档宣称。
> 结论分级：✅ 已具备 ｜ 🟡 部分具备 ｜ ❌ 缺失

## 1. 评估结论（先看这里）

**可行，且三个平台的分工与文章的"Ontology / Agent Runtime / Action"三块高度吻合。** 真正的短板不在架构，而在两处工程面：

| 维度 | 结论 | 一句话依据 |
|---|---|---|
| 核心四块中的前三块 | ✅ 基本落地 | 本体元模型、运行时、受控 Action 在三个仓库中都有对应实现 |
| FDE Workbench 八大工作区 | 🟡 后端约 5/8，前端约 1/8 | 能力散落在两个 studio-web，未形成统一工作台 |
| Release Center | ❌ 缺失 | 无制品版本、环境发布、灰度、回滚的实现 |
| Control Plane / Data Plane 分离 | 🟡 概念存在、未产品化 | 部署上是单体应用，没有控制面/数据面的独立进程与配置下发 |
| 治理体系 | ✅ 后端齐全，前端缺失 | authz / tenant / audit / approval 均有实现，无可视化治理界面 |

## 2. 文章的四块架构与三个仓库的对应关系

| 文章主张 | 对应仓库 | 实际证据 | 评级 |
|---|---|---|---|
| Ontology：业务对象、关系、规则、函数、动作 | `ontology-platform` | `ontology/object-types`、`link-types`、`properties`、`functions`、`action-types`；`platform-runtime` 的 `graph/instance/query/temporal`；`platform-logic` 的 `metric/rule/state/synergy` | ✅ |
| Ontology 作为 Context Engine 的数据来源 | `ontology-platform` + `agentos-platform` | `platform-context/pipeline`；`agentos-ontology-bridge` 的 `OntologyContextAdapter` → `ContextPipeline.build` | ✅ |
| Agent Runtime：编排、上下文、模型、工具、策略、执行、审批、沙箱、可观测 | `agent-platform` | 核心包含 `assembly/audit/prompt/registry/knowledge/mcp/memory/message/mindstate/multiagent/permission/sandbox/skill/tracing`；`ApprovalService`、`ApprovalGate`、`PgApprovalStore` | ✅（模型网关待确认） |
| Action：Function 与 Action 分离、前置条件、权限、策略、审批、执行、后置校验、审计 | `ontology-platform` + `agentos-platform` | `platform-action/rest`；`ActionEngine` 已含审批工作流（`approvals()` / `approveAndExecute`）与结果验证（`ResultVerifier`，失败返回 `VERIFICATION_FAILED`）；`agentos` 的 `ActionValidationChain`（授权 → 前置 → 幂等）→ `ActionEngine.execute`；`V4__audit.sql` 审计落库 | 🟡（回查规则默认未配置） |
| FDE Workbench：八个工作区 | 两个 `studio-web` | 见 §3 | 🟡 |

判断依据的要点：文章强调"Ontology 不只是知识图谱，而是可执行本体"，这与 `ontology-platform` 的事实一致：它同时带有 `functions`、`action-types`、`platform-logic/rule`，不是纯静态模型。

## 3. FDE 八大工作区逐个评估

| # | 工作区 | 后端现状 | 前端现状 | 评级 |
|---|---|---|---|---|
| 1 | Ontology Studio | ✅ 元模型与版本化模型齐全 | ✅ `studio-web` 已有 `ObjectTypePanel`、`PropertyPanel`、`RelationPanel`、`RuleActionPanel`、`GraphView`、`InstancePanel`、`EventPanel`、`ValidationPanel` | ✅ |
| 2 | Integration Hub | ✅ `platform-integration` 已有 `CsvImportConnector`、`JdbcConnector`、`MysqlConnector`、`PostgresqlConnector`、`RestConnector`、`OntologyConnector`，以及 `identity`、`mapping`、`profiling` | ❌ 无连接管理界面 | 🟡 |
| 3 | Agent Studio | ✅ `agent-platform` 有 registry、prompt、skill、mcp、multiagent；`agentos` 有 A2A Agent Card | ❌ 无 Agent 构建/编排界面 | 🟡 |
| 4 | Action Studio | 🟡 有 Action 定义与校验链，审批工作流已具备（`ActionEngine.approvals()`），但回查规则默认未配置 | 🟡 `ActionPage` 是调用/验证页，不是设计器 | 🟡 |
| 5 | Evaluation Lab | 🟡 有工程级测试（后端、前端、端到端），无业务用例评测与效果分析 | ❌ | 🟡 |
| 6 | Governance Center | ✅ `platform-security` 的 `authz/audit/sso/tenant`；`agentos` 的审计检索 API | ❌ 无治理配置界面 | 🟡 |
| 7 | Release Center | ❌ 无制品版本、环境发布、灰度、回滚 | ❌ | ❌ |
| 8 | Observability | ✅ `platform-observability` 的 `business/health/trace`；`agent-platform` 的 `tracing` | ❌ 无监控界面 | 🟡 |

统计：**后端具备约 5/8，前端具备约 1/8。**

## 4. 「八点模块是不是对应前端能力」的判定

**部分是，但不能只当前端做。** 判定如下：

- 从产品形态看，FDE Workbench 确实是**前端工作台**：它是工程师在客户现场的操作入口，八个工作区天然是八个界面。
- 但每个工作区背后都必须有**后端制品与状态**：版本、发布记录、策略、评测结果、审计。没有这些，界面只是表单。
- 因此准确定位是：**前后端成对的「工程交付面」**，前端是形态，后端是实质。

当前状态恰好印证这一点：后端能力散落在 `ontology-platform` 与 `agent-platform`，前端能力散落在两个 `studio-web`，**没有一处把它们收拢成统一工作台**。这是当前最主要的工程缺口。

## 5. 关键技术差距（按影响排序）

| 差距 | 影响 | 建议 |
|---|---|---|
| 无 Release Center | 无法做环境隔离、灰度与回滚，制品变更无追溯 | 优先做：制品版本 + 环境发布 + 回滚，复用已有 `ArtifactRepository` |
| FDE 工作台未统一 | 八个工作区分散在两个前端应用，交付体验断裂 | 新建统一工作台外壳，按工作区挂载已有页面 |
| Model Gateway 路由与成本管理 | `AiGatewayAdapter` 只按降级链编排提供方；全仓库无 Cost / Budget / Quota 实现 | 补模型成本与配额管理，路由继续复用降级链 |
| 后置校验（Postcondition Verification） | 机制已存在但默认不生效：`ResultVerifier` 的默认 `presenceCheck` 为 `result -> true`，即不回查 | 为每个 Action 注入具体的回查规则，而不是新建机制 |
| 跨系统事务/补偿 | 一次业务操作可能跨 MES、ERP、库存 | 已有幂等基础，需补 Saga/补偿编排 |
| Control Plane / Data Plane 未分离 | 多租户与私有化部署的边界靠配置而非架构 | 部署层面拆分，先做配置下发与版本发布通道 |

## 6. 可行性评分

| 部分 | 可行性 | 理由 |
|---|---|---|
| Ontology（含可执行本体） | 高 | 已有元模型、运行时、规则与函数，只需补齐 Policy 与版本化 |
| Agent Runtime | 高 | 组件最全，多数为配置与整合工作 |
| Action（受控执行） | 中高 | 校验链与幂等已具备，缺后置校验与跨系统补偿 |
| FDE Workbench | 中 | 后端大半可复用，前端需新建约 7 个界面 |

## 7. 建议的落地顺序

1. **Release Center**（唯一完全缺失且影响交付的核心项）
2. **统一 FDE 工作台外壳**，先挂载已有的 Ontology Studio 与 Governance/Audit 视图
3. **Action 后置校验 + 补偿编排**
4. **Integration Hub / Observability 界面**（后端已具备，纯前端工作）
5. **Evaluation Lab 产品化**
6. **Control Plane / Data Plane 部署拆分**

## 8. 本次评估的边界

- 图片内容通过 OCR 获取，个别文字可能有识别误差（例如架构图中的连线关系无法还原），结论以文字标签为准。
- `Model Gateway`、`Agent Studio 设计器`是否存在于未检查的文件中，未做穷尽搜索，标记为"待确认"而非"缺失"。
- 评分基于代码结构与模块存在性，未做性能与容量评估。
