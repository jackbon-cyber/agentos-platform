-- d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V6__action_postcondition.sql
-- 动作后置校验：业务状态、回查规则、补偿记录，均按租户隔离。

CREATE TABLE IF NOT EXISTS agentos.business_state (
  id          BIGSERIAL PRIMARY KEY,
  tenant_id   VARCHAR(128) NOT NULL,
  state_key   VARCHAR(256) NOT NULL,
  state_value TEXT,
  updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT business_state_tenant_uk UNIQUE (tenant_id, state_key)
);

CREATE TABLE IF NOT EXISTS agentos.action_postcondition (
  id                  BIGSERIAL PRIMARY KEY,
  tenant_id           VARCHAR(128) NOT NULL,
  action_id           VARCHAR(128) NOT NULL,
  state_key           VARCHAR(256) NOT NULL,
  expected_value      TEXT,
  require_present     BOOLEAN      NOT NULL DEFAULT true,
  compensation_action VARCHAR(128),
  enabled             BOOLEAN      NOT NULL DEFAULT true,
  updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  -- 一个动作在本阶段只有一条规则：多条会让「哪条说了算」变得含糊。
  CONSTRAINT action_postcondition_tenant_uk UNIQUE (tenant_id, action_id)
);

CREATE TABLE IF NOT EXISTS agentos.action_compensation (
  id                  BIGSERIAL PRIMARY KEY,
  tenant_id           VARCHAR(128) NOT NULL,
  action_id           VARCHAR(128) NOT NULL,
  idempotency_key     VARCHAR(128) NOT NULL,
  compensation_action VARCHAR(128) NOT NULL,
  outcome             VARCHAR(32)  NOT NULL,
  detail              TEXT,
  created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  -- 补偿必须幂等：同一幂等键的重复尝试不得二次撤销。
  CONSTRAINT action_compensation_tenant_uk
    UNIQUE (tenant_id, idempotency_key, compensation_action)
);

CREATE INDEX IF NOT EXISTS action_compensation_action_idx
  ON agentos.action_compensation (tenant_id, action_id, created_at DESC);

GRANT USAGE, SELECT ON SEQUENCE agentos.business_state_id_seq TO agentos_app;
GRANT USAGE, SELECT ON SEQUENCE agentos.action_postcondition_id_seq TO agentos_app;
GRANT USAGE, SELECT ON SEQUENCE agentos.action_compensation_id_seq TO agentos_app;

GRANT SELECT, INSERT, UPDATE ON agentos.business_state TO agentos_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON agentos.action_postcondition TO agentos_app;
-- 补偿记录只追加：不改写历史结论。
GRANT SELECT, INSERT ON agentos.action_compensation TO agentos_app;

ALTER TABLE agentos.business_state ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.business_state FORCE ROW LEVEL SECURITY;
ALTER TABLE agentos.action_postcondition ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.action_postcondition FORCE ROW LEVEL SECURITY;
ALTER TABLE agentos.action_compensation ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.action_compensation FORCE ROW LEVEL SECURITY;

CREATE POLICY business_state_tenant_policy ON agentos.business_state
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

CREATE POLICY action_postcondition_tenant_policy ON agentos.action_postcondition
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

CREATE POLICY action_compensation_tenant_policy ON agentos.action_compensation
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
