# 企业 AI 六层组合方案（Markdown-first + LLM Wiki + Ontology + AI Agent + Harness + 数字员工）

> 本文是跨仓库组装的权威说明：哪些能力已经实现并验证、哪些还欠缺、
> 服务如何组合成一个可部署系统、总体驱动入口放在哪里。
> 单仓内部实现细节见 [ARCHITECTURE.md](ARCHITECTURE.md)、[MODULES.md](MODULES.md)。
>
> 来源：微信文章《企业 AI 完整技术架构：Markdown-first + LLM Wiki + Ontology + AI Agent + Harness，构建真正的企业级数字员工》
> （https://mp.weixin.qq.com/s/tjclyH-TOhJWv_UZMewt3A ）及同目录 8 张架构图（本地 OCR 读取）。
>
> 一句话本质：先把企业知识存成可读可关联的资产，再用 Ontology 对齐业务对象、用 AI Agent 规划执行、用 Harness 兜住可靠运行，最终封装成能接岗位活的数字员工。

## 1. 六层与主责工程

| 文章层 | 主责工程（已实现） | 部署单元 | 状态 |
|---|---|---|---|
| ① Markdown-first 知识底座 | wiki-service（待新增 markdown-first 模块）+ 企业知识 Git 内容仓 | wiki-service 内模块 | ❌ 待新建（见 §5） |
| ② LLM Wiki | wiki-service：RawSourceIngestionService 摄入、Deterministic/Llm WikiCompiler 编译 Entity/Concept/Topic 等页面、WikiHybridRetrievalService 混合检索、WikiMcpTools、版本与 SHA 溯源、HMAC 租户隔离 | wiki-service | ✅ 可直接复用（12 测试含生产路径 IT 全绿） |
| ③ Ontology | ontology-platform：platform-model/action/logic/context/security/runtime/integration；ActionEngine、Precondition、ResultVerifier、标准 JSON-RPC MCP、ContextPipeline 权限过滤 | ontology-platform（platform-app） | ✅ 平台可复用；❌ 客户域包缺失（见 §5） |
| ④ AI Agent | agent-platform 内核（HarnessAgent、TemplatePlanner、IntentResolver、Tool/MCP/Skill 注册、Memory）；应用层：business-midplatform-agent（主子编排）、multi-agent-platform（编排策略与控制台）、data-agent（语义→门禁→盲审） | agent-platform（PlatformServerApplication） | ✅ 强 |
| ⑤ Harness | agent-platform（ExecutionUnit 检查点/稳定幂等键/Outbox、PG 审批与恢复、沙箱、六级压缩、15s Fail-Closed 审批门禁）+ agentos-ontology-bridge 的 ActionPostconditionGuard 回查验证 | 同上 + agentos 桥 | ✅ 强：工具成功 ≠ 业务成功的回查已落地（POSTCONDITION_UNVERIFIED） |
| ⑥ 数字员工 | 碎片：agentos FDE（EvalLab/IntegrationHub）、BMA DomainPack、MAP Agent 版本管理 | 待在 agentos 新增 digital-employee 模块 | ❌ 待新建（见 §5） |

关键边界（原文强调，不得违背）：

- LLM Wiki 不取代 RAG：Wiki 负责入库组织与关联，RAG 负责查询时大规模召回。
- Ontology MCP 只管连接与调用；规则、权限、事务由受控业务执行层负责。
- 工具调用成功不等于业务成功，必须回查验证；Multi-Agent 不是越多越好。

## 2. 总体驱动入口：agentos-platform (组合根)

`agentos-platform` 是唯一对外入口与组合根，同时承担三重角色：

1. **部署组合根**：`agentos-ontology-bridge`、`agentos-agent-bridge` 已装配在
   `agentos-app` 内；按同模式须补 `agentos-wiki-bridge` 连接 wiki-service。
2. **运行时总驱动（待新建）**：`DigitalEmployeeRuntime` 任务编排服务，持有一次任务
   完整状态，串起九步链：读知识（wiki）→ 关联知识（wiki）→ 查业务对象（ontology）
   → 规划任务（agent）→ 权限与审批门禁（harness）→ 执行 Action（ontology）
   → 业务系统更新 → 回查验证（postcondition guard）→ 反馈归档（审计）。
3. **对外唯一入口**：`agentos-studio-web` + agentos-app API/A2A；内部服务只在内网
   互调，身份统一由 agentos 签发，避免多套鉴权碎片（现状：wiki HMAC、MAP 静态 Key、
   ontology security、agentos security 四套并存，统一 IdP 收敛列 P2）。

组合形态：

