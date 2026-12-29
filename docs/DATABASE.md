# PostgreSQL data model and migration plan

## 2026-12-29 · V15 mail outcomes

The authorized Windows upgrade restored a fresh DPAPI backup into disposable PostgreSQL 17 before applying V15. All 22 existing application tables matched the baseline, including financial totals. All 15 packaged and source checksums, restricted roles, triggers and the runtime guard passed.

Account delivery now tracks status, acceptance time and a restricted failure category. Completed legacy jobs with no known result remain UNKNOWN. The worker looks up the active recipient from users. Password changes enqueue a separate security notice. Notifications track email status and failure separately from their in-app state. ACCEPTED means the transport accepted submission. Only the recipient can confirm inbox receipt.

## 2026-12-27 · Preserved database V14 upgrade

Owner-authorized local upgrade completed on 2026-12-27. The preserved balancehub database on PostgreSQL 17.12, balancehub-db, balancehub_data, 127.0.0.1:5435 had V1 through V10 only. The new guard referenced account_challenges before V11 had run. All ten required security and delivery objects were absent. The read-only startup check blocked V10 with all four pending script names and all ten missing objects. The dedicated --migrate process applied V11 account_challenges, V12 account_rate_limits, V13 account_delivery_and_session_cleanup and V14 notification_email as balancehub_migration. No existing SQL file changed.

Fresh full backup backups/balancehub-v10-20261227T080041902Z.dump.dpapi (126246 bytes, Windows CurrentUser DPAPI) was decrypted and restored into a disposable PostgreSQL 17 instance before the live upgrade. Rehearsal and live comparisons matched row counts and sorted record digests across all 20 original application tables, excluding only new columns. Expense, share, settlement, ledger and wallet amount totals matched in paise. Live checks found 4 users, 27 ledger entries and 32 wallet transactions. All 14 Flyway checksums match packaged and source SQL with zero failed or pending entries. All 23 public tables and four public functions belong to balancehub_migration. Both cleanup functions have fixed search paths and no PUBLIC execution. Six security triggers and the complete runtimeDatabaseGuard passed using balancehub_app. No runtime DDL or direct DELETE grant.

See [local startup and migration](LOCAL_DEV_DOCKER.md) for the split between preflight and migration.


## 2026-12-27 · Registered email delivery

V14 adds users.activity_email_since and notifications.email_due_at, email_attempts and emailed_at. Existing rows are not backfilled. New notifications use the existing unique (user_id,event_key) constraint and become eligible after commit. An opt-in timestamp prevents replay on enable or re-enable. The due index covers unread rows below the attempt limit. Successful submission clears the due time. No new ledger or wallet writes are required.

Workers claim one row at a time with an atomic UPDATE and SKIP LOCKED. A two-minute lease permits recovery after interruption. Three attempts maximum within 24 hours. SMTP may duplicate a message if the worker fails after acceptance but before recording success. Resend uses a stable notification ID for retries.

## 2026-12-27 · Account security

V13 adds account_delivery. Each address digest and purpose has at most one row. The verification actor is required for verify and null for reset. A new request replaces the request UUID and resets its attempt counter. Pending work is eligible for 15 minutes. Claims commit a new challenge digest and lease before the network call. The SMTP worker checks a matching active account created before the request and rechecks the verification actor. The queue contains no raw codes or plaintext addresses. Digests are still sensitive. Confirmation cancels outstanding verification work and a password reset cancels both purposes.

Every minute, prune_account_records removes up to 250 expired refresh chain heads and 250 aged delivery rows. A predecessor must disappear before its successor is eligible. Subsequent runs advance long chains. Revoked but unexpired rows remain for replay detection. Cleanup also invokes the existing V12 limit pruning function. No financial history is affected.

## 2026-12-26 · Verification and recovery

V12 adds account_rate_limits keyed by a SHA-256 digest of the purpose/address or operation/IP. PostgreSQL atomically advances attempts within a fixed 15-minute window. Expired rows are pruned in batches of at most 32 on limit checks. These records are independent of account challenges and the ledger.

## 2026-12-26 · Account recovery development branch

V11 adds nullable users.email_verified_at and account_challenges keyed by (user_id, purpose). VERIFY and RESET each keep one unique SHA-256 digest, expiration and consumption timestamp per user. Resending replaces the previous digest. Existing users remain unverified. No financial rows change. Apply only to disposable databases.

**BalanceHub: Collaborative Expense Management System**

V9 and V10 have been applied locally after isolated rehearsal. Existing records retain OTHER and UNSPECIFIED defaults. Only planning limits, plan activation and membership state get new mutable grants. Settlement decision columns are writable alongside existing status fields. All new objects belong to balancehub_migration.

