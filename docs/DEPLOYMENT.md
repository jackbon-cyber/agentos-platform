# 部署指南

## 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 运行时与编译 |
| PostgreSQL | 16 | 可与上游共用实例 |
| Node.js | 20+ | 仅构建控制台时需要 |

## 配置

后端通过环境变量覆盖 `application.yml`：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `AGENTOS_DB_HOST` | `localhost` | 数据库主机 |
| `AGENTOS_DB_PORT` | `55432` | 数据库端口 |
| `AGENTOS_DB_NAME` | `agentos` | 数据库名 |
| `AGENTOS_DB_USER` | `agentos_app` | 用户名（非超级用户，RLS 才生效） |
| `AGENTOS_DB_PASSWORD` | `agentos_app` | 密码（生产必须由密钥管理注入） |
| `agentos.cors.allowed-origins` | `http://localhost:5174` | 允许的前端来源 |
| `server.port` | `8082` | 服务端口 |
| `agentos.cors.allowed-origins` | `http://localhost:5174` | 允许的前端来源，逗号分隔 |
| `agentos.ontology.model-version` | `ontology-v3` | 本体模型版本 |
> 生产环境不得使用默认密码。密码应来自密钥管理系统或环境注入。

## 数据库准备

```powershell
docker exec agentos-postgres psql -U postgres -c "CREATE DATABASE agentos;"
Get-Content .\agentos-app\src\main\resources\db\migration\V1__agentos_schema.sql |
  docker exec -i agentos-postgres psql -U postgres -d agentos -v ON_ERROR_STOP=1
```

迁移是幂等的（`CREATE ... IF NOT EXISTS`、`DROP POLICY IF EXISTS`），可重复执行。

## 构建

```powershell
$env:JAVA_HOME="F:\tools\jdk21\jdk-21.0.13+9"
mvn -B -DskipTests package
```

产物：`agentos-app/target/agentos-app-0.1.0-SNAPSHOT.jar`（Spring Boot 可执行 jar）。

控制台：

```powershell
cd agentos-studio-web
npm ci
npm run build
```

产物：`agentos-studio-web/dist/`（静态资源）。

## 启动

```powershell
.\scripts\start-backend.ps1 -SkipBuild
```

或直接：

```powershell
& "F:\tools\jdk21\jdk-21.0.13+9\bin\java.exe" -jar agentos-app\target\agentos-app-0.1.0-SNAPSHOT.jar
```

> 必须使用 JDK 21。用 17 启动会抛 `UnsupportedClassVersionError`（class file version 65.0）。

## 就绪检查

```powershell
curl http://localhost:8082/api/agentos/health
# {"status":"UP","component":"agentos-app"}
```

探针必须是这个 GET 端点：`/bridge/*` 只接受 POST，用它们做探针会一直判定未就绪。

## 控制台部署

`dist/` 为纯静态资源，可由任意静态服务器托管。若与后端不同源，必须把该源加入 `agentos.cors.allowed-origins`，否则浏览器会拦截请求（表现为「页面无数据但后端日志正常」）。

## 发布检查清单

- [ ] `mvn verify` 通过
- [ ] `npm test`（控制台）通过
- [ ] `npx playwright test`（联调）通过
- [ ] 数据库迁移已应用
- [ ] `AGENTOS_DB_PASSWORD` 来自密钥管理，而非默认值
- [ ] `agentos.cors.allowed-origins` 只包含实际来源
- [ ] 健康端点返回 `UP`
- [ ] 回滚方案已确认（见 RUNBOOK）

## 回滚

1. 停止新版本进程。
2. 启动上一版本 jar（保留同一个数据库）。
3. 数据库迁移为增量式且向后兼容（只新增 schema、表、索引），旧版本可继续运行。
4. 若需回退迁移，见 `docs/RUNBOOK.md`。
