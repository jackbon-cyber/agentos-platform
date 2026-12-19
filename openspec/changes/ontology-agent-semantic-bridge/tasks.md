# 任务拆解 · Ontology↔Agent 语义桥

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4 ─► T5 ─► T6 ─► T7
                    └────► T8 ─► T9
```

## 1. 工程骨架与依赖

- [ ] 1.1 创建 Maven 聚合工程（bom / spi / ontology-bridge / agent-bridge / app / e2e），Java 21，引入 `ontology-platform` 与 `agent-platform` 依赖
- [ ] 1.2 配置统一依赖版本与编译参数；`mvn -q verify` 在空工程上通过
- [ ] 1.3 添加 `.gitignore`、`README.md` 骨架

## 2. SPI 契约

- [ ] 2.1 定义 `AgentOsErrorCode` 枚举（含全部错误码与消息模板），单元测试覆盖每个枚举值都有非空消息
- [ ] 2.2 定义 `BridgeContextRequest` / `BridgeContextResponse` / `BridgeMcpRequest` / `BridgeMcpResponse` / `BridgeActionRequest` / `BridgeActionResponse` DTO，单元测试覆盖必填校验

## 3. 本体上下文适配

- [ ] 3.1 `OntologyContextAdapter`：把 `BridgeContextRequest` 转成 `ContextRequest` 并调用 `ContextPipeline`，再映射为 `BridgeContextResponse`；测试覆盖正常、task 为空、workspace 为空
- [ ] 3.2 验证返回值不包含未过滤对象（对照 `ContextPackage#objects` 与权限过滤行为）

## 4. MCP 适配

- [ ] 4.1 `OntologyMcpAdapter`：包装 `McpServer#call`，映射 `McpResult` 到 `BridgeMcpResponse`；测试覆盖已注册工具与未知工具
- [ ] 4.2 工具名必须来自 `McpServer.STANDARD_TOOLS`，加一条断言测试防止硬编码漂移

## 5. Action 校验链

- [ ] 5.1 `AuthorizationChecker` 接口 + 默认 RBAC 实现，测试覆盖授权/拒绝
- [ ] 5.2 `PreconditionChecker` 接口 + 实现，测试覆盖满足/不满足
- [ ] 5.3 `IdempotencyStore`（PostgreSQL 实现 + 内存测试替身），唯一约束 `(tenant_id, idempotency_key)`；测试覆盖首次成功、重复冲突、并发冲突
- [ ] 5.5 `ActionValidationChain` 按顺序组合四类校验，任一失败短路；测试覆盖每条失败路径与全通过路径
- [ ] 5.6 `OntologyActionAdapter`：校验通过后调用 `ActionEngine#execute`；测试覆盖副作用只发生一次

## 6. 数据访问

- [ ] 6.1 Flyway 迁移：`idempotency_record` 表（tenant_id、idempotency_key、action_id、created_at、唯一约束、RLS 策略）
- [ ] 6.2 JDBC Repository，所有 SQL 显式带 `tenant_id`；测试断言跨租户不可见

## 7. REST 入口

- [ ] 7.1 `BridgeController`：三个端点，参数校验失败返回 400 + 错误码
- [ ] 7.2 全局异常处理器：把领域异常映射到 §5 的错误码与状态码
- [ ] 7.3 Spring 配置类：装配 Adapter、校验链、Repository

## 8. 后端端到端测试

- [ ] 8.1 测试基座：Docker PostgreSQL + pgvector，启动应用，准备测试数据
- [ ] 8.2 context 端点：正常、task 为空、workspace 为空、跨租户
- [ ] 8.3 mcp 端点：已注册工具、未知工具
- [ ] 8.4 action 端点：成功、幂等冲突、前置条件失败、未授权
- [ ] 8.5 所有 IT 通过且无 flaky（重复运行两次）

## 9. 前端控制台

- [ ] 9.1 Vite + React + AntD 工程骨架，API 客户端（带错误码解析）
- [ ] 9.2 上下文页：提交任务、展示对象/规则/证据/阶段
- [ ] 9.3 MCP 页：选择工具、填写参数、展示结果与错误
- [ ] 9.4 Action 页：提交 Action、展示校验结果（成功/失败原因）
- [ ] 9.5 Vitest 组件测试覆盖成功与失败渲染

## 10. 前后端联调

- [ ] 10.1 Playwright 工程配置，启动后端 + 前端
- [ ] 10.2 E2E：上下文提交成功路径，断言页面出现对象与证据
- [ ] 10.3 E2E：Action 失败路径，断言页面显示失败原因且不显示成功
- [ ] 10.4 全部 Playwright 用例通过，保存截图/trace

## 11. 文档与交付

- [ ] 11.1 README（项目定位、快速开始）
- [ ] 11.2 USER_GUIDE（用户操作手册）
- [ ] 11.3 ARCHITECTURE / MODULES（模块与分层）
- [ ] 11.4 DEPLOYMENT（本地与 Docker 部署）
- [ ] 11.5 TESTING（测试策略与如何运行）
- [ ] 11.6 RUNBOOK（常见故障与回滚）
- [ ] 11.7 规格文档与 ADR 同步
- [ ] 11.8 全量门禁通过后提交并推送 GitHub
