-- Support per-account change checks without scanning unrelated audit or notification rows.
CREATE INDEX audit_by_actor ON audit_logs(actor_id);
CREATE INDEX notification_inbox ON notifications(user_id,created_at DESC,id DESC);
