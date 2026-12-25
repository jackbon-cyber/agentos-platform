# AgentOS Platform

**AgentOS 控制与编排平面**：本体-智能体语义桥接、MCP 暴露、动作校验。

AgentOS 的**控制面与编排面**：在 [`ontology-platform`](https://github.com/jackbon-cyber/ontology-platform)（业务语义）与 [`agent-platform`](https://github.com/jackbon-cyber/agent-platform)（智能体底座）之上做集成，不复制它们的源码。

> 本仓库不是一个「更复杂的 Agent 框架」，也不是智能体底座本身。它承载的是两个平台之间的通道，以及 AgentOS 层面的新能力（编排、互操作、交互、治理）。

## 当前状态

| 能力 | 状态 |
|---|---|
| Ontology ↔ Agent 语义桥（上下文 / MCP / Action 校验） | ✅ 已实现并验证 |
| 幂等与租户隔离持久化 | ✅ 已实现并验证 |
| 控制台（语义上下文 / MCP / Action） | ✅ 已实现并验证 |
| 多实例会话共享 | ✅ 已实现并验证 |
| A2A / Agent Card | ✅ 已实现并验证 |
| A2UI 交互运行时 | ✅ 已实现并验证 |
| Memory 架构与作用域接线 | ✅ 已实现并验证 |
| Reflection 与 Skill Evolution | ✅ 已实现并验证（Skill 仓库 / 策展 / 使用追踪） |
| 运营治理体系（审计轨迹） | ✅ 已实现并验证 |
| AI Infra（GPU/NPU、微调、推理服务） | ➖ 不在本项目范围（由外部推理服务提供，通过标准模型接口接入） |

## 模块

```
agentos-platform
├── agentos-spi                  跨平台契约：错误码、DTO、校验
├── agentos-release-center       制品发布中心：版本、环境发布、灰度、回滚
├── agentos-ontology-bridge      本体能力适配：上下文、MCP、Action 校验链
├── agentos-agent-bridge         智能体能力适配
├── agentos-app                  REST 入口与装配
├── agentos-studio-web           控制台（React + Vite + Ant Design）
└── agentos-e2e                  前后端联调（Playwright）
```

分层依赖只向内：`app → release-center → spi`；`app → bridge → spi`；`bridge → 上游平台`。

## 前置条件

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 工程以 `release 21` 编译 |
| Maven | 3.9+ | |
| Node.js | 20+ | 控制台与联调 |
| Docker Desktop | 4.x | 运行 PostgreSQL |
| PostgreSQL | 16 | 与上游共用实例即可 |

上游构件必须先在本地 Maven 仓库可用：

```powershell
# 在各自仓库根目录
mvn -DskipTests install
```

## 快速开始

### 1. 启动数据库

复用已有 PostgreSQL（示例为 Docker 容器）：

```powershell
docker run -d --name agentos-postgres -p 55432:5432 `
  -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=agentos `
  pgvector/pgvector:pg16
```

### 2. 建库并应用迁移

```powershell
docker exec agentos-postgres psql -U postgres -c "CREATE DATABASE agentos;"
Get-Content .\agentos-app\src\main\resources\db\migration\V1__agentos_schema.sql |
  docker exec -i agentos-postgres psql -U postgres -d agentos -v ON_ERROR_STOP=1
```

### 3. 启动后端

```powershell
.\scripts\start-backend.ps1
```

默认端口 `8082`。健康检查：

```powershell
curl http://localhost:8082/api/agentos/health
```

### 4. 启动控制台

```powershell
cd agentos-studio-web
npm install
npm run dev
```

打开 http://localhost:5174 。

## API

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/agentos/health` | 健康探针 |
| POST | `/api/agentos/bridge/context` | 构建语义子图上下文 |
| POST | `/api/agentos/bridge/mcp` | 调用本体 MCP 工具 |
| POST | `/api/agentos/bridge/action` | 校验并执行 Action |
| GET | `/api/agentos/action-governance/approvals` | 待审审批单列表（含跨重启的待审单，远端账本同步重建） |
| POST | `/api/agentos/action-governance/approvals/{approvalId}/execute` | 批准并执行（先同步远端结论，再执行与后置校验；未批准返回 409） |
| POST | `/api/agentos/action-governance/approvals/{approvalId}/reject` | 拒绝待审单（只改审批状态，不产生执行副作用） |

审批端点的租户与审批人取自已认证会话，不采信请求体自报值；`PENDING_APPROVAL` 响应含 `approval_id`。

示例：

```powershell
curl -X POST http://localhost:8082/api/agentos/bridge/context `
  -H "Content-Type: application/json" `
  -d '{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"查询高风险客户订单\",\"parameters\":{}}'
```

### 错误码

| 错误码 | HTTP | 含义 |
|---|---|---|
| `TASK_REQUIRED` | 400 | 任务描述为空 |
| `WORKSPACE_REQUIRED` | 400 | Workspace 为空 |
| `INVALID_REQUEST` | 400 | 请求参数非法 |
| `UNKNOWN_MCP_TOOL` | 400 | 未知 MCP 工具 |
| `UNAUTHORIZED` | 403 | 无权执行 |
| `PRECONDITION_FAILED` | 409 | 前置条件不满足 |
| `IDEMPOTENCY_CONFLICT` | 409 | 幂等键重复 |
| `RULE_VIOLATED` | 422 | 业务规则拒绝 |
| `UPSTREAM_FAILURE` | 502 | 上游失败 |
| `APPROVAL_NOT_FOUND` | 404 | 审批单不存在 |
| `APPROVAL_NOT_APPROVED` | 409 | 审批单未批准，拒绝执行 |

## 测试

```powershell
# 后端：单元 + 端到端（需 PostgreSQL）
$env:JAVA_HOME="F:\tools\jdk21\jdk-21.0.13+9"
mvn verify

# 前端单元测试
cd agentos-studio-web
npm test

# 前后端联调
cd agentos-e2e
npm install
npx playwright test
```

三类测试都必须通过，缺一不算完成。

## 文档

| 文档 | 内容 |
|---|---|
| [docs/POSITIONING.md](docs/POSITIONING.md) | 定位、三层分工、能否作为智能体底座 |
| [docs/FDE_PLATFORM_ASSESSMENT.md](docs/FDE_PLATFORM_ASSESSMENT.md) | 对 Ontology + Runtime + Action + FDE 工作台架构的落地可行性评估 |
| [docs/FDE_LANDING_ASSESSMENT.md](docs/FDE_LANDING_ASSESSMENT.md) | 前后端能力缺口与企业真实落地决策评估报告 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 架构、分层与关键决策 |
| [docs/MODULES.md](docs/MODULES.md) | 模块职责 |
| [docs/USER_GUIDE.md](docs/USER_GUIDE.md) | 控制台操作手册 |
| [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) | 部署与配置 |
| [docs/TESTING.md](docs/TESTING.md) | 测试策略 |
| [docs/RUNBOOK.md](docs/RUNBOOK.md) | 故障处置与回滚 |
| [GLOSSARY.md](GLOSSARY.md) | 术语表 |
| [docs/adr/](docs/adr/) | 架构决策记录 |
| [openspec/](openspec/) | 规格驱动流程产物 |

## 开发流程

所有新能力都走 OpenSpec 流程：`openspec/changes/<change>/` 下的 proposal / specs / design / tasks，验证通过后归档至 `openspec/specs/`。

## 许可

见 [LICENSE](LICENSE)。
