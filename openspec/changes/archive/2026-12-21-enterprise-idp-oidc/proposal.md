# Proposal · 企业级身份接入（OIDC）

## What & Why

当前的登录流程有一个可判定的漏洞：`SsoService.login(userId, token)` 接收 `idpToken`
但**从不校验它**。任何知道账号名的人只要 POST `{"userId":"demo-user","idpToken":"任意字符串"}`
就能拿到会话，而租户与角色正是从该会话推导出来的。也就是说，身份、租户与角色三者
目前都由调用方的一句话决定。

演示环境这样够用，但它不能被称为「身份接入」：没有任何签名被验证过。

本次接入 OIDC，让身份来自 IdP 签名保护的令牌：
- 验签（RS256/ES256 等非对称算法，公钥取自 IdP 的 JWKS）
- 校验 `iss`（精确匹配）、`aud`、`exp`、`nbf`
- 由声明映射 Workspace 与角色，**不再采信请求体里的 userId**
- 模式必须显式声明：`demo` 不校验，`oidc` 必须校验

## Non-goals

- 不做浏览器端的授权码流程（前端仍把 IdP 令牌交给后端；重定向流程属于后续工作）。
- 不做 SAML。
- 不实现 IdP 侧的账号生命周期管理（由 IdP 负责）。
- 不改动 `ontology-platform` 的 `SsoService`（它是上游依赖，不属本仓库）。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-app/.../security/oidc/` | 新增 OIDC 校验、声明映射、JWKS 公钥来源与认证端口 |
| `agentos-app/.../security/SessionFactory.java` | 由已认证身份签发可撤销的平台会话 |
| `agentos-app/.../web/AuthController.java` | 登录先认证再签发；登出只撤销平台会话 |
| `agentos-app/.../web/HealthController.java` | 健康响应暴露当前认证模式 |
| `agentos-app/src/main/resources/application.yml` | 新增 `agentos.idp.*` 配置 |
| `agentos-studio-web/` | 登录页显示认证模式并在演示模式下告警 |

## 影响

- 向后兼容：默认仍是 `demo` 模式，既有联调与测试行为不变。
- 行为变化：会话令牌不再是 IdP 令牌，而是平台生成的随机令牌。
  旧令牌在部署后失效，需要重新登录（可接受：它本来就没有被校验过）。
- 生产必须设置 `AGENTOS_IDP_MODE=oidc` 以及 `issuer`、`client-id`；
  缺少时**启动失败**，而不是静默回退到演示模式。