V1–V14 are applied locally. V4 preserves UPI as historical method metadata. No payment integration tables were found. Preserve all settlement rows and migration checksums. Next migration number is V11. Review grants and recovery before any upgrade.

Database: **balancehub**. PostgreSQL major: 17. Docker service postgres, container balancehub-db, host port 5435/internal 5432, maintenance role balancehub_admin, migrator balancehub_migration, runtime balancehub_app. Data volume balancehub_data under Compose project. See LOCAL_DEV_DOCKER.md. MP-005 applied V1__users_and_sessions.sql. MP-006 adds connections and audit_logs in V2. A partial unique index permits one unrevoked refresh row per family. MP-007 introduces V3 through V5. MP-008 uses the V3-V5 tables for approvals and dashboard reads. Approval locks the canonical pair before the conditional pending-share update. A unique share reference protects the immutable ledger. Decision state, ledger, notification, audit and replay result commit together. Dashboard reads use a repeatable-read snapshot and sum positive and negative pair nets separately with exact integers. MP-009 reuses the existing V4 and V5 tables. Under the connection lock, declarations deduct same-direction pending reservations from available debt. Confirmation locks the settlement after the pair, checks the latest posted debt and inserts one SETTLEMENT entry with sender as creditor and receiver as debtor. Status, ledger, audit, notification and replay response share a transaction. Cancellation and rejection only release the reservation and record the decision.

## Conventions

UUID PK generated by app or gen_random_uuid() consistently; snake_case names; timestamptz for audit times, date for expense date; bigint for paise; varchar/text with explicit maximum application and DB checks where useful. Foreign keys use ON DELETE RESTRICT/NO ACTION for financial history. Disable hard delete of financial users; account lifecycle and legal retention are owner-approved future policy. Set Hibernate ddl-auto=validate. Use Flyway, not init.sql, for application schema. Add indexes based on query paths, not every column. Use unique constraints/partial unique indexes alongside transactional locking.

All tables include created_at timestamptz NOT NULL DEFAULT now() unless explicitly omitted; mutable ones also updated_at timestamptz NOT NULL, updated in service. Explicit documented enum values via varchar + CHECK; avoid incompatible PostgreSQL enum migration complexity. Fields listed NOT NULL by default unless marked ?. Constraints marked service are cross-row invariants that ordinary CHECK cannot enforce.

## MVP entities

| Table | Fields / key constraints |
|---|---|
| users | id UUID PK; email varchar(254) normalized lower-case unique; display_name varchar(80); password_hash varchar(255); status ACTIVE/DEACTIVATED; created_at, updated_at. No private profile exposure. |
| refresh_sessions | id UUID PK; user_id FK users; token_hash varchar(128) UNIQUE; family_id UUID; expires_at; revoked_at?; replaced_by_id? self FK; created_at. Rotate atomically; revoke family on reuse. |
| connections | id UUID PK; user_low_id, user_high_id FK users; requested_by FK users; status PENDING/ACCEPTED/REJECTED/CANCELLED/REMOVED; created_at, updated_at; UNIQUE(user_low_id,user_high_id); CHECK(low < high AND requested_by in pair). |
| expenses | id UUID PK; paid_by FK users; total_paise BIGINT CHECK(1..100000000); currency char(3) CHECK INR; description varchar(200); category FOOD/GROCERIES/RENT/UTILITIES/TRAVEL/ENTERTAINMENT/OTHER; expense_date date; split_type EQUAL/EXACT; replacement_of_id? FK expenses; created_at. Immutable once created. |
| expense_shares | id UUID PK; expense_id FK expenses; user_id FK users; pair_id? FK connections (null only for SELF); amount_paise BIGINT CHECK(1..100000000); status SELF/PENDING/APPROVED/REJECTED/CANCELLED/REVERSED; decided_at?; created_at, updated_at; UNIQUE(expense_id,user_id); CHECK((status='SELF') = (pair_id IS NULL)). |
| settlements | id UUID PK; pair_id FK connections; sender_id, receiver_id FK users; amount_paise BIGINT CHECK(1..100000000); method CASH/UPI/BANK_TRANSFER/OTHER; note? varchar(250); status PENDING/CONFIRMED/REJECTED/CANCELLED; decided_at?; created_at, updated_at; CHECK(sender_id <> receiver_id). |
| disputes | id UUID PK; share_id FK expense_shares; opened_by FK users; reason varchar(300); status OPEN/DISMISS_PENDING/DISMISSED/REVERSED; dismissal_requested_by? FK users; resolved_at?; created_at, updated_at; partial UNIQUE(share_id) WHERE status IN ('OPEN','DISMISS_PENDING'). |
| share_corrections | id UUID PK; share_id FK expense_shares; requested_by FK users; reason varchar(300); status PENDING/APPROVED/REJECTED/CANCELLED; decided_at?; created_at, updated_at; partial UNIQUE(share_id) WHERE status IN ('PENDING','APPROVED') (one accepted reversal ever). |
| ledger_entries | id UUID PK; pair_id FK connections; creditor_id, debtor_id FK users; amount_paise BIGINT CHECK(1..100000000); entry_type EXPENSE/SHARE_REVERSAL/SETTLEMENT; expense_share_id? FK expense_shares; correction_id? FK share_corrections; settlement_id? FK settlements; reverses_entry_id? FK ledger_entries; created_at; CHECK(creditor_id <> debtor_id); typed reference checks below. Append-only. |
| notifications | id UUID PK; user_id FK users; event_key varchar(200); event_type varchar(64); resource_type varchar(40); resource_id UUID; message varchar(300) (safe summary); read_at?; created_at; UNIQUE(user_id,event_key). |
| audit_logs | id UUID PK; actor_id? FK users; action varchar(64); resource_type varchar(40); resource_id UUID; safe_details jsonb default '{}'; request_id varchar(100); created_at. No raw credentials, tokens or sensitive payloads. Append-only. |
| idempotency_keys | id UUID PK; actor_id FK users; method varchar(10); route varchar(300); key UUID; request_hash varchar(128); response_status? integer; response_body? jsonb; created_at; UNIQUE(actor_id,method,route,key). No unauthenticated auth requests or secrets cached. Full completed money responses retained; no expiry in MVP. |

