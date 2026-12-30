# action-postcondition Specification

## Purpose
定义动作执行后的回查验证要求：系统必须基于业务系统真实回读判定动作是否成功，禁止以执行调用的返回值冒充业务状态一致，确保状态判定可信、可审计。

## Requirements

### Requirement: 动作执行后必须回查真实业务状态

系统 SHALL 在动作执行成功后，按该动作的回查规则读取业务系统的真实状态，
并判定其是否与期望一致。判定 MUST 基于回读结果，MUST NOT 基于执行调用本身的返回值。

#### Scenario: 状态与期望一致

- **WHEN** 动作为 `ChangeLevel` 配置规则「状态键 `customer:C001:level` 期望 `VIP`」，执行后该键为 `VIP`
- **THEN** 判定 MUST 为 `VERIFIED`

#### Scenario: 状态与期望不符

- **WHEN** 执行后该键为 `NORMAL` 而期望 `VIP`
- **THEN** 判定 MUST 为 `MISMATCH`
- **AND** 动作结果 MUST NOT 被报告为成功

#### Scenario: 状态缺失

- **WHEN** 规则要求状态存在，但回读不到该状态键
- **THEN** 判定 MUST 为 `ABSENT`
- **AND** 动作结果 MUST NOT 被报告为成功

### Requirement: 未配置回查规则时必须显式标注而不是默认通过

系统 SHALL 在动作没有回查规则时返回 `NOT_CONFIGURED` 判定，并写入审计。
该情形 MUST NOT 被表述为「已验证」。

#### Scenario: 无规则

- **WHEN** 动作没有任何回查规则
- **THEN** 响应中的校验结论 MUST 为 `NOT_CONFIGURED`
- **AND** 审计 MUST 记录该结论

### Requirement: 后置校验不通过时必须执行补偿

当判定为 `MISMATCH` 或 `ABSENT` 且规则配置了补偿动作时，系统 SHALL 执行补偿。

#### Scenario: 校验失败触发补偿

- **WHEN** 判定为 `MISMATCH` 且规则指定补偿动作 `RevertLevel`
- **THEN** MUST 调用补偿动作一次
- **AND** MUST 留下一条补偿记录

#### Scenario: 补偿本身失败

- **WHEN** 补偿动作抛出异常
- **THEN** 主判定 MUST 仍为 `MISMATCH`（不得被改写为成功）
- **AND** 补偿记录 MUST 标记为失败并保留原因

#### Scenario: 补偿幂等

- **WHEN** 同一幂等键的补偿被再次尝试
- **THEN** MUST NOT 二次执行补偿
- **AND** MUST 返回既有补偿结果

### Requirement: 回查规则与补偿记录必须按租户隔离

相关表 SHALL 启用行级安全；一个租户 MUST NOT 读到他租户的规则或补偿记录。

#### Scenario: 跨租户不可见

- **WHEN** 以租户 A 的上下文查询规则
- **THEN** 结果 MUST NOT 包含租户 B 的规则

#### Scenario: 无租户上下文

- **WHEN** 未设置租户上下文即查询
- **THEN** MUST 返回空，而不是全部租户的数据

### Requirement: 回查与补偿必须留痕并可查

系统 SHALL 把规则变更、判定结果与补偿结果写入审计，并提供查询补偿记录的端点。

#### Scenario: 判定留痕

- **WHEN** 一次动作执行完成
- **THEN** 审计 MUST 包含该动作的判定结论与回读到的实际值

#### Scenario: 未认证访问

- **WHEN** 未携带会话调用规则或补偿端点
- **THEN** MUST 返回 401
