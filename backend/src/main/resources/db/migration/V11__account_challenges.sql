ALTER TABLE users ADD COLUMN email_verified_at timestamptz;

CREATE TABLE account_challenges (
    user_id uuid NOT NULL REFERENCES users(id),
    purpose varchar(10) NOT NULL CHECK (purpose IN ('VERIFY','RESET')),
    token_hash char(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    PRIMARY KEY (user_id,purpose)
);

GRANT SELECT, INSERT ON account_challenges TO balancehub_app;
GRANT UPDATE(token_hash,expires_at,used_at) ON account_challenges TO balancehub_app;
GRANT UPDATE(email_verified_at,password_hash) ON users TO balancehub_app;
