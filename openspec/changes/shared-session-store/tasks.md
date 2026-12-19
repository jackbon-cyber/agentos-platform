# Tasks · 多实例共享登录会话

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4 ─► T5
                    └────► T6
```

## 1. 端口与契约

- [x] 1.1 定义 `SessionStore` 端口（`save` / `find` / `revoke` / `revokeAllForUser` / `isRevoked`），Javadoc 说明惰性删除与失效语义
- [x] 1.2 单元测试：用内存实现覆盖保存、读取、撤销、按用户撤销、过期不可读

## 2. 数据库实现

- [x] 2.1 迁移脚本：`agentos.session` 与 `agentos.session_revocation`（含索引与 RLS 策略说明）
- [x] 2.2 `JdbcSessionStore`：`find` 时惰性删除过期行；登出写入失效记录并删除会话
- [x] 2.3 数据库测试（真实 PostgreSQL）：保存后可读；过期不可读且被删除；登出后不可读；按用户撤销；并发登录不抛未处理异常

## 3. 接入过滤器与控制器

- [x] 3.1 `SessionTenantFilter` 改为依赖 `SessionStore`
- [x] 3.2 `AuthController` 登录写入存储、登出撤销；停用账号时撤销其全部会话
- [x] 3.3 `SecurityConfiguration` 装配：数据库实现为默认，内存实现仅在测试中使用

## 4. 多实例验证

- [x] 4.1 集成测试：启动两个应用上下文（不同端口、同一数据库）
- [x] 4.2 断言：A 登录 → B 可用；A 登出 → B 拒绝；A 登录 → B 也看不到过期会话
- [x] 4.3 断言：请求体自报租户仍被忽略（回归）

## 5. 联调与回归

- [x] 5.1 既有后端全量测试通过
- [x] 5.2 前端单元测试通过
- [x] 5.3 Playwright 联调通过（登录 → 操作 → 登出）

## 6. 文档与收尾

- [x] 6.1 更新 `ARCHITECTURE.md`、`DEPLOYMENT.md`、`TESTING.md`、`RUNBOOK.md`
- [x] 6.2 双线审查（规范线 + 需求线）并记录结论
- [x] 6.3 推送 GitHub
