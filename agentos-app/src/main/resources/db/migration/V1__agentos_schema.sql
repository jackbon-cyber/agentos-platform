-- d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V1__agentos_schema.sql

-- AgentOS 使用独立 schema：与上游共用同一个 PostgreSQL 实例，
-- 但不与 platform-* 的表混在一起，避免迁移脚本与表名冲突。
CREATE SCHEMA IF NOT EXISTS agentos;

-- 应用角色：不能是超级用户，也不能拥有表。
-- 为什么必须如此：PostgreSQL 中超级用户与表属主默认绕过行级安全策略，
-- 若应用直接以 postgres 连接，「启用了 RLS」只是一句空话。
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'agentos_app') THEN
    CREATE ROLE agentos_app LOGIN PASSWORD 'agentos_app';
  END IF;
END
$$;

GRANT USAGE ON SCHEMA agentos TO agentos_app;

-- 幂等记录：带副作用的动作一旦重复执行不可撤销，因此必须持久化。
-- 唯一约束按租户前缀：不同租户使用相同幂等键是合法的。
CREATE TABLE IF NOT EXISTS agentos.idempotency_record (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(128) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  action_id VARCHAR(128) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT idempotency_record_tenant_key_uk UNIQUE (tenant_id, idempotency_key)
);

-- 序列由应用角色使用，否则插入会因 nextval 权限失败。
GRANT USAGE, SELECT ON SEQUENCE agentos.idempotency_record_id_seq TO agentos_app;
GRANT SELECT, INSERT ON agentos.idempotency_record TO agentos_app;

-- 行级安全：即使应用层忘记拼 tenant_id 条件，数据库也不会跨租户泄漏。
ALTER TABLE agentos.idempotency_record ENABLE ROW LEVEL SECURITY;

-- FORCE 让表属主也受策略约束；否则以属主身份连接时策略完全不生效。
ALTER TABLE agentos.idempotency_record FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS idempotency_tenant_isolation ON agentos.idempotency_record;
CREATE POLICY idempotency_tenant_isolation ON agentos.idempotency_record
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

CREATE INDEX IF NOT EXISTS idempotency_record_created_at_idx
  ON agentos.idempotency_record (created_at);
