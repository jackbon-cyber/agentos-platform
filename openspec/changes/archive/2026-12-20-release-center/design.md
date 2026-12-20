# Design · 制品发布中心

## 模块位置

```
agentos-platform
├── agentos-spi              新增发布相关 DTO（纯新增）
├── agentos-release-center   新建模块：领域模型 + 发布服务 + 存储端口
├── agentos-app              迁移 V5__release.sql、ReleaseController、Jdbc 实现装配
└── agentos-studio-web       工作台外壳 + Release Center 页面
```

依赖仍只向内：`app → release-center → spi`，`app → bridge → spi`。

## 领域模型

| 类型 | 职责 |
|---|---|
| `ArtifactKind` | 制品类型枚举：`ONTOLOGY`、`AGENT`、`ACTION`、`POLICY` |
| `ReleaseEnvironment` | 环境枚举：`DEV`、`STAGING`、`PRODUCTION` |
| `ArtifactVersion` | 不可变版本记录：制品标识、类型、版本号、内容引用、说明、创建时间 |
| `ReleaseRecord` | 一次发布：制品、版本、环境、灰度比例、操作者、时间、是否为回滚 |
| `ReleaseService` | 登记版本、发布、回滚、查询；校验并写审计 |
| `ReleaseRepository` | 存储端口（接口），由 `JdbcReleaseRepository` 实现 |

## 数据库设计

```sql
CREATE TABLE agentos.artifact_version (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  artifact_id VARCHAR(128) NOT NULL,
  artifact_kind VARCHAR(32) NOT NULL,
  version VARCHAR(64) NOT NULL,
  content_ref VARCHAR(512) NOT NULL,
  description TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT artifact_version_uk UNIQUE (tenant_id, artifact_id, version)
);

CREATE TABLE agentos.release_record (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  artifact_id VARCHAR(128) NOT NULL,
  version VARCHAR(64) NOT NULL,
  environment VARCHAR(32) NOT NULL,
  canary_percent INT NOT NULL,
  operator VARCHAR(128) NOT NULL,
  rollback BOOLEAN NOT NULL DEFAULT false,
  released_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

**为什么不用唯一约束保证“一个环境一个生效版本”**：因为历史记录必须保留（同一环境会有多条记录）。生效版本由“该环境最新一条记录”定义，并在发布时用 `SELECT ... FOR UPDATE` 锁定该制品的环境行，保证并发发布只有一个成功。这与 `idempotency_record` 用唯一约束的思路一致：并发正确性交给数据库，不交给应用层的先查后写。

## 校验顺序

```
认证（会话）
→ 参数校验（灰度 0–100、版本存在、环境合法）
→ 制品归属当前租户
→ 事务内加锁并写入发布记录
→ 提交后写审计
```

回滚是特殊的发布：查询该环境倒数第二条记录，写入一条 `rollback = true` 的新记录指向它。

## 错误处理

| 场景 | 错误码 | HTTP |
|---|---|---|
| 版本不存在 | `RELEASE_VERSION_NOT_FOUND` | 404 |
| 重复版本 | `RELEASE_VERSION_CONFLICT` | 409 |
| 并发发布冲突 | `RELEASE_CONFLICT` | 409 |
| 无历史可回滚 | `RELEASE_NOTHING_TO_ROLLBACK` | 409 |
| 灰度比例非法 | `INVALID_REQUEST` | 400 |
| 未认证 | `UNAUTHORIZED` | 401 |

## 测试策略

- 模块单测：`ReleaseService` 的发布、替换、回滚、非法比例、并发冲突（用可注入的假仓库）。
- 存储集成测试：真实 PostgreSQL，含跨租户不可见、无租户上下文返回空。
- REST 测试：未认证 401、发布 200、非法参数 400、版本不存在 404。
- Playwright：登录 → 打开工作台 → 发布 → 看到生效版本 → 回滚 → 看到恢复。
