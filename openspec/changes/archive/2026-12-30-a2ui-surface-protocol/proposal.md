# Proposal · A2UI 界面描述协议

## What & Why

智能体返回的结果目前只有文本或 JSON，前端必须为每种结果手写渲染逻辑。当智能体新增一种输出（例如一张对比表、一组待确认选项）时，前端不改就不能展示。

A2UI 的目标是让智能体**用一组受限的界面组件描述结果**，前端只需实现一次渲染器。关键取舍是：**描述是数据，不是代码**——前端绝不执行智能体给的任意脚本。

上游 `agent-platform` 没有任何 A2UI 相关契约（已核对全部 jar），因此这一层由 AgentOS 定义。

## Non-goals

- 不实现通用前端框架或任意 HTML 注入。
- 不允许组件携带可执行脚本、样式或事件处理代码。
- 不做实时协作编辑或双向数据绑定。
- 不替换现有 REST 响应；A2UI 是额外的可选表达形式。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-spi` | 新增 `UiSurface`、`UiComponent`、`UiComponentType` 契约 |
| `agentos-agent-bridge` | 新增 `UiSurfaceRenderer`（把表面渲染为受限的结构化视图）与 `UiSurfaceValidator` |
| `agentos-app` | 新增 `POST /api/agentos/ui/surfaces/validate` |
| `agentos-studio-web` | 新增 `SurfaceRenderer` 组件（按类型白名单渲染） |
| 测试 | 契约、校验、渲染、REST、前端组件 |

## 影响

- 向后兼容：全部为新增。
- 安全边界：组件类型是**枚举白名单**，未知类型一律拒绝，不做「尽力渲染」。
