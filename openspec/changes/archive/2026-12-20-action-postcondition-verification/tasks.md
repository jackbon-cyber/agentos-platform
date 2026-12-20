# Tasks · 动作后置校验与回查

## 依赖关系

```
T1 ─► T2 ─► T3 ─┬─► T4
                └─► T5
T3 ─► T6
```

## 1. 契约

- [x] 1.1 `agentos-spi`：`PostconditionRule`、`PostconditionVerdict`、`CompensationRecord`
- [x] 1.2 新增错误码 `POSTCONDITION_UNVERIFIED`（422）

## 2. 端口与守卫

- [x] 2.1 `BusinessStateReader`、`ActionCompensator`、`PostconditionRuleRegistry` 三个端口
- [x] 2.2 `ActionPostconditionGuard`：判定顺序 `NOT_CONFIGURED` → `ABSENT` → `MISMATCH` → `VERIFIED`
- [x] 2.3 补偿失败不得改写主判定；重复补偿幂等
- [x] 2.4 守卫单测（一致 / 不符 / 缺失 / 无规则 / 补偿失败 / 补偿幂等）共 7 项

## 3. 存储

- [x] 3.1 `V6__action_postcondition.sql`：`business_state`、`action_postcondition`、`action_compensation`（含 RLS）
- [x] 3.2 `JdbcPostconditionRuleRegistry`、`JdbcBusinessStateReader`、`JdbcActionCompensator`
- [x] 3.3 集成测试：跨租户不可见、无租户上下文返回空、补偿唯一约束（5 项）

## 4. 装配

- [x] 4.1 `ResultVerifier` 保持既有语义；真实回查由守卫完成（见下方偏差说明）
- [x] 4.2 `OntologyActionAdapter` 接入守卫，响应携带判定结论
- [x] 4.3 适配器测试：未配置规则时链路仍然成功并标注 `NOT_CONFIGURED`

### 与提案的偏差

- 4.1 原计划「给 `ResultVerifier` 注入 `presenceCheck`」。实现时改为由
  `ActionPostconditionGuard` 承担回查：`ResultVerifier` 只能看到执行器返回的值，
  拿不到租户、状态键与规则，无法真正回读业务系统。
  引擎骨架（执行 → 验证 → 审计）不变，只是验证的事实来源从「返回值」变成「回读状态」。

## 5. 接口

- [x] 5.1 `ActionGovernanceController`：规则读写（GET / PUT / DELETE）
- [x] 5.2 REST 测试：缺租户 403、规则读写、upsert 覆盖、删除 204/404（共 4 项）

## 6. 界面与端到端

- [x] 6.1 Action Studio：展示判定结论、配置回查规则、查看规则列表
  - 补偿记录尚未在界面展示，见 7.1
- [x] 6.2 前端单测：判定展示、`NOT_CONFIGURED` 不显示为通过、回查失败、规则保存（共 5 项）
- [x] 6.3 Playwright：未配置 → `NOT_CONFIGURED`；配置后一致 → `VERIFIED`；不符 → 422
- [x] 6.4 文档同步（ARCHITECTURE、TESTING、USER_GUIDE、MODULES）

## 7. 遗留

- [ ] 7.1 补偿记录查询端点（当前补偿记录可在库中查看，界面尚未展示）
- [ ] 7.2 接入真实业务系统适配器后，补偿需要真正撤销下游副作用
