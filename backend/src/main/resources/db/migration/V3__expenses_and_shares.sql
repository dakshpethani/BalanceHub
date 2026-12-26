CREATE TABLE expenses (
    id uuid PRIMARY KEY,
    paid_by uuid NOT NULL REFERENCES users,
    total_paise bigint NOT NULL CHECK (total_paise BETWEEN 1 AND 100000000),
    currency char(3) NOT NULL CHECK (currency='INR'),
    description varchar(200) NOT NULL CHECK (btrim(description)<>''),
    category varchar(20) NOT NULL CHECK (category IN ('FOOD','GROCERIES','RENT','UTILITIES','TRAVEL','ENTERTAINMENT','OTHER')),
    expense_date date NOT NULL,
    split_type varchar(5) NOT NULL CHECK (split_type IN ('EQUAL','EXACT')),
    replacement_of_id uuid REFERENCES expenses,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX expenses_by_payer ON expenses(paid_by,created_at DESC,id DESC);

CREATE TABLE expense_shares (
    id uuid PRIMARY KEY,
    expense_id uuid NOT NULL REFERENCES expenses,
    user_id uuid NOT NULL REFERENCES users,
    pair_id uuid REFERENCES connections,
    amount_paise bigint NOT NULL CHECK (amount_paise BETWEEN 1 AND 100000000),
    status varchar(12) NOT NULL CHECK (status IN ('SELF','PENDING','APPROVED','REJECTED','CANCELLED','REVERSED')),
    decided_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(expense_id,user_id),
    CHECK ((status='SELF')=(pair_id IS NULL))
);
CREATE INDEX shares_by_recipient ON expense_shares(user_id,status,created_at DESC);
CREATE INDEX shares_by_pair ON expense_shares(pair_id,status);
