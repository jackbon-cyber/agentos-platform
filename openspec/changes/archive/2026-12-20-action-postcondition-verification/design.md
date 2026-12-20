# Design · 动作后置校验与回查

## 为什么在桥接层做，而不是改上游 `ActionEngine`

`ActionEngine` 已经有正确的骨架：`executor → verifier → audit`，验证失败会返回 `VERIFICATION_FAILED`。
它缺的不是流程，而是两样只有业务侧才知道的东西：**回读哪个状态**、**失败时补偿什么**。

因此本阶段不修改上游引擎，而是在 `OntologyActionAdapter` 与引擎之间加一层守卫，
并把真正带业务语义的 `ResultVerifier` 注入引擎。这样：
- 上游的治理顺序（前置 → 风险 → 审批 → 执行 → 验证 → 审计）保持不变；
- 回查规则、补偿、审计全部落在 AgentOS 自己的可测试代码里。

## 组件

```
OntologyActionAdapter
  → ActionPostconditionGuard          后置校验与补偿编排
       ├─ PostconditionRuleRegistry   规则来源（本阶段 JDBC）
       ├─ BusinessStateReader         回读真实业务状态
       ├─ ResultVerifier              判定期望与实际
       └─ ActionCompensator           失败补偿
  → ActionEngine（executor → verifier → audit）
```

| 类型 | 职责 |
|---|---|
| `PostconditionRule` | 回查规则：动作、状态键、期望值、是否必须存在、补偿动作 |
| `BusinessStateReader` | 端口：按租户 + 状态键读取业务状态；返回 `Optional` 以区分「不存在」与「为空」 |
| `ActionCompensator` | 端口：执行补偿并返回记录；必须幂等 |
| `PostconditionVerdict` | 判定结果：`VERIFIED` / `MISMATCH` / `ABSENT` / `NOT_CONFIGURED` |

## 判定顺序

```
1. 认证与参数校验（既有）
2. 前置 → 幂等（既有校验链）
3. 动作执行
4. 读取该动作的回查规则
   - 无规则 → NOT_CONFIGURED（显式标注，不得谎报为已验证）
5. 按规则回读业务状态
   - 读不到且要求存在 → ABSENT → 补偿
   - 读得到但与期望不符 → MISMATCH → 补偿
   - 一致 → VERIFIED
6. 写审计：动作、规则、实际值、判定、补偿结果
```

**为什么无规则时仍然是「成功但标注未校验」，而不是失败**：
今天所有动作都没有规则，直接判失败会让既有链路全断。
但必须把 `NOT_CONFIGURED` 显式回给调用方与审计，
否则「没校验」会被读成「校验通过」——这正是 R2 描述的问题。

## 数据库设计

```sql
CREATE TABLE agentos.business_state (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  state_key VARCHAR(256) NOT NULL,
  state_value TEXT,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT business_state_uk UNIQUE (tenant_id, state_key)
);

CREATE TABLE agentos.action_postcondition (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  action_id VARCHAR(128) NOT NULL,
  state_key VARCHAR(256) NOT NULL,
  expected_value TEXT,
  require_present BOOLEAN NOT NULL DEFAULT true,
  compensation_action VARCHAR(128),
  enabled BOOLEAN NOT NULL DEFAULT true,
  CONSTRAINT action_postcondition_uk UNIQUE (tenant_id, action_id)
);

CREATE TABLE agentos.action_compensation (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  action_id VARCHAR(128) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  compensation_action VARCHAR(128) NOT NULL,
  outcome VARCHAR(32) NOT NULL,
  detail TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

三张表都启用 `ENABLE`/`FORCE ROW LEVEL SECURITY`，策略条件为
`tenant_id = current_setting('app.tenant_id', true)`。

**为什么 `action_postcondition` 以 `(tenant_id, action_id)` 唯一**：
一个动作在本阶段只有一条回查规则；多条会让「到底哪条说了算」变得含糊。
多规则（按环境、按对象类型）留给后续，届时需要显式的优先级字段。
**为什么补偿记录单独一张表而不是塞进审计**：审计是只读流水，
补偿需要能按幂等键查重，必须具备唯一性语义。

## 补偿的幂等性

补偿记录以 `(tenant_id, idempotency_key, compensation_action)` 唯一。
重复补偿尝试命中唯一约束时视为「已补偿」，返回既有结果而不是再执行一次。
这是 AT/TCC 里 Cancel 必须幂等的同一要求：网络重试不能导致二次撤销。

## 错误处理

| 场景 | 错误码 | HTTP |
|---|---|---|
| 回查不符 | `POSTCONDITION_UNVERIFIED` | 422 |
| 状态缺失且要求存在 | `POSTCONDITION_UNVERIFIED` | 422 |
| 规则不存在 | 不报错，判定 `NOT_CONFIGURED` | 200 |
| 回读失败（数据库/下游异常） | `UPSTREAM_FAILURE` | 502 |
| 未认证 | `UNAUTHORIZED` | 401 |

补偿失败**不改变**主错误码：响应与审计同时带上补偿结果，
因为「动作失败」与「补偿也失败」是两个都必须被看到的结论。

## 测试策略

- 守卫单测：无规则 → `NOT_CONFIGURED`；一致 → `VERIFIED`；不符 → `MISMATCH` 且补偿被调用一次；
  缺失 → `ABSENT`；补偿抛错 → 主判定不丢失、补偿结果被记录；重复补偿幂等。
- 存储集成（真实 PostgreSQL）：RLS 跨租户不可见、无租户上下文返回空、补偿唯一约束。
- REST：未认证 401、规则读写、执行后查询补偿记录。
- Playwright：配置规则 → 执行动作 → 界面显示已校验；制造不符 → 显示未通过与补偿记录。
