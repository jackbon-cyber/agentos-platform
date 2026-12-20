-- 技能库：模型可加载的技能内容。
--
-- 为什么内容单独成表而不是写死在代码里：
-- 技能会在不重新发布的情况下演进，代码内硬编码会让每次调整都变成一次发版。
--
-- 为什么带 tenant_id：技能内容会进入模型上下文，
-- 跨租户串用等同于把一家的提示词交给另一家。

CREATE TABLE IF NOT EXISTS agentos.agent_skill (
  skill_id          VARCHAR(128) PRIMARY KEY,
  skill_name        VARCHAR(256) NOT NULL,
  skill_description VARCHAR(1024),
  skill_content     TEXT,
  tenant_id         VARCHAR(128) NOT NULL,
  created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 加载按租户过滤，避免全表扫描。
CREATE INDEX IF NOT EXISTS agent_skill_tenant_id_idx ON agentos.agent_skill (tenant_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON agentos.agent_skill TO agentos_app;
