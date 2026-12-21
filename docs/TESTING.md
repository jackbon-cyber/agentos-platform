# 测试策略

## 原则

三层测试各回答不同的问题，缺一不算完成：

| 层次 | 回答的问题 | 工具 | 依赖 |
|---|---|---|---|
| 单元测试 | 逻辑分支是否正确 | JUnit 5 + AssertJ + Mockito | 无外部依赖 |
| 后端端到端 | 装配是否真的成网 | Spring Boot Test + TestRestTemplate | 真实 PostgreSQL |
| 前后端联调 | 用户能否真的操作成功 | Playwright | 真实后端 + 真实浏览器 |

为什么不能只做单元测试：控制器到适配器到上游到数据库的接线错误，单元测试永远发现不了（阶段 0 中联调就抓到了缺失的 CORS 配置）。

## 运行

### 后端

```powershell
$env:JAVA_HOME="F:\tools\jdk21\jdk-21.0.13+9"
mvn verify
```

需要 PostgreSQL（默认 `localhost:55432`，库 `agentos`）。可通过 `AGENTOS_DB_*` 环境变量覆盖。

| 模块 | 测试类 | 用例数 |
|---|---|---|
| agentos-spi | `AgentOsErrorCodeTest`、`BridgeRequestValidatorTest` | 28 |
| agentos-release-center | `ReleaseServiceTest` | 11 |
| agentos-ontology-bridge | `OntologyContextAdapterTest`、`OntologyMcpAdapterTest`、`ActionValidationChainTest`、`OntologyActionAdapterTest` | 16 |
| agentos-app | `BridgeControllerTest`、`HealthControllerTest`、`JdbcIdempotencyStoreTest`、`TenantResolutionFilterTest`、`BridgeEndToEndTest`、`ActionPreconditionFailureTest`、`JdbcReleaseRepositoryTest`、`ReleaseControllerTest`、`JdbcPostconditionStoreTest`、`ActionGovernanceControllerTest`、`AuthControllerTest`、`OidcTokenVerifierTest`、`ClaimMapperTest`、`IdpAuthenticatorTest`、`OidcEndToEndTest`、`MigrationsInSyncTest` | 136 |

> `JdbcReleaseRepositoryTest` 包含一个真实多线程用例：四个线程在同一 (制品, 环境) 上并发发布，
> 断言锁内读到的历史长度两两不同。这是并发正确性的唯一可信证据，内存替身无法证明。

> `OidcEndToEndTest` 启动一个真实的本地 JWKS HTTP 服务，用真实 RSA 密钥对签发并校验令牌：
> 公钥解析（Base64URL、模数前导零）这一最易出错的一环，用替身就永远是对的。

```

### 控制台

```powershell
cd agentos-studio-web
npm test
```

> 包含 antd Select 交互的用例在当前机器上需要约 10 秒，因此 `vite.config.ts` 将
> `testTimeout` / `hookTimeout` 设为 30 秒。断言未放宽，只是消除慢机器上的误报。

| 测试文件 | 覆盖 |
|---|---|
| `api/client.test.ts` | 错误码本地化与兜底 |
| `workbench/workspace-registry.test.tsx` | 八个工作区齐全、key 唯一、不可用工作区必给原因 |
| `workbench/Workbench.test.tsx` | 导航列出八个工作区 / 切换只渲染对应内容 / 不可用工作区显示原因且无表格 / 健康检查正常与不可达 |
| `pages/ContextPage.test.tsx` | 成功渲染 / 失败只展示错误 |
| `pages/ActionPage.test.tsx` | 成功展示判定 / `NOT_CONFIGURED` 不显示为通过 / 失败不展示成功 / 回查失败 / 规则保存后刷新 |
| `pages/LoginPage.test.tsx` | 演示模式告警可见 / OIDC 模式不告警 / 成功回调 / 失败不回调 |
| `pages/ActionStudioPage.test.tsx` | 合法表面判定 / 非法表面列出问题 |
| `pages/AgentStudioPage.test.tsx` | 卡片与技能数 / 失败展示错误码 |
| `pages/GovernanceCenterPage.test.tsx` | 审计事件渲染 / 失败不被空表格冒充 |
| `pages/ObservabilityPage.test.tsx` | 健康时 UP / 不可达时明确显示不可达 |
| `pages/ReleasePage.test.tsx` | 无生效版本时明确说明 / 展示版本与灰度 / 无可回滚时按钮禁用 / 回滚调用 / 失败展示错误码 |

### 联调

```powershell
cd agentos-e2e
npm install
npx playwright test
```

| 用例 | 覆盖 |
|---|---|
| `bridge-context.spec.ts` | 提交任务后展示阶段、对象表、证据链 |
| `bridge-action-failure.spec.ts` | 重复幂等键时展示冲突且不展示成功 |
| `audit-trail.spec.ts` | 未认证 401；已认证可读且端点只读 |
| `release-center.spec.ts` | 未认证发布 401；发布 → 生效 → 回滚 → 恢复，并断言审计留痕 |
| `fde-workbench.spec.ts` | 遍历八个工作区均可到达且未接入者给出原因；Release Center 工作区完成真实发布与回滚 |
| `action-postcondition.spec.ts` | 未配置规则时动作成功但标注未校验；配置规则后回查一致为 `VERIFIED`、不符返回 422 |

`webServer` 会自动拉起后端与控制台；已运行的实例会被复用。

## 编写规范

- **先失败再通过**：新增能力先写会失败的测试。
- **断言行为而非实现**：断言「失败时不显示成功标记」，而不是断言某个内部状态变量。
- **失败路径必须显式**：每个公共方法至少一条失败路径。
- **命名说明意图**：`actionDuplicateKeyReturns409` 优于 `testAction2`。
- **不要 mock 被测对象本身**：`JdbcIdempotencyStoreTest` 使用真实数据库，因为唯一约束与 RLS 是数据库行为。

## 已知限制

- `BridgeEndToEndTest` 依赖本机 PostgreSQL，未做容器自动拉起；CI 需先提供数据库。
- 联调用例与后端集成测试都需要数据库与后端进程在运行：数据库未启动时登录会返回 401，
  表现为「登录失败」而不是连接错误，排查时先确认数据库端口可达。
  **若容器状态显示 `Up` 但宿主机端口不通**，检查 `docker inspect <容器> --format '{{json .NetworkSettings.Ports}}'`：
  端口映射可能为空（常见于端口被占用时的异常启动），此时需重建容器，而不是重启。
- 会话存储默认使用 PostgreSQL（`agentos.session`），多实例部署时共享会话与登出状态；内存实现（`agentos.session.store=memory`）仅用于单元测试。见 `docs/adr/0004-shared-session-store-postgres.md`。

## 完成标准

一个变更只有同时满足以下条件才可视为完成：

- [ ] `mvn verify` 通过
- [ ] `npm test` 通过
- [ ] `npx playwright test` 通过
- [ ] 输出与退出码已保存，可核查