```text
用户/渠道
  → agentos-app（DigitalEmployeeRuntime + bridges + release-center/FDE/审计/EvalLab）
      ├─ wiki-service       第①②层（MCP/HTTP）
      ├─ ontology-platform  第③层（MCP/HTTP，经 ontology-bridge）
      └─ agent-platform     第④⑤层内核（经 agent-bridge）
  可选场景插件：business-midplatform-agent / data-agent / multi-agent-platform
```

## 3. 贯穿案例 C001 VIP 升级（九步）

需求：「查客户 C001 是否符合 VIP 升级条件，满足则按规定办成」。

| 步 | 层 | 现状 |
|---|---|---|
| 1 读客户等级制度/VIP 规则（Markdown 知识） | ① | ❌ 无知识内容仓与摄入模块 |
| 2 定位客户等级、VIP 权益、审批要求关联知识 | ② | ✅ wiki-service 检索（需先有第 1 步内容） |
| 3 查 Customer C001 对象、合同/订单/权益关系 | ③ | ⚠️ 引擎有，客户域包无（仅 spec/测试示例 ChangeLevel） |
| 4 规划：查客户→取规则→校验资格→判断审批→选动作 | ④ | ✅ TemplatePlanner/IntentResolver（模板式，语义 Planner 列 P1） |
| 5 权限检查、状态记录、上下文加载、审批门禁 | ⑤ | ✅ ExecutionUnit/审批门禁/审计 |
| 6 执行 ChangeLevel Action | ③④ | ⚠️ ActionEngine 有，ChangeLevel 域动作无 |
| 7 同步 CRM/权益系统 | 外部 | ❌ 需 stub/真实连接器（integration 模块有连接器框架） |
| 8 回查客户等级是否真变更、权益是否生效 | ⑤ | ✅ ActionPostconditionGuard（规则需随域包配置） |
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
全栈 compose、统一 `.env`、版本清单、wiki-service/Dockerfile 均待补。

## 5. 欠缺能力清单（按优先级）

| 优先级 | 缺口 | 落点 |
|---|---|---|
| P0 | Markdown-first 内容仓（企业知识 Git 仓：AGENTS.md/index.md、business/rules/cases 等目录、YAML frontmatter 元数据标准、Word/PDF→MD 转换） | 新建内容仓（非代码工程） |
| P0 | markdown-first 摄入模块：Git 摄入、frontmatter 校验、导航生成、按需加载；接 RawSourceIngestionService | wiki-service 新增模块 |
| P0 | 客户域 Ontology 包：Customer/Order/Contract/Product 对象与关系、VIP 规则 Function、ChangeLevel Action、CRM/权益连接器或 stub | ontology-platform ontology/ 域包 |
| P0 | 任务总驱动 DigitalEmployeeRuntime + agentos-wiki-bridge；C001 九步 + 四分支全链路验收 | agentos-platform |
| P1 | Wiki Lint：孤立页/重复页/过期/失效双链/无来源结论扫描 + 冲突人工审核队列（LLM 发现冲突 ≠ 能拍板） | wiki-service 新增 Lint 服务 |
| P1 | 数字员工模块：岗位包（职责/知识/Skill/工具/权限/流程/L1–L3 自主等级）、一岗五制、绩效指标（任务成功率、验证通过率、恢复率、人工介入率） | agentos-platform 新增模块 |
| P1 | 统一全栈部署：compose Stack、`.env`、版本清单、wiki-service Dockerfile | agentos-platform/deploy/、wiki-service |
| P1 | 语义 Planner：LLM 规划 + 动态重规划（现 TemplatePlanner 为模板式） | agent-platform |
| P2 | 统一评估看板（知识准确率/覆盖率/溯源率，业务价值指标）；统一 OIDC 身份面收敛 | agentos/data-agent/EvalLab |

实施顺序对应原文五阶段：①知识工程 → ②LLM Wiki 治理 → ③Ontology 客户域 →
④Agent+Harness 全链路（C001）→ ⑤数字员工岗位试点（AI 流程/客服员工起，L1→L2）。
知识工程与 Ontology 建模可并行。

## 6. 验证记录

- agent-platform：`mvn test -o` 15 模块 BUILD SUCCESS（52:51，2026-12-31）。
- ontology-platform：`mvn test -o` 12 模块 BUILD SUCCESS。
- wiki-service：12 tests BUILD SUCCESS。
- agentos-platform：后端 159 tests、前端 14 文件/46 tests、`openspec validate --all --strict` 45 项通过。
- 部署/组合文档验证见 §7（本文与代码现状逐条对照日期以 git 历史为准）。

## 7. 已知限制与非目标

- 不合并多仓源码；不新建重复总平台工程（agentos 即组合根）。
- AI 客服/研发/运营/流程等岗位员工按同一底座以岗位包配置复用，不各建一套体系。
- 工具调用量、Token、文档数不是价值指标；以任务完成率与结果正确率为准。
