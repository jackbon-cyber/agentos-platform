# 施工计划 · ontology-agent-semantic-bridge

- 变更：`ontology-agent-semantic-bridge`
- 计划日期：2026-12-19
- 上游依赖（本地仓库 `F:\tools\maven-repo`）：
  - `com.example.border:ontology-platform:0.1.0-SNAPSHOT`
  - `io.github.itaudio.agentplatform:agent-platform-parent:0.1.0-SNAPSHOT`
- JDK：21（`F:\tools\jdk21\jdk-21.0.13+9`）

## 约定

- 根包：`com.example.border.agentos`
- 测试框架：JUnit 5 + AssertJ；IT 用 Spring Boot Test；前端 Vitest + Playwright
- 每个任务：先写失败测试，再实现，再审查

---

## Task 1 · 工程骨架

**Openspec:** 1.1 1.2 1.3

**Files（新建）**

- `pom.xml`（聚合）
- `agentos-bom/pom.xml`
- `agentos-spi/pom.xml`
- `agentos-ontology-bridge/pom.xml`
- `agentos-agent-bridge/pom.xml`
- `agentos-app/pom.xml`
- `agentos-e2e/pom.xml`
- `.gitignore`

**做法**

- `properties`: `java.version=21`、`maven.compiler.release=21`、`spring-boot.version`、`ontology.version=0.1.0-SNAPSHOT`、`agentplatform.version=0.1.0-SNAPSHOT`
- `agentos-bom` 用 `dependencyManagement` 统一版本
- `agentos-spi` 不依赖上游
- `agentos-ontology-bridge` 依赖 `platform-agent`、`platform-context`、`platform-action`
- `agentos-agent-bridge` 依赖 `agent-platform-spi`、`agent-platform-core`
- `agentos-app` 依赖 spring-boot-starter-web、bridge 两模块

**测试**

- `mvn -q -DskipTests package` 成功即为本任务验收（骨架无业务测试）

---

## Task 2 · SPI 契约

**Openspec:** 2.1 2.2

**Files（新建）**

- `agentos-spi/src/main/java/com/example/border/agentos/spi/error/AgentOsErrorCode.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeContextRequest.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeContextResponse.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeMcpRequest.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeMcpResponse.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeActionRequest.java`
- `agentos-spi/src/main/java/com/example/border/agentos/spi/dto/BridgeActionResponse.java`
- `agentos-spi/src/test/java/.../AgentOsErrorCodeTest.java`
- `agentos-spi/src/test/java/.../BridgeDtoValidationTest.java`

**签名**

```java
public enum AgentOsErrorCode {
  TASK_REQUIRED(400, "任务描述不能为空"),
  WORKSPACE_REQUIRED(400, "Workspace 不能为空"),
  UNKNOWN_MCP_TOOL(400, "未知 MCP 工具"),
  UNAUTHORIZED(403, "无权执行该操作"),
  PRECONDITION_FAILED(409, "前置条件不满足"),
  IDEMPOTENCY_CONFLICT(409, "幂等键重复"),
  RULE_VIOLATED(422, "业务规则拒绝");
  int httpStatus(); String defaultMessage();
}

public record BridgeContextRequest(String tenantId, String workspaceId, String task,
    Map<String, Object> parameters) {}

public record BridgeActionRequest(String tenantId, String actionId, String idempotencyKey,
    Map<String, Object> parameters) {}
```

**测试**

- `AgentOsErrorCodeTest`：每个枚举值 `defaultMessage()` 非空、`httpStatus()` 在 400–499
- `BridgeDtoValidationTest`：`task` 为空 → `TASK_REQUIRED`；`workspaceId` 为空 → `WORKSPACE_REQUIRED`；`idempotencyKey` 为空 → `IllegalArgumentException`

---

## Task 3 · 本体上下文适配

**Openspec:** 3.1 3.2

**Files（新建）**

- `agentos-ontology-bridge/src/main/java/.../OntologyContextAdapter.java`
- `agentos-ontology-bridge/src/test/java/.../OntologyContextAdapterTest.java`

**签名**

```java
public BridgeContextResponse build(BridgeContextRequest request);
```

**做法**：`ContextRequest(workspaceId, task, modelVersion, parameters)` → `ContextPipeline#build` → 映射字段。

**测试**

- 正常：mock pipeline 返回含 1 个 object 的 `ContextPackage`，断言响应字段逐一映射
- `task` 为空：抛 `BridgeException(TASK_REQUIRED)`，且 pipeline 未被调用（`verify(never())`）
- `workspaceId` 为空：同上 `WORKSPACE_REQUIRED`

---

## Task 4 · MCP 适配

**Openspec:** 4.1 4.2

**Files（新建）**

- `agentos-ontology-bridge/src/main/java/.../OntologyMcpAdapter.java`
- `agentos-ontology-bridge/src/test/java/.../OntologyMcpAdapterTest.java`

**签名**

```java
public BridgeMcpResponse call(BridgeMcpRequest request);
```

**测试**

- 已注册工具：`build_context` → `success=true`
- 未知工具：`unknown_tool` → `BridgeException(UNKNOWN_MCP_TOOL)`
- 工具名一致性：断言 `McpServer.STANDARD_TOOLS` 全部可调，硬编码清单不再出现

---

## Task 5 · Action 校验链

**Openspec:** 5.1 5.2 5.3 5.5 5.6

**Files（新建）**

- `.../action/AuthorizationChecker.java`（接口 + `RbacAuthorizationChecker`）
- `.../action/PreconditionChecker.java`
- `.../action/IdempotencyStore.java`（接口）
- `.../action/InMemoryIdempotencyStore.java`
- `.../action/ActionValidationChain.java`
- `.../action/OntologyActionAdapter.java`
- 对应测试类 5 个

