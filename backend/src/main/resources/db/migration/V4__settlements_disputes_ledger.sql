CREATE TABLE settlements (
    id uuid PRIMARY KEY,
    pair_id uuid NOT NULL REFERENCES connections,
    sender_id uuid NOT NULL REFERENCES users,
    receiver_id uuid NOT NULL REFERENCES users,
    amount_paise bigint NOT NULL CHECK (amount_paise BETWEEN 1 AND 100000000),
    method varchar(20) NOT NULL CHECK (method IN ('CASH','UPI','BANK_TRANSFER','OTHER')),
    note varchar(250),
    status varchar(12) NOT NULL CHECK (status IN ('PENDING','CONFIRMED','REJECTED','CANCELLED')),
    decided_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (sender_id<>receiver_id)
);
CREATE INDEX settlements_by_pair ON settlements(pair_id,status);
CREATE TABLE disputes (
    id uuid PRIMARY KEY,
    share_id uuid NOT NULL REFERENCES expense_shares,
    opened_by uuid NOT NULL REFERENCES users,
    reason varchar(300) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('OPEN','DISMISS_PENDING','DISMISSED','REVERSED')),
    dismissal_requested_by uuid REFERENCES users,
    resolved_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX open_dispute ON disputes(share_id) WHERE status IN ('OPEN','DISMISS_PENDING');
CREATE TABLE share_corrections (
    id uuid PRIMARY KEY,
    share_id uuid NOT NULL REFERENCES expense_shares,
    requested_by uuid NOT NULL REFERENCES users,
    reason varchar(300) NOT NULL,
    status varchar(12) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    decided_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX active_correction ON share_corrections(share_id) WHERE status IN ('PENDING','APPROVED');

CREATE TABLE ledger_entries (
    id uuid PRIMARY KEY,
    pair_id uuid NOT NULL REFERENCES connections,
    creditor_id uuid NOT NULL REFERENCES users,
    debtor_id uuid NOT NULL REFERENCES users,
    amount_paise bigint NOT NULL CHECK (amount_paise BETWEEN 1 AND 100000000),
    entry_type varchar(20) NOT NULL,
    expense_share_id uuid UNIQUE REFERENCES expense_shares,
    correction_id uuid UNIQUE REFERENCES share_corrections,
    settlement_id uuid UNIQUE REFERENCES settlements,
    reverses_entry_id uuid UNIQUE REFERENCES ledger_entries,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (creditor_id<>debtor_id),
    CHECK (
        (entry_type='EXPENSE' AND expense_share_id IS NOT NULL AND correction_id IS NULL
            AND settlement_id IS NULL AND reverses_entry_id IS NULL)
        OR (entry_type='SHARE_REVERSAL' AND correction_id IS NOT NULL AND reverses_entry_id IS NOT NULL
            AND expense_share_id IS NULL AND settlement_id IS NULL AND reverses_entry_id<>id)
        OR (entry_type='SETTLEMENT' AND settlement_id IS NOT NULL AND expense_share_id IS NULL
            AND correction_id IS NULL AND reverses_entry_id IS NULL)
    )
);
CREATE INDEX ledger_by_pair ON ledger_entries(pair_id,created_at DESC,id DESC);

CREATE FUNCTION prevent_history_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Immutable history';
END;
$$;
CREATE TRIGGER immutable_ledger BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION prevent_history_change();
CREATE TRIGGER immutable_expenses BEFORE UPDATE OR DELETE ON expenses
    FOR EACH ROW EXECUTE FUNCTION prevent_history_change();
CREATE TRIGGER immutable_audit BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_change();
