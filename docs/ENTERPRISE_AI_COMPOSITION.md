# 企业 AI 六层组合方案（Markdown-first + LLM Wiki + Ontology + AI Agent + Harness + 数字员工）

> 本文是跨仓库组装的权威说明：哪些能力已经实现并验证、哪些还欠缺、
> 服务如何组合成一个可部署系统、总体驱动入口放在哪里。
> 单仓内部实现细节见 [ARCHITECTURE.md](ARCHITECTURE.md)、[MODULES.md](MODULES.md)。
> 向后兼容与并发隔离硬约束见 [docs/adr/0008-composition-compatibility-and-isolation.md](docs/adr/0008-composition-compatibility-and-isolation.md)。
>
> 来源：微信文章《企业 AI 完整技术架构：Markdown-first + LLM Wiki + Ontology + AI Agent + Harness，构建真正的企业级数字员工》
> （https://mp.weixin.qq.com/s/tjclyH-TOhJWv_UZMewt3A ）及同目录 8 张架构图（本地 OCR 读取）。
>
> 一句话本质：先把企业知识存成可读可关联的资产，再用 Ontology 对齐业务对象、用 AI Agent 规划执行、用 Harness 兜住可靠运行，最终封装成能接岗位活的数字员工。
>
> 基线口径（2026-12-31 代码证据复核）：按「通用平台引擎能力」算约 80% 存量；
> 按「文章六层完整落地 + C001 九步四分支 + 一键部署」算 **约 50–55% 存量、45–50% 待建/待配置**。
> 百分比为工程粗估，不可据此宣称任一业务闭环已达成。

## 0. 统一分支与使用方式

所有纳入组合范畴的工程统一使用分支 `feature/enterprise-ai-composition`（已推 GitHub）；
每阶段全绿后合并回 `main` 并保留该分支承载后续阶段。部署与验收统一按同一 ref 对齐版本。

| 范畴 | 工程 | 分支 | 用途 |
|---|---|---|---|
| 核心常驻 | `agentos-platform` | `feature/enterprise-ai-composition` | 唯一对外入口/组合根、桥接、`DigitalEmployeeRuntime`、数字员工模块、全栈部署 |
| 核心常驻 | `wiki-service` | `feature/enterprise-ai-composition` | 第①②层：markdown-first 摄入 + LLM Wiki |
| 核心常驻 | `ontology-platform` | `feature/enterprise-ai-composition` | 第③层：本体引擎 + 客户 VIP 域包 |
| 核心常驻 | `agent-platform` | 阶段 1 不改；阶段 2 起建同名分支 | 第④⑤层内核（语义 Planner 等） |
| 可选 profile | `business-midplatform-agent` / `data-agent` / `multi-agent-platform` | 按需建同名分支 | 主子编排、语义门禁盲审、编排控制台；MAP 默认执行器为确定性桩，非生产引擎 |
| 明确排除 | `multi-agent-platform` 未提交 35 个 GraphHarness 文件 | 不触碰 | 另一进程在途工作，阶段 3 单独裁决 |

## 1. 六层与主责工程（复核后）

| 文章层 | 主责工程 | 已验证存量 | 待建/待配置 | 完成度 |
|---|---|---|---|---|
| ① Markdown-first 知识底座 | `wiki-service` 新增模块 + 企业知识内容仓 | `AGENTS.md` Schema、`WikiSchemaService`、Markdown 页面落盘 | Git 内容仓、frontmatter 校验、`index.md` 导航、文档转换、按需加载 | ~10% |
| ② LLM Wiki | `wiki-service` | Ingest/SHA 幂等/版本/溯源、编译门禁、混合检索、MCP、HMAC 租户隔离；`LlmWikiCompiler` 存在且用 fake HTTP 服务端测过 | 默认确定性编译器正则抽取（每源最多 2 个 Concept 页）；无持续 Lint、实体-主题自动组织 | ~60% |
| ③ Ontology | `ontology-platform` | 七要素引擎、ActionEngine、Precondition、ResultVerifier、标准 JSON-RPC MCP、ContextPipeline | 仅 `otp-border-inspection` 与 `order-exception` 域包；目标客户 VIP 域 0%；无 CRM 连接器 | 引擎 ~75%，客户域 0% |
| ④ AI Agent | `agent-platform` + 场景服务 | 16 端口、真实 `HarnessAgent` 调用（模型侧桩）、Tool/MCP/Skill/Memory、规则意图 | `TemplatePlanner` 自述不理解任务语义、无动态重规划 | ~60% |
| ⑤ Harness | `agent-platform` + `agentos-ontology-bridge` | checkpoint/resume/幂等/Outbox、审批 Fail-Closed、沙箱、权限、指标、`ActionPostconditionGuard` 已接入 `OntologyActionAdapter` | 后置校验 `NOT_CONFIGURED` 不算失败且无预置规则、无业务状态回写；EvalLab 内存存储 | 机制 ~80%，C001 验证闭环配置 0% |
| ⑥ 数字员工 | `agentos-platform` 新增模块 | BMA `DomainPack.demoPacks()` 演示包、FDE EvalLab/IntegrationHub 轻量原型、Release Center、OIDC/A2A | 无岗位包、一岗五制、L1–L3 自主等级、KPI 模型 | ~20% |

