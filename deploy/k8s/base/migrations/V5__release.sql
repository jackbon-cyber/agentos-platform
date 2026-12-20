-- d:\myproject\agentos-platform\agentos-app\src\main\resources\db\migration\V5__release.sql
-- 制品发布中心：版本、发布记录，均按租户隔离。

CREATE TABLE IF NOT EXISTS agentos.artifact_version (
  id            BIGSERIAL PRIMARY KEY,
  tenant_id     VARCHAR(128) NOT NULL,
  artifact_id   VARCHAR(128) NOT NULL,
  artifact_kind VARCHAR(32)  NOT NULL,
  version       VARCHAR(64)  NOT NULL,
  content_ref   VARCHAR(512) NOT NULL,
  description   TEXT,
  created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT artifact_version_tenant_uk UNIQUE (tenant_id, artifact_id, version)
);

CREATE INDEX IF NOT EXISTS artifact_version_artifact_idx
  ON agentos.artifact_version (tenant_id, artifact_id, created_at DESC);

CREATE TABLE IF NOT EXISTS agentos.release_record (
  id             BIGSERIAL PRIMARY KEY,
  tenant_id      VARCHAR(128) NOT NULL,
  artifact_id    VARCHAR(128) NOT NULL,
  version        VARCHAR(64)  NOT NULL,
  environment    VARCHAR(32)  NOT NULL,
  canary_percent INT          NOT NULL,
  operator       VARCHAR(128) NOT NULL,
  rollback       BOOLEAN      NOT NULL DEFAULT false,
  released_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT release_record_canary_range CHECK (canary_percent BETWEEN 0 AND 100)
);

-- 生效版本 = 该 (制品, 环境) 的最新一条记录，因此按时间倒序建索引。
CREATE INDEX IF NOT EXISTS release_record_env_time_idx
  ON agentos.release_record (tenant_id, artifact_id, environment, released_at DESC, id DESC);

GRANT USAGE, SELECT ON SEQUENCE agentos.artifact_version_id_seq TO agentos_app;
GRANT USAGE, SELECT ON SEQUENCE agentos.release_record_id_seq TO agentos_app;
GRANT SELECT, INSERT ON agentos.artifact_version TO agentos_app;
GRANT SELECT, INSERT ON agentos.release_record TO agentos_app;

ALTER TABLE agentos.artifact_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.artifact_version FORCE ROW LEVEL SECURITY;
ALTER TABLE agentos.release_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE agentos.release_record FORCE ROW LEVEL SECURITY;

CREATE POLICY artifact_version_tenant_policy ON agentos.artifact_version
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

CREATE POLICY release_record_tenant_policy ON agentos.release_record
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
