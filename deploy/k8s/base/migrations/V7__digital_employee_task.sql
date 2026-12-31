// d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V7__digital_employee_task.sql
-- d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V7__digital_employee_task.sql
-- 数字员工任务状态与九步检查点：只追加新表，不改动既有业务表（ADR-0008）。

CREATE TABLE IF NOT EXISTS agentos.digital_employee_task (
  id                BIGSERIAL PRIMARY KEY,
  task_id           VARCHAR(128) NOT NULL,
  tenant_id         VARCHAR(128) NOT NULL,
  customer_code     VARCHAR(128) NOT NULL,
  idempotency_key   VARCHAR(128) NOT NULL,
  status            VARCHAR(64)  NOT NULL,
  checkpoint_step   INT          NOT NULL DEFAULT 0,
  approval_id       VARCHAR(128),
  verification      VARCHAR(64),
  compensation_note TEXT,
  created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT digital_employee_task_tenant_uk UNIQUE (tenant_id, task_id),
  CONSTRAINT digital_employee_task_idem_uk UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX IF NOT EXISTS digital_employee_task_tenant_idx
  ON agentos.digital_employee_task (tenant_id, status, updated_at DESC);

GRANT USAGE, SELECT ON SEQUENCE agentos.digital_employee_task_id_seq TO agentos_app;
GRANT SELECT, INSERT, UPDATE ON agentos.digital_employee_task TO agentos_app;

ALTER TABLE agentos.digital_employee_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.digital_employee_task FORCE ROW LEVEL SECURITY;

CREATE POLICY digital_employee_task_tenant_policy ON agentos.digital_employee_task
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