关键边界（原文强调，不得违背）：

- LLM Wiki 不取代 RAG：Wiki 负责入库组织与关联，RAG 负责查询时大规模召回。
- Ontology MCP 只管连接与调用；规则、权限、事务由受控业务执行层负责。
- 工具调用成功不等于业务成功，必须回查验证；Multi-Agent 不是越多越好。
- `NOT_CONFIGURED` 不得表述为「已验证」（见 `openspec/specs/action-postcondition/spec.md`）。

## 2. 总体驱动入口：agentos-platform (组合根)

`agentos-platform` 是唯一对外入口与组合根，同时承担三重角色：

1. **部署组合根**：`agentos-ontology-bridge`、`agentos-agent-bridge` 已装配在 `agentos-app` 内；按同模式须补 `agentos-wiki-bridge` 连接 wiki-service。
2. **运行时总驱动（待新建）**：`DigitalEmployeeRuntime` 任务编排服务，持有一次任务
   完整状态，串起九步链：读知识（wiki）→ 关联知识（wiki）→ 查业务对象（ontology）
   → 规划任务（agent）→ 权限与审批门禁（harness）→ 执行 Action（ontology）
   → 业务系统更新 → 回查验证（postcondition guard）→ 反馈归档（审计）。
3. **对外唯一入口**：`agentos-studio-web` + agentos-app API/A2A；内部服务只在内网
   互调，身份统一由 agentos 签发；wiki HMAC 与 MAP 静态 Key 采用双轨并存，禁止就地替换（ADR-0008）。

组合形态：

```text
用户/渠道
  → agentos-app（DigitalEmployeeRuntime + bridges + release-center/FDE/审计/EvalLab）
      ├─ wiki-service       第①②层（/api/markdown-first/** + /api/wiki/**）
      ├─ ontology-platform  第③层（MCP/HTTP，经 ontology-bridge）
      └─ agent-platform     第④⑤层内核（经 agent-bridge）
  可选场景插件：business-midplatform-agent / data-agent / multi-agent-platform
```

## 3. 贯穿案例 C001 VIP 升级（九步四分支）

需求：「查客户 C001 是否符合 VIP 升级条件，满足则按规定办成」。

| 步 | 层 | 现状 |
|---|---|---|
| 1 读客户等级制度/VIP 规则（Markdown 知识） | ① | ❌ 无知识内容仓与摄入模块 |
| 2 定位客户等级、VIP 权益、审批要求关联知识 | ② | ⚠️ wiki-service 检索可用，但需先有第 1 步内容 |
| 3 查 Customer C001 对象、合同/订单/权益关系 | ③ | ⚠️ 引擎有，客户域包无 |
| 4 规划：查客户→取规则→校验资格→判断审批→选动作 | ④ | ⚠️ TemplatePlanner 模板式，语义 Planner 列 P1 |
| 5 权限检查、状态记录、上下文加载、审批门禁 | ⑤ | ✅ ExecutionUnit/审批门禁/审计 |
| 6 执行 ChangeLevel Action | ③④ | ⚠️ ActionEngine 有，ChangeLevel 域动作无 |
| 7 同步 CRM/权益系统 | 外部 | ❌ 需 stub/真实连接器 |
| 8 回查客户等级是否真变更、权益是否生效 | ⑤ | ⚠️ 守卫有，规则与业务状态回写需配置 |
| 9 反馈结果、记录任务状态与审计 | ⑥ | ⚠️ 审计有，数字员工任务归档待 DigitalEmployeeRuntime |

必须验收的四分支：不够条件、需审批、中断续跑、验证不过。

## 4. 部署组织：一个 Stack、一份配置、一份版本清单

仓库保持独立（不合仓，保留各自全量测试基线），部署统一编排：

