# Tasks · FDE 统一工作台

## 依赖关系

```
T1 ─► T2 ─┬─► T3
          ├─► T4
          └─► T5
T1 ─► T6
```

## 1. 外壳

- [x] 1.1 `workspace-registry.tsx`：八个工作区定义（含可用性与不可用原因）
- [x] 1.2 `Workbench.tsx`：导航 + 内容区，切换工作区
- [x] 1.3 `WorkbenchHeader.tsx`：当前用户、Workspace、后端健康状态

## 2. API

- [x] 2.1 `listAgentCards()` 与 `AgentCard` 类型
- [x] 2.2 `searchAuditEvents()` 与 `AuditEvent` 类型（`action` 收敛为 `AuditAction` 联合类型）
- [x] 2.3 `fetchHealth()` 与健康状态类型
- [x] 2.4 `validateUiSurface()`（复用 `SurfaceRenderer` 的 `Surface` 类型，不重复声明契约）

## 3. 工作区页面

- [x] 3.1 Agent Studio：卡片列表、技能清单（展开行）
- [x] 3.2 Governance Center：审计检索（按目标过滤）
- [x] 3.3 Observability：健康状态 + 最近事件（不可达时明确显示「不可达」而非空白）
- [x] 3.4 Integration Hub / Evaluation Lab：不可用说明（含原因与后续所需端点）

## 4. 复用与改造

- [x] 4.1 Ontology Studio：语义上下文（`ContextPage`）+ MCP 工具（`McpPage`）+ 本体发布（`ReleasePage`）
  - 与提案的偏差：不只是复用 `ReleasePage`。若只做发布，`ContextPage` 与 `McpPage` 将不再可达，
    而它们正是本体工作区最核心的入口；因此改为三者的组合页面。
- [x] 4.2 Action Studio 复用 `ActionPage` 与 `SurfaceRenderer`
- [x] 4.3 Release Center 复用 `ReleasePage`
- [x] 4.4 `App.tsx` 改为渲染 `Workbench`；`LoginPage` 回调携带身份，页头据此显示用户与 Workspace

## 5. 验证

- [x] 5.1 前端单元测试：注册表、外壳切换、各页面成功/失败
- [x] 5.2 `npx vitest run`：11 个文件 / 34 项全部通过
- [x] 5.3 Playwright：登录 → 遍历八个工作区 → Release Center 真实发布/回滚（全套 8 项通过）
- [x] 5.4 更新 USER_GUIDE、ARCHITECTURE、TESTING

## 6. 验证中发现并修复的既有缺陷

- [x] 6.1 `AgentSkillRepositoryTest` 的清理语句在 RLS 启用后静默删除 0 行，
  残留数据导致下一轮主键冲突。修复为在同一连接上先 `SET app.tenant_id` 再删除。
- [x] 6.2 缺少 `vite-env.d.ts`，`tsc` 因 `import.meta.env` 未声明而从未通过。已补标准声明文件。
