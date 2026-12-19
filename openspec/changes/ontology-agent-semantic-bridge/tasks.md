# 任务拆解 · Ontology↔Agent 语义桥

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4 ─► T5 ─► T6 ─► T7
                    └────► T8 ─► T9
```

> 勾选规则：只有「已运行并通过、输出可核查」的项才标 `[x]`。
> 已实现但验证不充分的项保持 `[ ]` 并在行尾注明缺口。

## 1. 工程骨架与依赖

- [x] 1.1 创建 Maven 聚合工程（spi / ontology-bridge / agent-bridge / app），Java 21，引入 `ontology-platform` 与 `agent-platform` 依赖
- [x] 1.2 配置统一依赖版本与编译参数；`mvn -q verify` 通过
- [x] 1.3 添加 `.gitignore`、`README.md` 骨架

## 2. SPI 契约

- [x] 2.1 定义 `AgentOsErrorCode` 枚举（含全部错误码与消息模板），单元测试覆盖每个枚举值都有非空消息
- [x] 2.2 定义 `BridgeContextRequest` / `BridgeContextResponse` / `BridgeMcpRequest` / `BridgeMcpResponse` / `BridgeActionRequest` / `BridgeActionResponse` DTO，单元测试覆盖必填校验

## 3. 本体上下文适配

- [x] 3.1 `OntologyContextAdapter`：把 `BridgeContextRequest` 转成 `ContextRequest` 并调用 `ContextPipeline`，再映射为 `BridgeContextResponse`；测试覆盖正常、task 为空、workspace 为空
- [x] 3.2 验证返回值不包含未过滤对象（对照 `ContextPackage#objects` 与权限过滤行为）

## 4. MCP 适配

- [x] 4.1 `OntologyMcpAdapter`：包装 `McpServer#call`，映射 `McpResult` 到 `BridgeMcpResponse`；测试覆盖已注册工具与未知工具
- [x] 4.2 工具名必须来自 `McpServer.STANDARD_TOOLS`，加一条断言测试防止硬编码漂移

## 5. Action 校验链

- [x] 5.1 `AuthorizationChecker` 接口 + 默认 RBAC 实现，测试覆盖授权/拒绝
- [x] 5.2 `PreconditionChecker` 接口 + 实现，测试覆盖满足/不满足
- [x] 5.3 `IdempotencyStore`（PostgreSQL 实现 + 内存测试替身），唯一约束 `(tenant_id, idempotency_key)`；测试覆盖首次成功、重复冲突、跨租户不冲突、8 线程并发抢占（有且仅有一个成功）
- [x] 5.5 `ActionValidationChain` 按顺序组合四类校验，任一失败短路；测试覆盖每条失败路径与全通过路径
- [x] 5.6 `OntologyActionAdapter`：校验通过后调用 `ActionEngine#execute`；测试覆盖副作用只发生一次

## 6. 数据访问

- [x] 6.1 迁移脚本：`agentos.idempotency_record` 表（tenant_id、idempotency_key、action_id、created_at、唯一约束、RLS 策略）
  - 说明：使用编号 SQL 脚本而非 Flyway 插件，由部署文档给出应用方式
- [x] 6.2 JDBC Repository（`JdbcIdempotencyStore`），所有 SQL 显式带 `tenant_id`；测试断言跨租户不可见

## 7. REST 入口

- [x] 7.1 `BridgeController`：三个端点，参数校验失败返回 400 + 错误码
- [x] 7.2 全局异常处理器：把领域异常映射到错误码与状态码
- [x] 7.3 Spring 配置类：装配 Adapter、校验链、Repository

## 8. 后端端到端测试

- [x] 8.1 测试基座：PostgreSQL + 启动应用（`@SpringBootTest` + `TestRestTemplate`）
  - 缺口：数据库未由测试自动拉起，需预先运行 PostgreSQL
- [x] 8.2 context 端点：正常、task 为空、workspace 为空
  - 跨租户在 REST 层由 `actionSameKeyDifferentTenantSucceeds` / `actionSameKeySameTenantConflicts` 覆盖
- [x] 8.3 mcp 端点：已注册工具、未知工具
- [x] 8.4 action 端点：成功、幂等冲突、缺幂等键、未授权、跨租户
  - 前置条件失败由 `ActionPreconditionFailureTest` 以替换 `PreconditionChecker` 覆盖（返回 409）
- [x] 8.5 所有 IT 通过且无 flaky（重复运行两次）
  - 多次运行均通过；期间发现并修复了 RLS 测试因固定租户名而偶发失败的问题

## 9. 前端控制台

- [x] 9.1 Vite + React + AntD 工程骨架，API 客户端（带错误码解析）
- [x] 9.2 上下文页：提交任务、展示对象/规则/证据/阶段
- [x] 9.3 MCP 页：填写工具、展示结果与错误
- [x] 9.4 Action 页：提交 Action、展示校验结果（成功/失败原因）
- [x] 9.5 Vitest 组件测试覆盖成功与失败渲染

## 10. 前后端联调

- [x] 10.1 Playwright 工程配置，启动后端 + 前端
- [x] 10.2 E2E：上下文提交成功路径，断言页面出现对象与证据
- [x] 10.3 E2E：Action 失败路径，断言页面显示失败原因且不显示成功
- [x] 10.4 全部 Playwright 用例通过，trace 已保留（含成功运行，可复核）

## 11. 文档与交付

- [x] 11.1 README（项目定位、快速开始）
- [x] 11.2 USER_GUIDE（用户操作手册）
- [x] 11.3 ARCHITECTURE / MODULES（模块与分层）
- [x] 11.4 DEPLOYMENT（本地与 Docker 部署）
- [x] 11.5 TESTING（测试策略与如何运行）
- [x] 11.6 RUNBOOK（常见故障与回滚）
- [x] 11.7 规格文档与 ADR 同步
- [x] 11.8 全量门禁通过后提交并推送 GitHub
  - 已推送至 https://github.com/jackbon-cyber/agentos-platform （main，私有）
