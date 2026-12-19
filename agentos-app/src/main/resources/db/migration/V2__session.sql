-- 登录会话的共享存储：让多副本部署共享同一份会话与登出状态。
--
-- 为什么不启用行级安全（与 idempotency_record 的刻意差异）：
-- 登录发生在「还不知道租户」的时刻，认证查询必须先于租户上下文。
-- 若套用 app.tenant_id 策略，就会出现「登录成功、下一个请求却查不到会话」的怪现象。
-- 会话表因此以 token 主键访问，租户隔离由 token 的秘密性 + 应用层推导保证。

CREATE TABLE IF NOT EXISTS agentos.session (
  token        VARCHAR(128) PRIMARY KEY,
  user_id      VARCHAR(128) NOT NULL,
  workspace_id VARCHAR(128) NOT NULL,
  role         VARCHAR(64)  NOT NULL,
  provider     VARCHAR(32)  NOT NULL,
  tenant_id    VARCHAR(128) NOT NULL,
  expires_at   TIMESTAMPTZ  NOT NULL,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 停用账号要按用户批量撤销，避免全表扫描。
CREATE INDEX IF NOT EXISTS session_user_id_idx ON agentos.session (user_id);

-- 惰性清理与过期判断都按 expires_at 过滤。
CREATE INDEX IF NOT EXISTS session_expires_at_idx ON agentos.session (expires_at);

-- 撤销记录：登出 / 停用后即使会话行被并发重写，也必须保持「不可用」。
CREATE TABLE IF NOT EXISTS agentos.session_revocation (
  token      VARCHAR(128) PRIMARY KEY,
  user_id    VARCHAR(128),
  revoked_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS session_revocation_user_id_idx
  ON agentos.session_revocation (user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON agentos.session TO agentos_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON agentos.session_revocation TO agentos_app;
