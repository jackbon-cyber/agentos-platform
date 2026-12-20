# Design · A2UI 界面描述协议

## 上下文

智能体输出形态会随能力增加而变化，前端若为每种输出手写渲染，就会被后端牵着走。A2UI 用「受限组件描述」解耦二者。

上游 `agent-platform` 无任何 A2UI 契约（已核对全部 jar），故由 AgentOS 定义。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 表达形式 | 任意 HTML / 受限组件枚举 | 受限组件枚举 | 智能体输出属于不可信输入，枚举让前端只需实现白名单 | 任意 HTML 等于把 XSS 交给前端兜底 |
| 未知类型 | 尽力渲染 / 拒绝 | 拒绝 | 「尽力渲染」会让未知内容以不可预期的方式出现在界面上 | 静默跳过会让用户以为没有内容 |
| 校验位置 | 仅前端 / 后端 + 前端 | 后端 + 前端 | 后端是唯一可信的校验点，前端只为体验 | 只在前端校验，非法数据仍会进入其他消费者 |
| 属性模型 | 强类型字段 / 字符串映射 | 字符串映射 + 键名校验 | 组件形态会持续增加，强类型字段每加一种就要改契约 | 完全自由映射会让事件处理器混入 |
| REST 语义 | 非法返回 400 / 200 + valid=false | 200 + valid=false | 这是「校验结果」而非「请求错误」，调用方需要问题列表 | 400 会让调用方拿不到逐条原因 |
| 渲染实现 | 通用渲染器 / 按类型分派 | 按类型分派 | 分派让每种组件的输出可控且可测 | 通用渲染会把组件差异压进一串 if |

## 结构

```
agentos-spi
  a2ui/UiComponentType   // 枚举白名单
  a2ui/UiComponent       // id, type, props
  a2ui/UiSurface         // id, title, components

agentos-agent-bridge
  a2ui/UiSurfaceValidator // 结构 + 白名单 + 无脚本/事件处理器
  a2ui/UiSurfaceRenderer  // 按类型分派为视图描述

agentos-app
  web/UiSurfaceController // POST /api/agentos/ui/surfaces/validate

agentos-studio-web
  components/SurfaceRenderer.tsx
```

## 安全边界

1. 类型是枚举，不是字符串。
2. 属性键不得以 `on` 开头（事件处理器）。
3. 属性值不得含 `<script`、`javascript:`。
4. 前端渲染文本时一律作为文本节点，不使用 `dangerouslySetInnerHTML`。

## 风险

| 风险 | 处置 |
|---|---|
| 白名单过窄导致表达力不足 | 先覆盖文本、表格、选项、状态；扩展时加枚举值，不改结构 |
| 前端与后端白名单不一致 | 前端以后端校验结果为唯一真源，前端只做防御性检查 |
| 属性值中的恶意内容 | 后端校验 + 前端文本节点渲染，双重防护 |

## 验收

- 未知类型、脚本内容、事件处理器属性全部被拒绝。
- REST：合法 200/true、非法 200/false 带问题、未认证 401。
- 前端渲染器对每种白名单类型有测试，且不使用 `dangerouslySetInnerHTML`。
