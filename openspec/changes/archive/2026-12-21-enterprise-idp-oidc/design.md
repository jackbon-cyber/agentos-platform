# Design · 企业级身份接入（OIDC）

## 决策表

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| JWT 库 | 引入 Nimbus / jjwt / 用 JDK 自带 | **JDK 自带**（`Signature` + `java.net.http` + 项目已有 Jackson） | 本地 Maven 仓库无相关构件，离线环境下新增依赖必然失败；所需能力（RSA/EC 验签、HTTP 取公钥）JDK 已完整提供 | 引入新库会在离线 CI 上直接构建失败，且这些库的核心逻辑也只是封装 JDK |
| 算法白名单 | 跟随令牌头 `alg` / 固定白名单 | **固定白名单**（RS/ES 系列） | 跟随头部即算法混淆攻击：攻击者可用公钥作 HMAC 密钥，或声明 `none` | 跟随头部等于把「如何验签」的决定权交给令牌本身 |
| 对称算法 | 支持 HS256 / 不支持 | **不支持** | 共享密钥意味着每个验签方都能签发令牌；且与算法混淆难以区分 | 支持它会让公钥泄露升级为令牌伪造 |
| issuer 校验 | 前缀匹配 / 精确匹配 | **精确匹配** | `https://idp.example.com.evil.com` 能通过前缀匹配 | 前缀匹配是典型的绕过 |
| 模式选择 | 配了 issuer 就自动启用 / 显式 `mode` | **显式 `mode`** | 自动启用时，一次配置遗漏就变成静默放行 | 隐式行为无法被健康检查发现 |
| 缺配置时 | 回退演示模式 / 启动失败 | **启动失败** | 以为接了 IdP 其实没有，是最危险的失败模式 | 静默回退会让生产环境带着演示安全级别运行 |
| userId 来源 | 采信请求体 / 采信令牌 `sub` | **令牌 `sub`** | 请求体可选，等于让人用别人的账号登录 | 采信请求体使整个校验失去意义 |
| 会话令牌 | 复用 IdP 令牌 / 平台签发随机令牌 | **平台签发** | IdP 令牌是长期可重放凭据，平台无法撤销它 | 复用会导致「登出无效」且无法按会话失效 |
| Workspace 来源 | 请求头 / 声明或组映射 | **声明或组映射** | 请求头由调用方控制 | 与租户隔离原则冲突 |
| 角色缺失时 | 继承高权限 / 降级只读 | **降级 `VIEWER`** | 缺声明时给最小权限 | 继承高权限会把配置错误放大成越权 |
| 公钥缓存 | 不缓存 / TTL 缓存 | **TTL 缓存 + 未知 kid 强制刷新** | 每请求访问 IdP 会让其成为单点；不刷新则密钥轮换期间登录失败 | 无缓存有可用性风险，无刷新有轮换空窗 |
| 刷新保护 | 无限制 / 最小间隔 | **最小间隔 10s** | 否则伪造 kid 的请求可打垮 IdP | 无保护时攻击成本极低 |

## 结构

```
agentos-app/src/main/java/com/example/border/agentos/app/security/
├── SessionFactory.java              由已认证身份签发可撤销会话
└── oidc/
    ├── OidcProperties.java          配置与自洽性校验
    ├── OidcException.java           失败原因分类（不对外暴露）
    ├── JwtStructure.java            只解析，不构成信任
    ├── JwksKeySource.java           公钥来源端口
    ├── JwksHttpKeySource.java       HTTP 获取 + TTL 缓存 + 刷新间隔保护
    ├── OidcTokenVerifier.java      验签 + 声明校验
    ├── ClaimMapper.java            声明 → 用户/Workspace/角色
    ├── IdpAuthenticator.java       认证端口
    ├── OidcIdpAuthenticator.java  生产实现
    └── DemoIdpAuthenticator.java  演示实现（自述不校验）
```

## 为什么不直接在 `AuthController` 里写 if

两个模式的分支若散落在控制器里，新增入口（例如未来的刷新端点）迟早会漏掉一处，
而漏掉的那处看起来和其他入口一模一样。端口让「是否校验」成为单一实现细节。

## 校验顺序

```
解析结构 → 算法白名单 → 验签 → iss / aud / exp / nbf / sub → 映射身份 → 签发会话
```

先验签再看声明：反过来会让攻击者用伪造令牌试探声明校验的细节。

## 测试策略

| 层次 | 覆盖 |
|---|---|
| `OidcTokenVerifierTest` | 合法令牌、伪造签名、`none`、`HS256` 混淆、过期、issuer 前缀伪装、受众不符、aud 数组、缺 exp、结构非法 |
| `ClaimMapperTest` | 正常映射、缺 Workspace 必须拒绝、组映射、角色缺失降级只读 |
| `IdpAuthenticatorTest` | OIDC 模式无演示账号、伪造令牌被拒、演示模式自述不校验 |
| `OidcEndToEndTest` | 真实 HTTP 取 JWKS + 真实 RSA 验签 + 映射；JWKS 不可达必须失败 |
| `AuthControllerTest` | 签发平台令牌而非 IdP 令牌、未知账号 401、登出后会话失效 |
| `HealthControllerTest` | 健康响应包含认证模式 |
| `LoginPage.test.tsx` | 演示模式告警可见、OIDC 模式不告警、成功回调、失败不回调 |
