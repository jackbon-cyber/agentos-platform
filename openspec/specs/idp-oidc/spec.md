# idp-oidc Specification

## Purpose
定义 OIDC 模式下的身份来源与验签要求：系统只采信通过验签且声明有效的 IdP 令牌，以其声明作为用户与租户依据，禁止采信请求体自报身份。

## Requirements

### Requirement: 身份必须来自已验签的 IdP 令牌

系统 SHALL 在 OIDC 模式下校验 IdP 令牌的签名与声明，并以令牌中的 `sub` 作为用户标识。
系统 MUST NOT 采信请求体中自报的 `userId` 作为身份依据。

#### Scenario: 合法令牌

- **WHEN** 提交由已配置 IdP 签发、签名正确且未过期的令牌
- **THEN** 登录 MUST 成功
- **AND** 会话中的用户标识 MUST 等于令牌的 `sub`

#### Scenario: 伪造签名

- **WHEN** 令牌由非 IdP 的私钥签名
- **THEN** 登录 MUST 失败并返回 401

#### Scenario: 自报身份

- **WHEN** 请求体声明 `userId` 为某高权限账号，但令牌的 `sub` 是另一账号
- **THEN** 会话身份 MUST 为令牌的 `sub`
- **AND** 请求体的 `userId` MUST 被忽略

#### Scenario: 无签名令牌

- **WHEN** 令牌头部 `alg` 为 `none`
- **THEN** MUST 拒绝

#### Scenario: 算法混淆

- **WHEN** 令牌头部 `alg` 为对称算法（如 `HS256`），且以公钥作为密钥
- **THEN** MUST 拒绝

### Requirement: 声明校验

系统 SHALL 校验 `iss`（精确匹配，MUST NOT 前缀匹配）、`aud` 包含本应用、
`exp` 未过期、`nbf` 已生效。缺少 `exp` 时 MUST 拒绝。

#### Scenario: 签发者伪装

- **WHEN** `iss` 为 `https://idp.example.com.evil.com`
- **THEN** MUST 拒绝

#### Scenario: 缺少过期时间

- **WHEN** 令牌没有 `exp`
- **THEN** MUST 拒绝（不得视为永久有效）

### Requirement: Workspace 与角色只来自可信声明

系统 SHALL 由声明（或组映射）推导 Workspace 与角色，MUST NOT 采信客户端传入的租户、Workspace 或角色。
缺少 Workspace 时 MUST 拒绝。

#### Scenario: 缺少 Workspace

- **WHEN** 令牌没有任何可映射为 Workspace 的声明
- **THEN** MUST 拒绝，MUST NOT 落到默认租户

#### Scenario: 角色缺失

- **WHEN** 令牌没有角色声明
- **THEN** 角色 MUST 为最小权限 `VIEWER`

### Requirement: 认证模式必须显式且可见

系统 SHALL 以显式配置选择 `demo` 或 `oidc` 模式。`oidc` 模式下缺少 `issuer` 或 `client-id` 时 MUST 启动失败。
当前模式 SHALL 在健康检查响应中可见。演示模式 MUST NOT 提供任何 OIDC 模式下的免校验账号。

#### Scenario: 生产缺配置

- **WHEN** `mode=oidc` 但未配置 `issuer`
- **THEN** 应用 MUST 启动失败

#### Scenario: 模式可见

- **WHEN** 调用健康检查
- **THEN** 响应 MUST 包含当前认证模式

#### Scenario: 演示模式不冒充生产

- **WHEN** 处于演示模式
- **THEN** 健康响应与界面 MUST 显式标注「不校验 IdP 令牌」

### Requirement: 会话令牌必须是平台可撤销的凭据

系统 SHALL 用平台生成的令牌建立会话，MUST NOT 直接以 IdP 令牌作为会话令牌。登出 SHALL 撤销该会话。

#### Scenario: 登出后失效

- **WHEN** 登出某会话令牌
- **THEN** 该令牌后续请求 MUST 被拒绝

#### Scenario: 令牌不泄漏 IdP 凭据

- **WHEN** 登录成功
- **THEN** 返回的会话令牌 MUST NOT 等于提交的 IdP 令牌

### Requirement: 公钥获取失败必须失败关闭

系统 SHALL 在无法获取或解析 JWKS 时拒绝认证，MUST NOT 跳过验签。

#### Scenario: JWKS 不可达

- **WHEN** JWKS 端点无法访问
- **THEN** 登录 MUST 失败

#### Scenario: 未知 kid

- **WHEN** 令牌的 `kid` 不在缓存中
- **THEN** MUST 尝试刷新一次
- **AND** 仍找不到时 MUST 拒绝
