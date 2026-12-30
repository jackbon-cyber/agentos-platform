# Proposal · 多实例共享登录会话

## What & Why

当前登录会话保存在进程内的 `ConcurrentHashMap` 中（`SecurityConfiguration#sessionByToken`），且 `SsoService` 自身也持有内存状态（已登出令牌、已停用账号）。只要部署超过一个副本，就会出现三个问题：

1. 在实例 A 登录后，请求若被路由到实例 B，直接返回 401。
2. 实例重启后所有会话丢失，用户被迫重新登录。
3. **最隐蔽**：在实例 A 登出或停用账号后，实例 B 仍然放行该令牌，登出等于没生效。

目标是把会话与登出状态放到共享存储（PostgreSQL），使任意实例都能看到一致的状态。

## Non-goals

- 不引入 Redis 或任何新的基础设施。
- 不改变登录协议与错误码语义（仍是 `X-AgentOS-Session` 头 + `UNAUTHORIZED`）。
- 不做刷新令牌、记住我、多设备管理。
- 不做会话的细粒度权限（RBAC 仍由上游 `AuthorizationEngine` 负责）。
- 不缓存到本地内存（若将来需要，可加在 `SessionStore` 调用处而不改存储）。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-app` | 新增 `SessionStore` 端口与两个实现（JDBC、内存） |
| `agentos-app` | 新增迁移：`agentos.session`、`agentos.session_revocation` |
| `agentos-app` | `SessionTenantFilter`、`AuthController`、`SecurityConfiguration` 改为依赖端口 |
| `agentos-app` | 登出与停用状态持久化，`SsoService` 的内存状态不再作为唯一来源 |
| `docs` | 更新部署与运行手册 |

## 影响

- 向后兼容：对外 API 形状不变；请求头与错误码不变。
- 调用方需配合：无。
- 旧代码能否共存：能。内存实现保留给单元测试。
