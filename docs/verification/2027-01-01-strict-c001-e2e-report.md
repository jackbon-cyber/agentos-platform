# 严格真实场景验证报告 — C001 九步四分支 + 官方 Playwright E2E（2027-01-01）

## 1. 验证结论

| 项 | 结果 | 证据 |
|---|---|---|
| C001 分支一（资格不足） | PASS `REJECTED_INSUFFICIENT` | 全新任务 `strict-b1-768181`，知识非空 |
| C001 分支二（审批暂停→完成） | PASS `WAITING_APPROVAL` → `COMPLETED/VERIFIED` | `strict-b2-768181` 两次调用 |
| C001 分支三（检查点续跑） | PASS `RESUMED_FROM_CHECKPOINT`、动作不重复 | 同任务第三次调用 |
| C001 分支四（CRM 写偏→补偿） | PASS `VERIFICATION_FAILED/MISMATCH` | `strict-b4-768181`，独立回读 `STANDARD` |
| 官方 Playwright Test Runner | PASS 1 passed (28.1s) | `npx playwright test` + `channel:'chrome'`，截图 3 张 |
| `DigitalEmployeeRuntimeTest` | PASS 5/5 | Maven Surefire |
| `CustomerVipOntologyTest` | PASS 3/3 | Maven Surefire |

## 2. 本次严格改造（消除自证循环）

- `DigitalEmployeeRuntime` 不再从动作返回值取 `crmSyncedLevel` 自写 `business_state`。
  步骤 6-7 改为：执行 `ChangeLevel` → **独立查询** Ontology `GET /api/customer-vip/crm-state`
  （`C001ActionExecutor.readCrmSyncedLevel` / `HttpC001ActionExecutor`）→ 把回读值落 `business_state` → 步骤 8 守卫回读校验。
- 分支四的“不一致”改为在权威侧真实发生：请求带 `simulate_crm_desync=true`，
  `CustomerVipProductionService` 让 `CrmSyncStub.syncLevel` 写 `STANDARD`，
  入口仍返回 `SUCCEEDED`；独立回读读到 `STANDARD`，守卫判 `MISMATCH` 并触发补偿（`RevertChangeLevel` 日志记录）。
- 知识不再为空：`KNOWLEDGE_DOCUMENTS` 传真实 Markdown 文档（`id: vip-eligibility-rules`，
  `topics: [vip-upgrade]`），`WikiBridgeClient.loadTopicContext` 经 Wiki 按主题加载，
  四分支均返回 `step1_2_knowledge=["vip-eligibility-rules"]`。
- `playwright.config.ts` 设 `use.channel='chrome'`，用系统 Chrome 跑官方 Runner，避免下载 Chromium 的锁冲突。

## 3. 真实验证流程（可复现）

```text
前置：PostgreSQL localhost:55432 (agentos-postgres)；JDK21 F:\tools\jdk21\jdk-21.0.13+9\bin\java.exe
      （系统默认 java 17 会 UnsupportedClassVersionError）
1) docker exec agentos-postgres psql -U postgres -d agentos
     -c "truncate agentos.digital_employee_task, agentos.business_state restart identity;"  # 清库，计数=0
2) 构建：agentos-platform / ontology-platform / wiki-service 均 mvn -q -DskipTests package
3) 启动（JDK21）：
   wiki:      java -jar wiki-service.jar --server.port=18080   (WIKI_SIGNING_KEY=local-dev-...)
   ontology:  SERVER_PORT=8090 ONTOLOGY_PRODUCTION_ENABLED=true ONTOLOGY_ACTIVE_DOMAIN=customer-vip
              ONTOLOGY_SIGNING_KEY=ontology-local-dev-signing-key java -jar platform-app-*-exec.jar
   agentos:   java -jar agentos-app.jar --agentos.digital-employee.enabled=true
              --agentos.wiki.base-uri=http://localhost:18080 --agentos.wiki.signing-key=local-dev-...
              --agentos.ontology.base-uri=http://localhost:8090 --agentos.ontology.signing-key=ontology-local-...
4) 登录：POST http://localhost:8082/api/agentos/auth/login {"userId":"demo-user","idpToken":""}
   → token，后续带头 X-AgentOS-Session，租户由会话解析为 tenant-a（不采信请求体）
5) 每分支先种子：POST ontology /api/customer-vip/customers（HMAC X-Auth-Token）
6) 执行：POST agentos /api/agentos/digital-employee/c001（全新 task_id，见第 4 节原文）
7) 独立复核：GET ontology /api/customer-vip/crm-state?customerCode=...（脚本外直查 CRM 桩）
8) 前端：npm run dev (5174) → npx playwright test（agentos-studio-web，channel chrome）
```

## 4. 数据流