**签名**

```java
public interface AuthorizationChecker { boolean authorized(String tenantId, String actionId); }
public interface PreconditionChecker { boolean satisfied(BridgeActionRequest request); }
public interface IdempotencyStore { boolean tryAcquire(String tenantId, String key, String actionId); }
public record ValidationResult(boolean passed, AgentOsErrorCode errorCode) {}
public ValidationResult validate(BridgeActionRequest request);
public BridgeActionResponse execute(BridgeActionRequest request);
```

**测试**

- 授权拒绝 → `UNAUTHORIZED`，`ActionEngine` 未被调用
- 前置条件不满足 → `PRECONDITION_FAILED`，未调用
- 幂等冲突 → `IDEMPOTENCY_CONFLICT`，未调用
- 规则拒绝 → `RULE_VIOLATED`，未调用
- 全通过 → 调用一次 `ActionEngine#execute`，返回 EXECUTED
- 幂等键首次之后的第二次调用不再执行副作用

---

## Task 6 · 数据访问

**Openspec:** 6.1 6.2

**Files（新建）**

- `agentos-app/src/main/resources/db/migration/V1__idempotency_record.sql`
- `agentos-app/src/main/java/.../persistence/JdbcIdempotencyStore.java`
- `agentos-app/src/test/java/.../persistence/JdbcIdempotencyStoreIT.java`

**SQL**

```sql
CREATE TABLE IF NOT EXISTS idempotency_record (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  action_id VARCHAR(128) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT idempotency_record_uk UNIQUE (tenant_id, idempotency_key)
);
ALTER TABLE idempotency_record ENABLE ROW LEVEL SECURITY;
CREATE POLICY idempotency_tenant_isolation ON idempotency_record
  USING (tenant_id = current_setting('app.tenant_id', true));
```

**测试**

- 首次插入返回 true
- 重复插入捕获唯一约束返回 false
- 租户 A 插入后，租户 B 查询不可见

---

## Task 7 · REST 入口

**Openspec:** 7.1 7.2 7.3

**Files（新建）**

- `agentos-app/src/main/java/.../web/BridgeController.java`
- `agentos-app/src/main/java/.../web/GlobalExceptionHandler.java`
- `agentos-app/src/main/java/.../config/BridgeConfiguration.java`
- `agentos-app/src/main/java/.../AgentOsApplication.java`
- `agentos-app/src/test/java/.../web/BridgeControllerTest.java`（MockMvc）

**端点**

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/agentos/bridge/context` | `BridgeContextRequest` | `BridgeContextResponse` |
| POST | `/api/agentos/bridge/mcp` | `BridgeMcpRequest` | `BridgeMcpResponse` |
| POST | `/api/agentos/bridge/action` | `BridgeActionRequest` | `BridgeActionResponse` |

**测试**

- 三个端点 happy path
- `task` 为空 → 400 + `TASK_REQUIRED`
- 未知工具 → 400 + `UNKNOWN_MCP_TOOL`
- 未授权 → 403 + `UNAUTHORIZED`

---

## Task 8 · 后端端到端

**Openspec:** 8.1 8.2 8.3 8.4 8.5

**Files（新建）**

- `agentos-app/src/test/java/.../e2e/BridgeE2ETest.java`
- `agentos-app/src/test/resources/application-test.yml`
- `docker-compose-test.yml`

**测试**

- 真实 PostgreSQL（Docker）+ 真实 HTTP（`@SpringBootTest(webEnvironment=RANDOM_PORT)`）
- context：正常 / task 空 / workspace 空 / 跨租户隔离
- mcp：已注册 / 未知
- action：成功 / 幂等冲突 / 前置条件失败 / 未授权
- 全部用例连续跑两次均通过（无 flaky）

---

## Task 9 · 前端控制台

**Openspec:** 9.1 9.2 9.3 9.4 9.5

**Files（新建）**

- `agentos-studio-web/package.json`、`vite.config.ts`、`tsconfig.json`、`index.html`
- `src/main.tsx`、`src/App.tsx`
- `src/api/client.ts`、`src/api/types.ts`
- `src/pages/ContextPage.tsx`、`src/pages/McpPage.tsx`、`src/pages/ActionPage.tsx`
- `src/components/ObjectTable.tsx`、`src/components/EvidenceList.tsx`、`src/components/ErrorAlert.tsx`
- `src/**/*.test.tsx`（Vitest）

**测试**

- `ContextPage`：成功渲染对象表；错误码渲染 `ErrorAlert`
- `ActionPage`：失败时显示原因且不显示成功
- `client.ts`：错误码解析为可读消息

---

## Task 10 · 前后端联调

**Openspec:** 10.1 10.2 10.3 10.4

**Files（新建）**

- `agentos-e2e/playwright.config.ts`
- `agentos-e2e/tests/bridge-context.spec.ts`
- `agentos-e2e/tests/bridge-action-failure.spec.ts`
- `agentos-e2e/docker-compose.yml`

**测试**

- 启动后端 + 前端 + PostgreSQL
- context 成功：断言对象、规则、证据、阶段可见
- action 失败：断言错误原因可见且无成功提示
- 保存 trace 与截图

---

## Task 11 · 文档与交付

**Openspec:** 11.1–11.8

**Files（新建/修改）**

- `README.md`、`docs/USER_GUIDE.md`、`docs/ARCHITECTURE.md`、`docs/MODULES.md`
- `docs/DEPLOYMENT.md`、`docs/TESTING.md`、`docs/RUNBOOK.md`
- `docs/adr/0003-*.md`（实现中产生的决策）
- `openspec/changes/ontology-agent-semantic-bridge/handoff.md`

**验收**

- 所有文档中的命令都可复制执行
- 全量门禁通过后提交并推送
