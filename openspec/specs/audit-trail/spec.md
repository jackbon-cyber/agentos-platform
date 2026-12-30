# audit-trail Specification

## Purpose
TBD - created by archiving change audit-trail-persistence. Update Purpose after archive.

## Requirements

### Requirement: 审计记录必须持久化且只追加

审计事件 SHALL 写入 `agentos.audit_event`，且 MUST 只追加：系统 MUST NOT 提供修改或删除审计记录的接口。

#### Scenario: 追加后可检索

- **WHEN** 记录一条审计事件
- **THEN** 按目标检索 MUST 能取回该事件
- **AND** 计数 MUST 增加 1

#### Scenario: 无更新或删除端点

- **WHEN** 检查审计相关 REST 端点
- **THEN** MUST 只有读取端点，没有更新或删除端点

### Requirement: 写入前必须脱敏

审计详情 SHALL 经脱敏策略处理；敏感键（如密码、令牌、密钥）的值 MUST NOT 以明文写入。

#### Scenario: 详情含密码

- **WHEN** 事件详情的属性包含 `password=secret123`
- **THEN** 存储的详情 MUST NOT 包含 `secret123`
- **AND** MUST 包含掩码标记

#### Scenario: 普通详情不受影响

- **WHEN** 详情不含敏感键
- **THEN** 详情 MUST 原样保存

### Requirement: 审计数据必须按租户隔离

审计表 SHALL 启用行级安全；一个租户的查询 MUST NOT 返回其他租户的事件。

#### Scenario: 跨租户查询

- **WHEN** 以租户 A 的上下文检索
- **THEN** 结果 MUST NOT 包含租户 B 的事件

#### Scenario: 未设置租户上下文

- **WHEN** 未设置租户上下文就查询
- **THEN** MUST 返回空，而不是全部租户的数据

### Requirement: 检索必须支持条件过滤

检索 SHALL 支持按主体、目标、动作与时间区间过滤；全部条件为空时 MUST 返回该租户的全部事件。

#### Scenario: 按动作过滤

- **WHEN** 指定动作 `TOOL_CALL`
- **THEN** 结果 MUST 只包含该动作的事件

#### Scenario: 按时间区间过滤

- **WHEN** 指定时间区间
- **THEN** 结果 MUST 只包含区间内的事件

### Requirement: 检索端点必须认证

`GET /api/agentos/audit/events` SHALL 要求已认证会话，未认证 MUST 返回 401。

#### Scenario: 已认证

- **WHEN** 已认证调用方请求
- **THEN** MUST 返回 200 与事件数组

#### Scenario: 未认证

- **WHEN** 请求未携带会话
- **THEN** MUST 返回 401

### Requirement: 参数必须被校验

非法参数（为空的主体、负数的保留天数）MUST 在启动或请求时被拒绝并指明参数。

#### Scenario: 保留天数为负

- **WHEN** `agentos.audit.retention-days` 为负数
- **THEN** 启动 MUST 失败并指明参数
