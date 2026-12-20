# Proposal · FDE 统一工作台

## What & Why

AgentOS 的前端目前是四个平铺面板（语义上下文、MCP、Action、Release Center），没有工作区概念。评估报告定义的 FDE 八大工作区（Ontology Studio、Integration Hub、Agent Studio、Action Studio、Evaluation Lab、Governance Center、Release Center、Observability）中，只有零散能力被挂上来，且找不到任何一个工作区的边界。

后果是可判定的：使用者不知道「我现在在哪个工作区、这里能做什么」，新增页面只能继续往平铺菜单里塞，工作区之间也无法表达分组与依赖。

本次要把前端收拢为一个统一工作台：八个工作区作为一等导航单元，每个工作区页面只展示**后端真实支持**的能力；后端尚未提供的能力必须显式标注为不可用，而不是用假数据填充界面。

## Non-goals

- 不为缺后端的两个工作区（Integration Hub、Evaluation Lab）伪造数据或本地 mock。
- 不做工作区之间的权限控制（属于 IdP 阶段）。
- 不改动后端既有端点契约。
- 不做视觉主题定制。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-studio-web/src/workbench/` | 新增工作区注册表与工作台外壳 |
| `agentos-studio-web/src/pages/` | 新增 Agent Studio、Governance Center、Observability 页面；Integration Hub、Evaluation Lab 显示不可用原因 |
| `agentos-studio-web/src/api/` | 新增 A2A 卡片、审计检索、健康检查的调用与类型 |
| `agentos-studio-web/src/App.tsx` | 改为渲染工作台外壳 |

## 影响

- 向后兼容：纯前端重构，既有页面组件被复用而非重写；后端无改动。
- 可发现性：八个工作区在同一处可见，未接入的明确说明原因。
