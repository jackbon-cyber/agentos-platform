# memory-scope Specification

## Purpose
TBD - created by archiving change memory-scope-wiring. Update Purpose after archive.

## Requirements

### Requirement: 记忆作用域必须来自服务端租户上下文

记忆作用域解析器 SHALL 从服务端 `TenantContext` 读取租户，MUST NOT 从请求参数、请求头或请求体读取租户。

#### Scenario: 请求已解析租户

- **WHEN** 在租户 `tenant-a` 的作用域内解析
- **THEN** 返回的作用域租户 MUST 为 `tenant-a`

#### Scenario: 客户端自报租户

- **WHEN** 请求头声明了另一个租户，但会话属于 `tenant-a`
- **THEN** 返回的作用域租户 MUST 仍为 `tenant-a`

#### Scenario: 无租户上下文

- **WHEN** 当前没有租户上下文
- **THEN** 解析 MUST 失败并给出明确错误
- **AND** MUST NOT 退化为默认租户或空租户

### Requirement: 所有者键必须归一化且非空

作用域的所有者键 SHALL 非空白；空白或缺失时 MUST 失败，前后空白 MUST 被去除。

#### Scenario: 所有者键含前后空白

- **WHEN** 所有者键为 `"  user-1  "`
- **THEN** 返回的所有者键 MUST 为 `user-1`

#### Scenario: 所有者键为空

- **WHEN** 所有者键为空白
- **THEN** 解析 MUST 失败

### Requirement: 不同租户的作用域必须不相等

同一所有者在不同租户下的作用域 MUST NOT 相等，以保证记忆不跨租户串用。

#### Scenario: 同一用户两个租户

- **WHEN** 在 `tenant-a` 与 `tenant-b` 下分别以 `user-1` 解析
- **THEN** 两个作用域 MUST NOT 相等

### Requirement: 记忆能力必须按配置启用且可关闭

装配 SHALL 由配置控制；关闭时 MUST NOT 注册任何记忆能力 Bean，开启时 MUST 注册四类能力。

#### Scenario: 默认关闭

- **WHEN** 未配置启用开关
- **THEN** 上下文中 MUST NOT 存在记忆能力 Bean

#### Scenario: 启用后四类能力齐全

- **WHEN** 启用记忆
- **THEN** 上下文 MUST 包含短期、工作、情景、长期四类能力
- **AND** MUST 包含一个 `ScopeResolver`

#### Scenario: 参数非法

- **WHEN** topK 小于等于 0
- **THEN** 启动 MUST 失败并指明参数