```text
浏览器/脚本
  │  POST /api/agentos/auth/login → X-AgentOS-Session（tenant-a）
  ▼
agentos-app :8082  DigitalEmployeeController → DigitalEmployeeRuntime.publish
  ├─步1-2─ HTTP(HMAC actor.role.tenant) ─▶ wiki-service :18080
  │          POST /api/markdown-first/context?topic=vip-upgrade {documents:[vip-eligibility-rules.md]}
  │          ◀ ContextDocument[id=vip-eligibility-rules]（导航按 topics 命中，非全库）
  ├─步3──── HTTP(HMAC) ─▶ ontology-platform :8090 POST /api/customer-vip/eligibility
  │          ◀ {eligible, approvalRequired, reason}
  ├─步4──── 本地 SemanticPlanner.plan → [checkApproval, ChangeLevel, crmSync, readback]
  ├─步5──── RolePack 门禁 + 审批落检查点 digital_employee_task (step=5, WAITING_APPROVAL)
  ├─步6-7── HTTP(HMAC) ─▶ ontology POST /api/customer-vip/change-level {simulate_crm_desync?}
  │          └─▶ CustomerVipProductionService: 幂等门→审批→改等级→CrmSyncStub.syncLevel(VIP|STANDARD)→审计
  │          ◀ {status:SUCCEEDED, crmSyncedLevel:...}（仅作轨迹，不作校验依据）
  │          └─独立回读 GET /api/customer-vip/crm-state ◀ {syncedLevel, present}
  │             → 写 agentos.business_state[customer:<code>:crm_synced_level]=回读值（RLS 租户）
  ├─步8──── ActionPostconditionGuard.verify：规则(default 模板派生当前客户键, expected=VIP)
  │          → BusinessStateReader 回读 → VERIFIED / MISMATCH(+ActionCompensator: RevertChangeLevel)
  │          → NOT_CONFIGURED 时 finish=VERIFICATION_NOT_CONFIGURED（绝不算通过）
  └─步9──── JdbcDigitalEmployeeTaskStore.checkpoint(status, step) → COMPLETED/VERIFICATION_FAILED/...
PostgreSQL agentos: digital_employee_task / business_state / action_postcondition / action_compensation
Ontology H2(内存): ProductionOntologyStore 客户实例 + CrmSyncStub ConcurrentHashMap
Wiki H2(文件):     RawSource 摄入记录；context 接口按本次提交的 documents 解析（无状态加载）
```

## 5. 四分支原始结果（节选，脚本输出 ALL_PASS=True，EXIT=0）

```text
b1 REJECTED_INSUFFICIENT knowledge=['vip-eligibility-rules'] resumed=False
b2_wait  step5=WAITING_APPROVAL
b2_done COMPLETED knowledge=['vip-eligibility-rules'] step7_crm_readback=VIP step8=VERIFIED action={status:SUCCEEDED,crmSyncedLevel:VIP}
CRM_STATE STRICTB2768181 {present:true, syncedLevel:VIP}
b3_resume COMPLETED step6_7_action={status:RESUMED_FROM_CHECKPOINT} step7=VIP step8=VERIFIED resumed=True
b4 VERIFICATION_FAILED knowledge=['vip-eligibility-rules'] step5=NOT_REQUIRED step7_crm_readback=STANDARD step8=MISMATCH
   action={status:SUCCEEDED, crmSyncedLevel:STANDARD}   ← 动作成功但下游写偏，独立回读抓获
CRM_STATE STRICTB4768181 {present:true, syncedLevel:STANDARD}
PASS b1 rejected / b1 knowledge non-empty / b2 waiting / b2 completed verified
PASS b2 crm readback VIP / b3 resumed / b4 mismatch failed / b4 readback STANDARD
ALL_PASS True
```

## 6. 官方 Playwright（系统 Chrome）

```text
$ npx playwright test        （agentos-studio-web，playwright.config.ts use.channel='chrome'）
Running 1 test using 1 worker
  ok 1 e2e\studio.spec.ts:8:1 › 登录→评估实验室运行→灰度路由→集成连通性全流 (19.7s)
  1 passed (28.1s)   PW_EXIT=0
截图：test-results/eval-lab.png / routing.png / integration-hub.png
```

## 7. 变更影响与诚实边界

- 影响类：`C001ActionExecutor`（新增 default 方法，向后兼容）、`HttpC001ActionExecutor`、
  `DigitalEmployeeRuntime`（步6-7 改独立回读；续跑分支同样独立回读）、
  `CustomerVipProductionService`（仅新增 `simulate_crm_desync` 分支，默认 false 不改既有行为）、
  `DigitalEmployeeRuntimeTest`（桩改为独立 CRM 状态）。
- 向后兼容：接口新增均为 `default` 方法，旧实现/旧桩不改也能编译；Ontology 新参数缺省 false。
- 边界：CRM 仍为 Ontology 进程内 `CrmSyncStub`（内存 Map），下一次 Ontology 重启即清空；
  接入真实 CRM 连接器时只需替换该桩的读写实现，`readCrmSyncedLevel` 契约不变。
  Wiki `context` 接口按请求体 documents 无状态解析，`bundles` 摄入落 H2 RawSource（SHA-256 幂等）。
- Seata 说明：本链为编排级最终一致（检查点 + 幂等键 + 后置校验 + 补偿记录），
  非 `@GlobalTransactional` 强一致；`ChangeLevel` 幂等键防重，补偿动作为 `RevertChangeLevel`，
  失败时任务停在 `VERIFICATION_FAILED` 并落 `action_compensation` 供人工介入，未自动无限重试。
