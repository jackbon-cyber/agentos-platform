# release-center Specification

## Purpose
TBD - created by archiving change release-center. Update Purpose after archive.

## Requirements

### Requirement: 制品版本必须不可变且可登记

系统 SHALL 允许为一个制品登记一个新版本；已登记的版本 MUST NOT 被就地修改。

#### Scenario: 登记新版本

- **WHEN** 提交制品标识、内容引用与版本说明
- **THEN** 系统 MUST 返回该版本号
- **AND** 按制品查询 MUST 能列出该版本

#### Scenario: 重复版本被拒绝

- **WHEN** 同一制品登记相同版本号
- **THEN** MUST 返回冲突错误
- **AND** 原有版本内容 MUST NOT 被覆盖

### Requirement: 发布必须绑定环境且同一环境只允许一个生效版本

系统 SHALL 支持把某个制品版本发布到某个环境；同一制品在同一环境 MUST 只有一个生效版本。

#### Scenario: 发布后生效

- **WHEN** 把版本 V2 发布到 `staging`
- **THEN** 查询该环境的生效版本 MUST 为 V2

#### Scenario: 再次发布替换旧版本

- **WHEN** 已发布 V2 后又把 V3 发布到同一环境
- **THEN** 生效版本 MUST 为 V3
- **AND** V2 的记录 MUST 保留为历史

#### Scenario: 并发发布

- **WHEN** 两个请求同时向同一环境发布不同版本
- **THEN** MUST 只有一个成功，另一个 MUST 收到冲突错误

### Requirement: 发布必须支持灰度比例

发布请求 SHALL 携带灰度比例（0–100）；未指定时 MUST 为全量（100）。

#### Scenario: 灰度发布

- **WHEN** 以 20% 灰度发布
- **THEN** 查询发布记录 MUST 返回 20

#### Scenario: 非法比例

- **WHEN** 灰度比例为 -1 或 101
- **THEN** MUST 返回 400 并指出参数

### Requirement: 回滚必须恢复到上一生效版本

系统 SHALL 支持把环境回滚到最近一次已发布版本；回滚本身 MUST 被记录。

#### Scenario: 回滚

- **WHEN** 环境当前为 V3，执行回滚
- **THEN** 生效版本 MUST 变为 V2
- **AND** MUST 新增一条回滚记录，标明回滚到 V2

#### Scenario: 无历史时回滚

- **WHEN** 环境从未发布过任何版本就执行回滚
- **THEN** MUST 返回冲突错误，且不改动任何数据

### Requirement: 发布数据必须按租户隔离

发布相关表 SHALL 启用行级安全；一个租户 MUST NOT 看到或发布其他租户的制品。

#### Scenario: 跨租户查询

- **WHEN** 以租户 A 的上下文查询发布记录
- **THEN** 结果 MUST NOT 包含租户 B 的记录

#### Scenario: 未设置租户上下文

- **WHEN** 未设置租户上下文即查询
- **THEN** MUST 返回空，而不是全部租户的数据

### Requirement: 发布与回滚端点必须认证

所有写端点 SHALL 要求已认证会话；未认证 MUST 返回 401。

#### Scenario: 未认证发布

- **WHEN** 未携带会话调用发布端点
- **THEN** MUST 返回 401
- **AND** MUST NOT 产生任何发布记录

#### Scenario: 已认证查询

- **WHEN** 已认证调用方查询发布记录
- **THEN** MUST 返回 200 与记录数组

### Requirement: 发布与回滚必须留审计

每次发布与回滚 SHALL 写入审计事件，包含主体、制品、版本、环境与结果。

#### Scenario: 发布后审计可查

- **WHEN** 完成一次发布
- **THEN** 审计检索 MUST 能查到该次发布，且目标为对应制品
