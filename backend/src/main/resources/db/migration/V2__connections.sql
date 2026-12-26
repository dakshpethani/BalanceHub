CREATE TABLE connections (
    id uuid PRIMARY KEY,
    user_low_id uuid NOT NULL REFERENCES users(id),
    user_high_id uuid NOT NULL REFERENCES users(id),
    requested_by uuid NOT NULL REFERENCES users(id),
    status varchar(16) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','REJECTED','CANCELLED','REMOVED')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (user_low_id, user_high_id),
    CHECK (user_low_id < user_high_id AND requested_by IN (user_low_id, user_high_id))
);
CREATE INDEX connection_low ON connections(user_low_id,status,created_at DESC,id DESC);
CREATE INDEX connection_high ON connections(user_high_id,status,created_at DESC,id DESC);

-- Re-invitations reuse the pair row. Keep the transition history from the first request.
CREATE TABLE audit_logs (
    id uuid PRIMARY KEY,
    actor_id uuid REFERENCES users(id),
    action varchar(64) NOT NULL,
    resource_type varchar(40) NOT NULL,
    resource_id uuid NOT NULL,
    safe_details jsonb NOT NULL DEFAULT '{}',
    request_id varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX audit_resource ON audit_logs(resource_type,resource_id,created_at DESC);
