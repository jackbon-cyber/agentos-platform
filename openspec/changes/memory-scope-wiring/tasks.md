# Tasks · 记忆作用域装配

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4
```

## 1. 作用域解析

- [x] 1.1 `TenantScopeResolver implements ScopeResolver`
- [x] 1.2 租户来自 `TenantContext.requireCurrent()`，忽略客户端自报
- [x] 1.3 所有者键去空白归一化；空白失败
- [x] 1.4 单元测试：有租户；请求头伪造租户被忽略；无上下文失败；归一化；空值失败；跨租户不相等

## 2. 能力装配

- [x] 2.1 `MemoryCapabilityConfiguration`，`@ConditionalOnProperty(agentos.memory.enabled)`
- [x] 2.2 注册 `ScopeResolver` 与四类记忆能力
- [x] 2.3 `agentos.memory.*` 参数：top-k、half-life-hours、min-weight、max-messages
- [x] 2.4 参数校验：topK > 0，minWeight 在 [0,1]

## 3. 装配测试

- [x] 3.1 默认关闭：上下文中无记忆能力 Bean
- [x] 3.2 启用：四类能力与解析器齐全
- [x] 3.3 非法参数：启动失败并指明参数

## 4. 隔离与回归

- [x] 4.1 端到端：同一所有者在两个租户下的作用域不相等
- [x] 4.2 全量后端测试通过
- [x] 4.3 文档（MODULES）同步并推送
