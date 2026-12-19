# 施工单：多实例共享登录会话（shared-session-store）

日期：2026-12-19
对应 OpenSpec 变更：`openspec/changes/shared-session-store/`

## 前置

- JDK 21：`F:\tools\jdk21\jdk-21.0.13+9`
- PostgreSQL：`localhost:55432`，库 `agentos`，角色 `agentos_app` / `agentos_app`
- 迁移已应用（本变更新增 `V2__session.sql`）

## 文件清单

### 新增

| 文件 | 内容 |
|---|---|
| `agentos-app/src/main/java/.../app/session/SessionStore.java` | 端口：`save` / `find` / `revoke` / `revokeAllForUser` / `isRevoked` |
| `agentos-app/src/main/java/.../app/session/LoginSession.java` | 会话记录（token、userId、workspaceId、role、provider、tenantId、expiresAt） |
| `agentos-app/src/main/java/.../app/session/InMemorySessionStore.java` | 仅测试用 |
| `agentos-app/src/main/java/.../app/session/JdbcSessionStore.java` | PostgreSQL 实现 |
| `agentos-app/src/main/resources/db/migration/V2__session.sql` | `agentos.session`、`agentos.session_revocation` |
| `agentos-app/src/test/java/.../app/session/InMemorySessionStoreTest.java` | 端口行为 |
| `agentos-app/src/test/java/.../app/session/JdbcSessionStoreTest.java` | 真实数据库行为 |
| `agentos-app/src/test/java/.../app/e2e/MultiInstanceSessionSharingTest.java` | 双实例共享 |

### 修改

| 文件 | 变化 |
|---|---|
| `.../app/security/SessionTenantFilter.java` | 依赖 `SessionStore` 而非 `Map` |
| `.../app/web/AuthController.java` | 登录写库、登出撤销 |
| `.../app/config/SecurityConfiguration.java` | 装配端口；数据库为默认 |
| `.../app/web/BridgeControllerTest.java` | 用内存实现 |
| `.../app/e2e/BridgeEndToEndTest.java` | 用内存实现或数据库 |
| `docs/*.md` | 同步说明 |

## 步骤

### S1 端口与内存实现（TDD）

1. 写 `InMemorySessionStoreTest`：保存后可读；过期不可读；撤销后不可读；按用户撤销。
2. 运行 → 失败（类不存在）。
3. 实现 `SessionStore`、`LoginSession`、`InMemorySessionStore`。
4. 运行 → 通过。

### S2 迁移与 JDBC 实现（TDD）

1. 写迁移 `V2__session.sql`。
2. 写 `JdbcSessionStoreTest`（真实库）：保存/读取/过期删除/撤销/按用户撤销/并发。
3. 运行 → 失败。
4. 实现 `JdbcSessionStore`。
5. 应用迁移并运行 → 通过。

> RLS 注意：登录时还没有租户上下文。会话表**不启用**租户策略，而是靠 token 主键与显式的 tenant_id 列；
> 若强行套用 `app.tenant_id` 策略，会出现「登录成功但下一个请求查不到会话」。
> 这是与 `idempotency_record` 的关键差异，必须在 design 与代码注释中说明。

### S3 接入过滤器与控制器

1. 先改测试（`BridgeControllerTest` 用内存实现），运行 → 失败。
2. 修改 `SessionTenantFilter`、`AuthController`、`SecurityConfiguration`。
3. 运行 → 通过。

### S4 双实例验证

1. 写 `MultiInstanceSessionSharingTest`：用 `SpringApplicationBuilder` 起两个上下文（不同端口、同一数据库）。
2. 断言：A 登录 → B 可用；A 登出 → B 拒绝。
3. 运行 → 必须先失败（若共享未实现，B 会 401）。

### S5 回归

- `mvn verify`
- `npm test`（控制台）
- `npx playwright test`

### S6 文档与审查

- 更新文档，回写 `tasks.md`，双线审查，推送。

## 验收断言

- [ ] A 登录 → B 请求返回 200
- [ ] A 登出 → B 请求返回 401
- [ ] 过期令牌 → 401 且行被删除
- [ ] 请求体自报租户 → 下游收到会话租户
- [ ] 全量测试通过