### Ledger reference checks

Use CHECK that exactly the following column combinations exist:
- EXPENSE: expense_share_id NOT NULL; correction_id, settlement_id, reverses_entry_id NULL.
- SHARE_REVERSAL: correction_id and reverses_entry_id NOT NULL; expense_share_id, settlement_id NULL.
- SETTLEMENT: settlement_id NOT NULL; expense_share_id, correction_id, reverses_entry_id NULL.
Unique indexes on each non-null expense_share_id, correction_id, settlement_id, reverses_entry_id. Services verify reversal matches original share entry, reverse pair/direction/amount, status and correction approval. Pair membership and related references must match exactly; enforce through service transaction and, where feasible, composite FK or trigger after review. DB user for application runtime should not have UPDATE/DELETE on ledger/audit in production. Migration user separate.

### Relationship diagram

```mermaid
erDiagram
  USERS ||--o{ REFRESH_SESSIONS : owns
  USERS ||--o{ CONNECTIONS : low
  USERS ||--o{ CONNECTIONS : high
  USERS ||--o{ EXPENSES : pays
  EXPENSES ||--|{ EXPENSE_SHARES : allocates
  USERS ||--o{ EXPENSE_SHARES : receives
  CONNECTIONS o|--o{ EXPENSE_SHARES : scopes
  CONNECTIONS ||--o{ SETTLEMENTS : scopes
  EXPENSE_SHARES ||--o{ DISPUTES : challenges
  EXPENSE_SHARES ||--o{ SHARE_CORRECTIONS : corrects
  CONNECTIONS ||--o{ LEDGER_ENTRIES : accounts
  EXPENSE_SHARES o|--o| LEDGER_ENTRIES : expense_post
  SHARE_CORRECTIONS o|--o| LEDGER_ENTRIES : reversal_post
  SETTLEMENTS o|--o| LEDGER_ENTRIES : payment_post
  USERS ||--o{ NOTIFICATIONS : receives
  USERS ||--o{ IDEMPOTENCY_KEYS : requests
```

## Query indexes

- connections(user_low_id,status), connections(user_high_id,status)
- expenses(paid_by, created_at DESC,id DESC)
- expense_shares(user_id,status,created_at DESC,id DESC); (pair_id, status)
- settlements(pair_id,status,created_at DESC,id DESC), (receiver_id,status,created_at DESC,id DESC), (sender_id,created_at DESC,id DESC)
- ledger_entries(pair_id,created_at DESC,id DESC), (creditor_id,created_at DESC,id DESC), (debtor_id,created_at DESC,id DESC)
- notifications(user_id,created_at DESC,id DESC), unread lookup (user_id,read_at,created_at DESC,id DESC)
- refresh_sessions(user_id, family_id), audit_logs(resource_type,resource_id,created_at DESC)
- disputes(share_id), share_corrections(share_id) via partial unique and extra if needed. Foreign key columns often need indexes; inspect EXPLAIN before adding.

## Queries and transactions

