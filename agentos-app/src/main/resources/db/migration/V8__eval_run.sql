-- d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V8__eval_run.sql
-- EvalLab 评估运行持久化：只追加新表，不改动既有业务表（ADR-0008）。
-- results_json 保存单次运行的样本明细 JSON 数组；运行记录不可变、不更新。

CREATE TABLE IF NOT EXISTS agentos.eval_run (
  id            BIGSERIAL PRIMARY KEY,
  tenant_id     VARCHAR(128) NOT NULL,
  run_id        VARCHAR(64)  NOT NULL,
  created_at    TIMESTAMPTZ  NOT NULL,
  total         INT          NOT NULL,
  passed        INT          NOT NULL,
  storage_mode  VARCHAR(32)  NOT NULL,
  results_json  JSONB        NOT NULL,
  CONSTRAINT eval_run_tenant_uk UNIQUE (tenant_id, run_id)
);

CREATE INDEX IF NOT EXISTS eval_run_tenant_time_idx
  ON agentos.eval_run (tenant_id, created_at DESC, id DESC);

GRANT USAGE, SELECT ON SEQUENCE agentos.eval_run_id_seq TO agentos_app;
GRANT SELECT, INSERT ON agentos.eval_run TO agentos_app;

ALTER TABLE agentos.eval_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.eval_run FORCE ROW LEVEL SECURITY;

CREATE POLICY eval_run_tenant_policy ON agentos.eval_run
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