- 核心常驻 4 服务：agentos-platform、ontology-platform、wiki-service、agent-platform
  （+ PostgreSQL/Redis 基础设施）。
- 可选场景 3 服务经 compose profile 按需开启：business-midplatform-agent、
  data-agent、multi-agent-platform（MAP 默认执行器为确定性桩，非生产引擎，启用须接真实上游）。
- 统一定义落在 `agentos-platform/deploy/`：全栈 compose、一份 `.env`、版本锁定清单
  `release-manifest.yaml`（哪组跨仓版本是配套测过的组合，整组升、整组测）。
- 服务间用 compose 服务名寻址；各仓 README 中散乱的本地启动方式收口为各自 Dockerfile。

现状差距：agentos 仅有 `docker-compose.dev.yml` 与后端/前端 Dockerfile、k8s base；
全栈 compose、统一 `.env`、版本清单、wiki-service Dockerfile 均待补。

## 5. 欠缺能力与四阶段路线

| 阶段 | 优先级 | 缺口 | 落点 |
|---|---|---|---|
| 0 | — | 基线校准、术语/ADR、统一分支与纳入/排除范畴 | `agentos-platform` 文档 + OpenSpec |
| 1 | P0 | Markdown-first 内容仓 + 摄入模块（Git/frontmatter/index.md/按需加载） | 内容仓 + `wiki-service` 新增模块 |
| 1 | P0 | 客户域 Ontology 包（Customer/Order/Contract/Product、VIP 规则、ChangeLevel Action、CRM stub） | `ontology-platform` 独立目录 `customer-vip` |
| 1 | P0 | 后置校验规则 + `business_state` 回写接线 | `agentos-platform` |
| 1 | P0 | `DigitalEmployeeRuntime` + `agentos-wiki-bridge`；C001 九步四分支验收 | `agentos-platform` |
| 1 | P0 | 全栈 compose、`.env`、版本清单、wiki-service Dockerfile | `agentos-platform/deploy/`、`wiki-service` |
| 2 | P1 | Wiki Lint（孤立页/重复页/过期/失效双链/无来源结论 + 冲突人工审核队列） | `wiki-service` 新增 Lint 服务 |
| 2 | P1 | 数字员工岗位包（职责/知识/Skill/工具/权限/流程/L1–L3、一岗五制、KPI） | `agentos-platform` 新增模块 |
| 2 | P1 | 语义 Planner（LLM 规划 + 动态重规划） | `agent-platform` |
| 2 | P1 | 统一鉴权面收敛（双轨并存，默认保留 wiki HMAC） | `agentos-platform` 等 |
| 3 | P2 | 统一评估看板（知识准确率/覆盖率/溯源率 + 任务完成率/结果正确率） | `agentos`/`data-agent`/EvalLab |
| 3 | P2 | EvalLab 持久化（替换 `in-memory`）、灰度路由真实执行、现场画像/遥测与资产沉淀闭环 | `agentos-platform` |
| 3 | P2 | MAP 在途 35 个 GraphHarness 文件正式裁决 | `multi-agent-platform` 独立变更 |

实施顺序对应原文五阶段：①知识工程 → ②LLM Wiki 治理 → ③Ontology 客户域 →
④Agent+Harness 全链路（C001）→ ⑤数字员工岗位试点（AI 流程/客服员工起，L1→L2）。
知识工程与 Ontology 建模可并行。**每个阶段独立 OpenSpec 变更，全绿后停下待确认再进下一阶段。**

## 6. 验证记录

- agent-platform：`mvn test -o` 15 模块 BUILD SUCCESS（52:51，2026-12-31）。
- ontology-platform：`mvn test -o` 12 模块 BUILD SUCCESS。
- wiki-service：12 单元测试 + 1 生产路径 IT = 13 `@Test` BUILD SUCCESS。
- agentos-platform：后端 159 tests、前端 14 文件/46 tests、`openspec validate --all --strict` 45 项通过。
- 跨仓六层贯通测试：**尚未建立**，阶段 1 起补齐。
- 部署/组合文档验证见 §7（本文与代码现状逐条对照日期以 git 历史为准）。

## 7. 已知限制与非目标

- 不合并多仓源码；不新建重复总平台工程（agentos 即组合根）。
- AI 客服/研发/运营/流程等岗位员工按同一底座以岗位包配置复用，不各建一套体系。
- 工具调用量、Token、文档数不是价值指标；以任务完成率与结果正确率为准。
- 所有新增能力遵守 ADR-0008 的 additive-only 与并发隔离约束。
