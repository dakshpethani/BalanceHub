CREATE TABLE monthly_limits (
    user_id uuid REFERENCES users, period date NOT NULL CHECK(extract(day FROM period)=1),
    category varchar(20) NOT NULL, amount bigint NOT NULL CHECK(amount BETWEEN 0 AND 100000000),
    PRIMARY KEY(user_id,period,category)
);
CREATE TABLE planned_items (
    id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES users, label varchar(100) NOT NULL,
    category varchar(20) NOT NULL, amount bigint NOT NULL CHECK(amount BETWEEN 1 AND 100000000),
    starts date NOT NULL, cadence varchar(10) NOT NULL CHECK(cadence IN ('ONCE','MONTHLY','TEMPLATE')),
    active boolean NOT NULL DEFAULT true
);
CREATE INDEX plans_by_user ON planned_items(user_id,starts) WHERE active;
CREATE TABLE plan_receipts (
    item_id uuid REFERENCES planned_items, period date NOT NULL, transaction_id uuid UNIQUE NOT NULL REFERENCES wallet_transactions,
    PRIMARY KEY(item_id,period)
);
GRANT SELECT,INSERT ON monthly_limits,planned_items,plan_receipts TO balancehub_app;
GRANT UPDATE(amount) ON monthly_limits TO balancehub_app;
GRANT UPDATE(active) ON planned_items TO balancehub_app;
