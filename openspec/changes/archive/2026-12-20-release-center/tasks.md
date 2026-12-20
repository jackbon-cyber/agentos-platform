# Tasks · 制品发布中心

## 依赖关系

```
T1 ─► T2 ─► T3 ─┬─► T4 ─► T5
                └─► T6
```

## 1. 契约与模块

- [x] 1.1 `agentos-spi`：`ArtifactKind`、`ReleaseEnvironment`、`ArtifactVersion`、`ReleaseRecord`、`ReleaseRequest`、`ReleaseRollbackRequest` DTO
- [x] 1.2 新建 Maven 模块 `agentos-release-center`，加入父 POM
- [x] 1.3 `ReleaseRepository` 端口 + `ReleaseService`（登记、发布、回滚、查询）
- [x] 1.4 单元测试：发布、替换旧版本、灰度比例、回滚、无历史回滚、非法比例、并发冲突

## 2. 持久化

- [x] 2.1 `V5__release.sql`：两张表 + RLS + 只授予必要权限
- [x] 2.2 `JdbcReleaseRepository`：事务内 `FOR UPDATE`、`set_config('app.tenant_id', ?, true)`
- [x] 2.3 集成测试：真实 PostgreSQL，跨租户不可见、无租户上下文返回空

## 3. REST

- [x] 3.1 `ReleaseController`：制品版本登记、发布、回滚、生效版本查询、历史查询
- [x] 3.2 `GlobalExceptionHandler` 增加发布错误码映射
- [x] 3.3 REST 测试：未认证 401、发布 200、非法参数 400、版本不存在 404
- [x] 3.4 发布与回滚写入审计事件

## 4. 前端

- [x] 4.1 工作台外壳（可扩展的导航 + 已挂载页面）
- [x] 4.2 Release Center 页面：版本列表、发布表单、历史与回滚
- [x] 4.3 前端单元测试

## 5. 验证与文档

- [x] 5.1 后端 `mvn verify` 全绿
- [x] 5.2 前端 `npm test` 全绿
- [x] 5.3 Playwright：登录 → 发布 → 生效 → 回滚 → 恢复
- [x] 5.4 更新 README、ARCHITECTURE、USER_GUIDE
