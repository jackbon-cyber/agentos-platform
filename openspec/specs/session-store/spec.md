# session-store Specification

## Purpose
TBD - created by archiving change shared-session-store. Update Purpose after archive.

## Requirements

### Requirement: 会话必须可跨实例共享

系统 SHALL 将会话持久化到共享存储（PostgreSQL），使任一实例都能解析任一实例签发的令牌。

#### Scenario: 在 A 实例登录后在 B 实例可用

- **WHEN** 用户在实例 A 登录并获得令牌
- **AND** 用该令牌向实例 B 发起请求
- **THEN** 实例 B MUST 解析出同一租户并返回 200，而不是 401

#### Scenario: 未携带令牌

- **WHEN** 请求未携带 `X-AgentOS-Session`
- **THEN** 系统 MUST 返回 401 与 `UNAUTHORIZED`
- **AND** MUST NOT 执行业务逻辑

#### Scenario: 无效令牌

- **WHEN** 请求携带的令牌不在共享存储中
- **THEN** 系统 MUST 返回 401

### Requirement: 登出与停用必须在所有实例上生效

系统 SHALL 持久化令牌失效与账号停用状态，使登出不只是当前实例的行为。

#### Scenario: A 实例登出后 B 实例拒绝

- **WHEN** 用户在实例 A 登出
- **AND** 在实例 B 上用同一令牌请求
- **THEN** 实例 B MUST 返回 401
- **AND** MUST NOT 执行业务逻辑

#### Scenario: 账号被停用

- **WHEN** 账号被停用
- **THEN** 该账号在任何实例上的会话 MUST 被拒绝

### Requirement: 过期会话必须不可用且被清理

系统 SHALL 拒绝过期会话，并在读取时删除过期记录，避免表无限增长。

#### Scenario: 过期令牌被拒绝

- **WHEN** 令牌已超过有效期
- **THEN** 系统 MUST 返回 401

#### Scenario: 读取时惰性清理

- **WHEN** 读取一条已过期的会话
- **THEN** 系统 MUST 将其删除
- **AND** 后续查询 MUST 不再返回它

### Requirement: 租户仍然只能由会话推导

系统 SHALL 只根据已认证会话推导租户，MUST NOT 采信请求体或请求头中的租户值。

#### Scenario: 请求体自报租户被忽略

- **WHEN** 已认证请求的请求体包含与会话不同的 `tenantId`
- **THEN** 下游 MUST 收到会话对应的租户
- **AND** MUST NOT 收到请求体中的值

### Requirement: 默认实现必须是共享存储

系统 SHALL 在默认配置下使用共享存储实现，内存实现 MUST 仅用于单元测试。

#### Scenario: 默认配置使用数据库

- **WHEN** 应用以默认配置启动
- **THEN** 会话存储 MUST 为数据库实现
- **AND** 内存实现 MUST 仅用于单元测试

### Requirement: 会话存储必须支持并发访问

并发请求 SHALL 不产生重复会话或丢失更新。

#### Scenario: 并发登录同一用户

- **WHEN** 同一用户并发登录两次
- **THEN** 存储 MUST 保持一致的最终状态
- **AND** MUST NOT 抛出未处理的数据库异常