Example pair balance for authenticated :me and authorized :pair_id (bind parameters, query scoped by membership):
```sql
SELECT COALESCE(SUM(CASE WHEN l.creditor_id = :me THEN l.amount_paise
                         WHEN l.debtor_id = :me THEN -l.amount_paise
                         ELSE 0 END), 0) AS balance_paise
FROM connections c LEFT JOIN ledger_entries l ON l.pair_id = c.id
WHERE c.id = :pair_id AND :me IN (c.user_low_id,c.user_high_id);
```
Do an explicit authorization/not-found check or group by c.id so missing pair is not mistaken for a valid zero balance. Use same snapshot for combined dashboard. Use numeric aggregation and checked conversion/serialization. For all posted pair=0 global sum by user invariant. Fetch history from relevant expense/settlement/share rows and posted events, stable keyset (created_at,id) descending; never expose unselected share details. Derive expense display status from own/payer's accessible shares.

Lock connection row FOR UPDATE before approving/cancelling shares, creating/deciding settlement, dispute/correction operations or removing pair. Check connection status, actor and references inside transaction. For expense creation lock every relevant pair in ascending (low,high) order, insert expense and all shares, audit, notifications. Use SELECT FOR UPDATE with pessimistic JPA lock or native SQL; unique constraint errors mapped to typed conflicts. Commit writes and idempotency record together. No cached balance table in MVP.

## Migration plan (only execute new version files, never rewrite applied migration)

1. V1__users_and_sessions.sql: users, refresh_sessions. Validate normalized emails and status.
2. V2__connections.sql: pair constraints, indexes and audit_logs. The first invitation and every transition write an audit row within the pair transaction. Lock the canonical pair on changes.
3. V3__expenses_and_shares.sql: expense/share constraints and query indexes.
4. V4__settlements_disputes_ledger.sql: settlement, disputes, share_corrections, ledger strict checks, unique references.
5. V5__notifications_idempotency.sql: notifications and idempotency. Reuse audit_logs from V2.
6. V6__personal_wallets.sql creates wallets and wallet_transactions.
7. V7__sync_indexes.sql indexes audit_logs(actor_id) and notifications(user_id,created_at DESC,id DESC) for private change checks and inbox pagination.
8. V8 runtime privileges and wallet immutability trigger. Follow [database security](DATABASE_SECURITY.md) for the required pre-migration transfer of existing objects and Flyway history. Review explicit grants for every new object.
9. V9__financial_details.sql adds wallet category and fund_source, settlement payment_reference, disputed and decision_reason, expense_groups, group_members with a group/user primary key and expenses.group_id. Disputes require a rejected status.
10. V10__planning.sql adds monthly_limits keyed by user, month and category, planned_items with an active-user index and plan_receipts keyed by item and period with a unique wallet transaction. Serialize scheduled recording on the item and wallet. The receipt and debit commit together.
   
Migrate/test in clean test DB, then validate on existing non-production DB from prior version. Before production migration backup and rehearse recovery. No DROP without explicit approval. Use migration role with DDL, runtime role least privilege. Do not place secrets in SQL. Local optional demo seed only via dev profile or explicit script; synthetic accounts only.

## Private cash history (V6)

wallets.user_id is the primary key and references users. V6 backfills existing users without importing financial history. An AFTER INSERT trigger provisions new accounts. wallet_transactions has UUID id, wallet_id FK, kind, positive BIGINT amount_paise (1–100000000), description, nullable expense_id and settlement_id FKs, and created_at. Source checks and unique indexes allow one opening per wallet, one debit per expense and one payment record per wallet and settlement. The history trigger rejects updates and deletes. Pagination follows (wallet_id, created_at DESC, id DESC).

Lock the actor's wallet row before checking available funds and appending. Shared commands acquire connection locks first. PostgreSQL SUM(bigint) and Java BigInteger preserve exact totals. No cached balance column.

## MP-010 correction transactions

V4 already provides the tables and unique references. No additional migration. Lock the authorized connection then reread and lock the share. A correction approval copies the original EXPENSE amount from the same share and pair, swaps creditor and debtor and references the original immutable row. Require one matching row. The share becomes REVERSED and any open or dismissal-pending dispute resolves atomically with audit, notification and replay records. Never update wallet entries or confirmed settlements.

## MP-011 synchronization

No replicated debts or balance tables. Connection transitions now persist the counterparty notification alongside the audit row. The indexed change query counts the actor's audit rows, incoming notification rows and private wallet entries in one PostgreSQL snapshot, plus unread count. Committed inserts remain detectable even if transactions commit out of timestamp order. Cost scales with the actor's history. V7 adds indexes only and does not manufacture historical alerts.

## MP-013 recovery evidence

PilotDatabase uses disposable PostgreSQL 17 databases to exercise V6 to V7 upgrade and restore. The restored database is checked for identical public rows, migration history, trigger presence and rejection of invalid wallet kinds, self-pairs, duplicate expense postings and changes to immutable history. No new production migration is required.
