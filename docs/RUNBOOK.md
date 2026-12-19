# 运行手册（Runbook）

## 症状 → 处置速查

| 症状 | 可能原因 | 排查 | 处置 |
|---|---|---|---|
| 启动即退出，日志含 `UnsupportedClassVersionError` | 用了 JDK 17 启动 | `java -version` | 用 JDK 21 启动（`scripts/start-backend.ps1` 已固定） |
| 启动失败，端口占用 | 8082 被占用 | `Get-NetTCPConnection -LocalPort 8082` | 结束占用进程或改端口 |
| 启动失败，连不上数据库 | PostgreSQL 未运行 / 端口错误 | `docker ps`；`AGENTOS_DB_PORT` | 启动数据库并核对配置 |
| 启动失败，`relation "agentos.idempotency_record" does not exist` | 迁移未应用 | `\dt agentos.*` | 应用 `V1__agentos_schema.sql` |
| `/health` 返回 404 | 部署的是旧版本 | 比较 jar 时间戳 | 重新构建并部署 |
| 页面无数据且无报错 | 跨域被拦截 | 浏览器 Network 面板看 CORS 错误 | 把前端源加入 `agentos.cors.allowed-origins` |
| 接口返回 502 `UPSTREAM_FAILURE` | ontology-platform 不可达 | `curl` 上游地址 | 启动上游或检查网络 |
| Action 返回 409 `IDEMPOTENCY_CONFLICT` | 幂等键重复 | 查 `agentos.idempotency_record` | 换幂等键（若确属新业务） |
| Action 返回 403 `UNAUTHORIZED` | 无租户/无权限 | 请求体 `tenantId` | 补租户或授权 |
| 写入幂等表时报 RLS 相关错误 | 未设置 `app.tenant_id` | 日志中的 SQL 错误 | 确认使用 `JdbcIdempotencyStore`，不要自写 SQL |
| 联调超时「Timed out waiting from config.webServer」 | 探针地址不是 GET 端点 | 检查 `playwright.config.ts` 的 `url` | 必须指向 `/api/agentos/health` |

## 诊断命令

```powershell
# 进程与端口
Get-NetTCPConnection -LocalPort 8082 -ErrorAction SilentlyContinue

# 健康
curl http://localhost:8082/api/agentos/health

# 数据库连通性
docker exec agentos-postgres psql -U postgres -d agentos -c "SELECT 1;"

# 表与策略
docker exec agentos-postgres psql -U postgres -d agentos -c "\dt agentos.*"
docker exec agentos-postgres psql -U postgres -d agentos `
  -c "SELECT polname, pg_get_expr(polqual, polrelid) FROM pg_policy;"

# 幂等记录（排查冲突）
docker exec agentos-postgres psql -U postgres -d agentos `
  -c "SELECT tenant_id, idempotency_key, action_id, created_at FROM agentos.idempotency_record ORDER BY created_at DESC LIMIT 20;"
```

## 常见故障详述

### 1. JDK 版本不匹配

现象：`java.lang.UnsupportedClassVersionError: ... class file version 65.0, this version only recognizes up to 61.0`。

原因：工程以 `release 21` 编译（class 65），PATH 上的 `java` 是 17（支持到 61）。

处置：显式使用 JDK 21。不要通过降低编译版本来「修复」——那会丢弃工程使用的语言特性。

### 2. 跨域导致空白页

现象：页面点击后无数据、无错误提示；后端日志显示请求根本没有到达。

原因：浏览器在预检阶段拦截。前端与后端不同源（5174 vs 8082）。

处置：把实际前端源加入 `agentos.cors.allowed-origins`。不要用通配符 `*` 绕过：Action 端点会改变业务状态，允许任意源等于放弃同源保护。

### 3. 幂等冲突

现象：`409 IDEMPOTENCY_CONFLICT`。

判断：

- 若确实是**同一笔业务**的重复提交 → 这是正确行为，不要清除记录。
- 若是**新业务**误用了旧键 → 前端点「换一个幂等键」。

禁止手工删除 `agentos.idempotency_record` 中的记录：那会让已经产生的副作用失去保护，可能导致重复扣款或重复改单。确需清理必须有业务方确认与审计记录。

### 4. 测试数据库污染

现象：端到端测试偶发失败。

排查：`BridgeEndToEndTest` 使用随机幂等键，理论上不会互相干扰；若失败，先看是否是数据库连接问题而非数据问题。

## 回滚

```powershell
# 1. 停止新版本
Stop-Process -Id <pid>

# 2. 启动上一版本
& "F:\tools\jdk21\jdk-21.0.13+9\bin\java.exe" -jar <上一版本 jar>

# 3. 验证
curl http://localhost:8082/api/agentos/health
```

数据库回滚：当前迁移只做增量（新增 schema、表、索引、策略），旧版本代码可以继续运行，无需回退迁移。若必须回退：

```sql
-- 仅在确认无数据进行中的幂等保护需求时，经业务方确认后执行
DROP TABLE IF EXISTS agentos.idempotency_record;
```

## 升级

1. 备份数据库：`docker exec agentos-postgres pg_dump -U postgres agentos > backup.sql`
2. 部署新 jar。
3. 应用迁移（幂等，可重复执行）。
4. 验证 `/health` 与三套测试。
5. 观察日志中的错误码分布。
