-- 审计轨迹：动作与治理事件的追加式记录。
--
-- 为什么必须持久化：现有内存审计重启即丢、多副本互不可见，
-- 而审计是事后追责的唯一依据。
--
-- 为什么只授予 SELECT/INSERT：
-- 可修改或删除的审计记录在审计意义上不可信，权限层面就该堵死。

CREATE TABLE IF NOT EXISTS agentos.audit_event (
  id          BIGSERIAL PRIMARY KEY,
  tenant_id   VARCHAR(128) NOT NULL,
  actor       VARCHAR(128) NOT NULL,
  action      VARCHAR(64)  NOT NULL,
  target      VARCHAR(256),
  result      VARCHAR(32)  NOT NULL,
  detail      TEXT,
  occurred_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 检索按租户 + 时间倒序，复合索引避免排序与过滤各扫一遍。
CREATE INDEX IF NOT EXISTS audit_event_tenant_time_idx
  ON agentos.audit_event (tenant_id, occurred_at DESC);

-- 按目标追溯「这个对象被动过什么」。
CREATE INDEX IF NOT EXISTS audit_event_target_idx
  ON agentos.audit_event (target);

-- 序列由应用角色使用，否则插入会因 nextval 权限失败。
GRANT USAGE, SELECT ON SEQUENCE agentos.audit_event_id_seq TO agentos_app;
GRANT SELECT, INSERT ON agentos.audit_event TO agentos_app;

-- 行级安全：应用层忘记拼 tenant_id 时，数据库仍是最后防线。
ALTER TABLE agentos.audit_event ENABLE ROW LEVEL SECURITY;

-- FORCE 让表属主也受策略约束，否则以属主身份连接时策略完全不生效。
ALTER TABLE agentos.audit_event FORCE ROW LEVEL SECURITY;

-- current_setting(..., true) 在未设置时返回 NULL：
-- 策略因此不匹配任何行，得到空结果而不是全部租户的数据。
CREATE POLICY audit_event_tenant_policy ON agentos.audit_event
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
