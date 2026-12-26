CREATE TABLE notifications (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users,
    event_key varchar(200) NOT NULL,
    event_type varchar(64) NOT NULL,
    resource_type varchar(40) NOT NULL,
    resource_id uuid NOT NULL,
    message varchar(300) NOT NULL,
    read_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(user_id,event_key)
);
CREATE INDEX notifications_by_user ON notifications(user_id,read_at,created_at DESC,id DESC);

CREATE TABLE idempotency_keys (
    id uuid PRIMARY KEY,
    actor_id uuid NOT NULL REFERENCES users,
    method varchar(10) NOT NULL,
    route varchar(300) NOT NULL,
    key uuid NOT NULL,
    request_hash varchar(128) NOT NULL,
    response_status integer,
    response_body jsonb,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(actor_id,method,route,key)
);
