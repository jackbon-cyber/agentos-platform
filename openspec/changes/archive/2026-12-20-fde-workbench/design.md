# Design · FDE 统一工作台

## 结构

```
agentos-studio-web/src/
├── workbench/
│   ├── workspace-registry.tsx   八个工作区的唯一注册表
│   ├── Workbench.tsx           外壳：导航 + 页头 + 内容区
│   └── WorkbenchHeader.tsx     当前用户 / workspace / 健康状态
├── pages/                      每个工作区一个页面组件
└── api/                        端点调用与类型
```

## 为什么用注册表而不是在 App 里写 if

新增工作区只需在注册表里加一项，导航与内容区自动同步。若在外壳里写分支，就会出现「菜单里有、内容区忘了加」或反之的漂移。

```ts
export interface WorkspaceDefinition {
  key: string;
  label: string;
  availability: 'AVAILABLE' | 'UNAVAILABLE';
  unavailableReason?: string;
  render: () => ReactNode;
}
```

## 工作区与后端的对应关系（真实核对自 `agentos-app` 的端点清单）

| 工作区 | 前端可用能力 | 后端端点 |
|---|---|---|
| Ontology Studio | 查询本体版本、发布本体制品 | `/api/agentos/releases/*` |
| Integration Hub | 无 | 无专用端点 → 标注不可用 |
| Agent Studio | 智能体卡片与技能清单 | `/api/agentos/a2a/agents` |
| Action Studio | 执行 Action、UI 表面校验 | `/api/agentos/bridge/action`、`/api/agentos/ui/surfaces/validate` |
| Evaluation Lab | 无 | 无专用端点 → 标注不可用 |
| Governance Center | 审计检索 | `/api/agentos/audit/events` |
| Release Center | 版本、发布、灰度、回滚 | `/api/agentos/releases/*` |
| Observability | 健康状态、最近审计事件 | `/api/agentos/health`、`/api/agentos/audit/events` |

## 为什么不可用的工作区也要显示

藏起来会让人以为工作台只有六个工作区，从而在别处重复造一个半成品。显示并说明原因，才能把「缺什么」变成可决策的信息。

## 测试策略

- `workspace-registry`：八个工作区齐全、key 唯一。
- `Workbench`：切换工作区只渲染对应内容；不可用工作区显示原因且无表格。
- 各页面：成功渲染与失败展示错误码。
