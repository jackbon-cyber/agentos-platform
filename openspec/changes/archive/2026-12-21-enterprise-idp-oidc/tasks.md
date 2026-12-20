# Tasks · 企业级身份接入（OIDC）

## 依赖关系

```
T1 ─► T2 ─► T3 ─┬─► T4
                ├─► T5
                └─► T6
```

## 1. 契约与配置

- [x] 1.1 `OidcProperties`：模式、issuer、client-id、jwks-uri、声明名、时钟偏移、缓存 TTL
- [x] 1.2 配置自洽性：`oidc` 模式缺 issuer/client-id 时启动失败
- [x] 1.3 `application.yml` 增加 `agentos.idp.*`（默认 demo，可由环境变量覆盖）

## 2. 令牌校验

- [x] 2.1 `JwtStructure`：只解析，不构成信任；`none` 直接拒绝
- [x] 2.2 `OidcTokenVerifier`：算法白名单（RS/ES），拒绝 HMAC 与 none
- [x] 2.3 声明校验：`iss` 精确匹配、`aud`、`exp`、`nbf`、`sub`
- [x] 2.4 `OidcException` 分类失败原因（不对外暴露细节）

## 3. 公钥来源

- [x] 3.1 `JwksKeySource` 端口 + `JwksHttpKeySource`（JDK HttpClient）
- [x] 3.2 TTL 缓存；未知 kid 强制刷新；刷新最小间隔防打垮 IdP
- [x] 3.3 只接受非对称密钥（忽略 `oct`）；解析失败失败关闭

## 4. 身份映射

- [x] 4.1 `ClaimMapper`：声明 → 用户 / Workspace / 角色
- [x] 4.2 缺少 Workspace 必须拒绝，不得落到默认租户
- [x] 4.3 角色缺失降级为 `VIEWER`

## 5. 认证模式

- [x] 5.1 `IdpAuthenticator` 端口
- [x] 5.2 `OidcIdpAuthenticator`：不采信请求体 userId；无演示账号
- [x] 5.3 `DemoIdpAuthenticator`：自述「不校验」

## 6. 会话与端点

- [x] 6.1 `SessionFactory`：平台签发可撤销令牌（不复用 IdP 令牌）
- [x] 6.2 `AuthController`：先认证再签发；登出只撤销平台会话
- [x] 6.3 `HealthController` 暴露认证模式
- [x] 6.4 `SecurityConfiguration` 装配

## 7. 界面

- [x] 7.1 登录页展示认证模式；演示模式显式告警

## 8. 验证

- [x] 8.1 `OidcTokenVerifierTest`（10 项：含伪造签名、none、HS256 混淆、issuer 伪装）
- [x] 8.2 `ClaimMapperTest`（4 项）
- [x] 8.3 `IdpAuthenticatorTest`（3 项）
- [x] 8.4 `OidcEndToEndTest`（2 项：真实 JWKS + 真实 RSA）
- [x] 8.5 `AuthControllerTest`（3 项）
- [x] 8.6 `LoginPage.test.tsx`（4 项）
- [x] 8.7 后端 `mvn verify` 135 项通过
- [x] 8.8 前端 `vitest` 41 项通过
- [x] 8.9 Playwright 10 项通过
- [x] 8.10 文档同步（ARCHITECTURE、TESTING、USER_GUIDE）

## 9. 遗留

- [ ] 9.1 浏览器端授权码流程（PKCE 重定向）——当前由前端把 IdP 令牌交给后端
- [ ] 9.2 前端登出时的静默续期
- [ ] 9.3 角色到细粒度权限的策略化（当前角色只进入会话）
