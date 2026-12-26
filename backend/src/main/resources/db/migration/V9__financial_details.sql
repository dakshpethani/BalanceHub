ALTER TABLE wallet_transactions
    ADD COLUMN category varchar(20) NOT NULL DEFAULT 'OTHER' CHECK (category IN ('FOOD','GROCERIES','RENT','UTILITIES','TRAVEL','ENTERTAINMENT','OTHER')),
    ADD COLUMN fund_source varchar(12) NOT NULL DEFAULT 'UNSPECIFIED' CHECK (fund_source IN ('CASH','BANK','UNSPECIFIED'));

ALTER TABLE settlements ADD COLUMN payment_reference varchar(64),
    ADD COLUMN disputed boolean NOT NULL DEFAULT false,
    ADD COLUMN decision_reason varchar(200),
    ADD CHECK (NOT disputed OR status='REJECTED');
GRANT UPDATE(disputed,decision_reason) ON settlements TO balancehub_app;

CREATE TABLE expense_groups (
    id uuid PRIMARY KEY, owner_id uuid NOT NULL REFERENCES users, name varchar(60) NOT NULL
);
CREATE TABLE group_members (
    group_id uuid REFERENCES expense_groups, user_id uuid REFERENCES users,
    status varchar(10) NOT NULL CHECK(status IN ('INVITED','ACCEPTED','DECLINED','LEFT','REMOVED')),
    PRIMARY KEY(group_id,user_id)
);
CREATE INDEX groups_by_member ON group_members(user_id,status);
CREATE INDEX groups_by_owner ON expense_groups(owner_id);
GRANT SELECT,INSERT ON expense_groups,group_members TO balancehub_app;
GRANT UPDATE(status) ON group_members TO balancehub_app;
ALTER TABLE expenses ADD COLUMN group_id uuid REFERENCES expense_groups;
