-- One private wallet per user, including registrations outside the web application.
CREATE TABLE wallets (
    user_id uuid PRIMARY KEY REFERENCES users(id),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE FUNCTION provision_wallet() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO wallets(user_id) VALUES (NEW.id);
    RETURN NEW;
END;
$$;
CREATE TRIGGER provision_wallet_after_registration AFTER INSERT ON users
    FOR EACH ROW EXECUTE FUNCTION provision_wallet();

INSERT INTO wallets(user_id) SELECT id FROM users;

CREATE TABLE wallet_transactions (
    id uuid PRIMARY KEY,
    wallet_id uuid NOT NULL REFERENCES wallets(user_id),
    kind varchar(24) NOT NULL,
    amount_paise bigint NOT NULL CHECK (amount_paise BETWEEN 1 AND 100000000),
    description varchar(200) NOT NULL CHECK (btrim(description)<>''),
    expense_id uuid UNIQUE REFERENCES expenses(id),
    settlement_id uuid REFERENCES settlements(id),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(wallet_id, settlement_id),
    CHECK (
        (kind IN ('OPENING','CASH_IN','CASH_OUT','PERSONAL_EXPENSE')
            AND expense_id IS NULL AND settlement_id IS NULL)
        OR (kind='SHARED_EXPENSE' AND expense_id IS NOT NULL AND settlement_id IS NULL)
        OR (kind IN ('SETTLEMENT_SENT','SETTLEMENT_RECEIVED')
            AND settlement_id IS NOT NULL AND expense_id IS NULL)
    )
);
CREATE UNIQUE INDEX wallet_opening_once ON wallet_transactions(wallet_id) WHERE kind='OPENING';
CREATE INDEX wallet_history ON wallet_transactions(wallet_id,created_at DESC,id DESC);
CREATE TRIGGER immutable_wallet_transactions BEFORE UPDATE OR DELETE ON wallet_transactions
    FOR EACH ROW EXECUTE FUNCTION prevent_history_change();
