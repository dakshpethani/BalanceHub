# Project status — living record

**BalanceHub: Collaborative Expense Management System**

## 2026-12-26 · End-of-day checkpoint

All remaining work is pending. The owner requested a local commit on feature/account-recovery. Publication and persistent changes remain deferred. See [the pending checklist](ROADMAP.md#pending-work).

Next, arrange an approved sender and controlled recipient for an SMTP test on disposable V12 PostgreSQL. Follow DEPLOYMENT.md. Keep the existing V10 instance and services untouched.

## 2026-12-26 · Mandatory verification and SMTP development

Local feature/account-recovery now supports opt-in SMTP delivery and verification for all accounts before application access in SMTP mode. V12 adds shared PostgreSQL throttles for request and confirmation attempts. The frontend gates access and the private test stack exercises verification with synthetic addresses. The owner requested local changes only pending real mail testing. No real email, credentials, persistent database operations, commit, push or deployment. The existing database stays on V10.

Maven -Dbrowser=true verify passed 34 tests with no skips or failures, including the browser runner (10 Edge cases passed). Restore verified 22 tables and six triggers. All six performance checks passed. A subsequent targeted AccountDeliveryTest run passed all three mail tests including the added loopback STARTTLS refusal case. Frontend format:check and verify passed lint, 21 tests, type checking and build. Test-PrivateStack.ps1 -Build passed V12, restricted role, network isolation, unverified 403, verification, financial reads, refresh and local recovery delivery. No real provider or successful SMTP TLS exchange tested.

Next, arrange an approved mail provider, sender and controlled recipient for a disposable V12 delivery test following DEPLOYMENT.md. Check SMTP egress, actual receipt, delivery failures and proxy IP handling. Review the in-memory queue and support for users without inbox access. Do not point this branch at V10. Persistent migration requires separate approval and a fresh backup and restore rehearsal.

## 2026-12-26 · Account recovery development branch

Implemented sandbox password recovery and email verification on feature/account-recovery. V11 adds challenges and verification status. Auth now checks live session families and reset revokes existing sessions. Added account screens, disposable inbox configuration, security tests and browser coverage. No real email, live migration, service restart, commit or push. The preserved database remains on V10.

Maven -Dbrowser=true verify passed 31 tests with zero skips, failures or errors, including the Edge runner (10 browser cases passed). Restore verified 21 public tables and six triggers. All six performance targets passed. Frontend format:check and verify passed including lint, 21 unit tests, type checking and build. Test-PrivateStack.ps1 -Build passed V11, private networking, role, refresh and synthetic inbox checks. Production email and live V10 upgrade were intentionally untested.

Next, review production delivery and recovery abuse controls before enabling any external transport. Keep local-inbox restricted to disposable tests. Do not start this branch against V10. Obtain separate approval and rehearse backup and restore before any persistent migration.

## 2026-12-26 · GitHub initialization

The owner approved a public initial snapshot on main using the configured Git identity. Created [dakshpethani/BalanceHub](https://github.com/dakshpethani/BalanceHub) and configured origin after confirming the remote had no refs. Git was already initialized locally. Reviewed 135 staged paths, including the empty secret placeholders in .env.example. Local credentials, backups, dependency directories, test artifacts and build output remain excluded. Added .gitattributes and set the Maven shell wrapper to executable with LF endings.

This session is repository initialization only. Earlier no-remote and untracked-file notes are historical. No development branch, application changes, service restart or database operation. No tests rerun for this metadata-only change. Verify the published branch with git status -sb and git ls-remote origin refs/heads/main. Pending account recovery, email verification and CI work await a separate request.

## 2026-12-26 · Budget resolution, module audit and personal spending correction

The owner confirmed that the V10 migration resolved the Budget startup issue. A separate accounting error was then reproduced. The old report and warnings counted the full shared wallet debit and both settlement flows. The corrected backend uses personal entries and only the actor's SELF or APPROVED shares, assigned to the expense month. The ₹1,000 bill now consumes ₹400 of the ₹500 Entertainment limit. Wallet cash flow remains ₹1,000. Income excludes settlements. No schema change, data repair, notification deletion or ledger modification.

The owner authorized restarting only the verified BalanceHub API. Confirmed the prior JAR, port and working directory, then restarted the tested build on 127.0.0.1:8080. PID 11952 at verification, health UP, ten JDBC sessions as balancehub_app, anonymous planning 401. No live test account or frontend restart. Signed-in checks used disposable PostgreSQL.

**Verification.** Frontend format:check and npm.cmd run verify passed, including lint, 21 tests, type check and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 30 tests with zero failures, errors or skips. Nine Edge scenarios passed, including both budget views after settlements. All six synthetic latency checks passed and restore matched 20 tables and six triggers. scripts/Test-PrivateStack.ps1 -Build passed with non-root read-only images, private DB and API, V10, restricted login, proxy authentication, refresh and protected reads. The optional persistent overlay passed configuration checks only. It has not been started.

**Next action.** Use the [local Docker runbook](LOCAL_DEV_DOCKER.md) for any future private-volume switch. Obtain a maintenance window and verify a fresh backup restore before changing the active network. No live port change, cloud deployment or Phase 7 authorization.

## Functional and security audit · 2026-12-26

| Module | Evidence and fixes | Remaining work |
| --- | --- | --- |
| Authentication and profile | Registration, sign-in, JWT validation, profile, cookie rotation, replay revocation, unauthorized requests and throttling covered. Auth writes require exact Origin and custom header. | Email verification, password recovery and multi-instance rate limits need design before public release. |
| Connections and groups | Tested invitation races, accepted relationships, removal guards, membership consent and isolation. | Owner-led groups only. Broader group administration and abuse controls remain limited. |
| Wallet and budgets | Checked private history, cash labels, insufficient funds, concurrent withdrawals, limits, alerts and remaining budget. Fixed gross-debit accounting, missing approved shares and premature template visibility. | Old warnings remain historical. Monthly reports load a full month at once. Profile large histories before release. |
| Expenses, approvals and corrections | Equal, exact and percentage splits, scoped visibility, replay, rollback, dispute and reversal behavior tested. Active disputes keep approved spending until reversal. | Weighted splitting beyond percentages is optional future work. |
| Shared balances, payments and activity | Verified opposing balances, receiver-only decisions, partial and full payments, rejected payments, concurrency and retries. Fixed missing SETTLEMENT_DISPUTED in both participant timelines and added explicit history labels. | No bank verification by design. A dispute ends the manual record as rejected. |
| Recurrence, notifications and reporting | Tested scheduled draft uniqueness, reminder deduplication, inbox isolation, polling, filters and CSV download. | No external push or background auto-posting. CSV covers filtered personal budget activity. |
| PWA | Fixed missing offline fallback for /budget, retained public-only cache. Browser navigation and two-session tests passed. | Physical devices, accessibility review and student pilot remain pending. |
| Database and containers | Startup now checks column privileges, immutable history restrictions and six enabled triggers. Role denial tests and isolated restore passed. Only nginx publishes a sandbox port. | No live network cutover. No independent penetration test or current dependency/image vulnerability scan. Trivy unavailable locally. |

The audit combines source review and local automation. It does not establish production readiness.

## Prior checkpoints

## 2026-12-26 · Existing local database upgraded to V10

The owner authorized migration of the existing database, superseding the earlier disposable-only migration restriction. Synthetic accounts remain disposable only. The original volume balancehub_data on balancehub-db, PostgreSQL 17.12, 127.0.0.1:5435/balancehub was verified before the change. V1–V8 had succeeded. V9 and V10 had previously run only in isolation. Normal startup deliberately disables Flyway and the guard queried missing V10 monthly_limits.

A new full Windows CurrentUser DPAPI archive at backups/balancehub-v8-20261226110104.dump.dpapi restored successfully on isolated PostgreSQL 17. Table counts, owners, triggers, checksums and money totals matched. V9 and V10 rehearsed successfully. All ten packaged SQL files matched source. Ran the same one-shot --migrate entry point as compose.sandbox.yml using the host JDBC URL and balancehub_migration. Flyway applied V9__financial_details and V10__planning. The second run validated ten with none pending. Existing application row counts, wallet and ledger sums and V1–V8 checksums were unchanged.

Migration owns all 20 tables and both trigger functions. Six triggers enabled. Verified five new tables, six added columns and three explicit indexes. V9/V10 supplied the required grants without manual changes. The app can select and insert on the five tables, with updates limited to group_members.status, monthly_limits.amount and planned_items.active. New settlement decision grants are disputed and decision_reason. No schema creation, TEMP, Flyway history access or immutable ledger and wallet history updates/deletes. No privileged role flags.

Restarted the local API on 127.0.0.1:8080 (PID 18496 at verification). Startup guard passed, health UP, ten JDBC sessions as balancehub_app. GET /api/v1/planning and ?month=2026-12 returned 401 anonymously as requested. Five focused Maven tests passed with no failures, errors or skips including authenticated budget and wallet checks on disposable PostgreSQL. No signed-in live test, persistent test account or frontend restart. No application or migration files changed.

Resume by checking health and latest Flyway history before further development. Do not repeat ownership preparation or V9/V10. Phase 7 remains pending approval.

## Historical phase record

## 2026-12-26 · Phases 3–6 implemented and tested on disposable PostgreSQL

**Earlier test scope.** The initial V10 tests used disposable instances. The authorized local upgrade above supersedes that restriction. See [private stack instructions](LOCAL_DEV_DOCKER.md).

| Phase | Implemented | Evidence and remaining limits |
| --- | --- | --- |
| 3 | Manual cash/bank labels, categories, owner-led groups with invitation consent, percentage allocation, payment reference and reasoned receiver dispute | Verified a 500000 opening, 60000 debit, pending approval, rejection without credit and one 20000 partial receipt after replay. A dispute closes the record as rejected. A new record is needed to resubmit. |
| 4 | Allowance and budget plans, daily calculation, category and low-funds alerts, recurring reviews, templates, reminders, monthly reports and filtered CSV | Rounding, low funds, deduplication, simultaneous recording, next-month projection, private reads and CSV download checked. Reports load the selected month in one response. Large monthly histories need profiling. |
| 5 | Budget navigation, compact dashboard link and spending summary, responsive review and reporting controls | Edge coverage includes 320, 375, 768 and 1440 navigation and a 360px budget flow. Physical-device and student testing remains pending. |
| 6 | Multi-stage Java and nginx builds, private Compose network, role and migration jobs, health gates and non-root application containers | Fresh V10, restricted JDBC identity, no published API or DB port, frontend isolated from DB, proxy authentication and reads verified. Only loopback HTTP for the test frontend. |

**Next task if authorized** — Phase 7, inspect the uncommitted repository and design GitHub Actions verification and Trivy image scans. Do not publish to GHCR, push, deploy or spend without approval. No Phase 7 work started.

Frontend npm.cmd run format:check and npm.cmd run verify passed lint, 21 unit tests, type checking and Vite production build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 29 tests with zero failures, errors or skips, including the browser harness with nine Edge scenarios. Six synthetic latency checks passed. PostgreSQL dump and restore matched 20 public tables and all six history/provisioning triggers. The focused two-test run also passed. scripts/Test-PrivateStack.ps1 -Build verified all three health checks, SPA fallback, role separation, private ports, registration, login, token refresh and four protected reads. Interactive pause was not exercised.

## Historical baseline (superseded)


## 2026-12-26 · Phases 1 and 2 complete within the approved local scope

Official title and manual settlement scope aligned. F18 retired. Keep BalanceHub branding, method metadata, all existing identifiers and V1–V8 unchanged. The earlier V8 cutover evidence stands. Owner selected disposable PostgreSQL only for signed-in verification. The new restrictedRuntimeServesSignedInAccount test passed registration, login and dashboard, wallet summary, history and unread count under balancehub_app. No persistent account, fresh live smoke, production DB validation or deployment. No current blocker for Phase 3.

**Next task — Phase 3 personal accounting.** Trace WalletService.java, Wallet.tsx, dashboard totals and V6 against an opening 500000 paise, shared payment 60000 and partial receipt. Add any missing regression for 440000 remaining before receipt, unchanged cash on debt-only correction and exactly one credit on actual receipt. Use disposable data. Specify personal categories, monthly allowance and manual fund sources before API or schema changes. Do not repeat role preparation or start CI or hosting.

Frontend npm.cmd run format:check and npm.cmd run verify passed including lint, 20 Vitest tests, typecheck and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 26 tests, no failures, errors or skips, including 8 Edge cases through the browser harness. All six synthetic latency checks passed and restore verified 15 tables and five history/provisioning triggers. Docker Compose quiet validation passed.

First combined run failed in the login helper before concurrent withdrawals. The suite makes 61 attempts against a 60 per-address allowance. The original missing token response had no recorded status. Added an explicit HTTP 200 assertion and set only the test profile to 100 logins. Production settings and failure throttling unchanged. Full rerun passed.

## Current feature audit · 2026-12-26

Statuses cover the named paths only. Evidence comes from source inspection, automated checks and the dated V8 cutover below. File names refer to backend Java modules, frontend/src and Flyway migrations. P0 protects existing data, P1 covers the next financial work and P2 covers later delivery.

| Feature | Status | Existing evidence | Improvements and dependencies | Priority and security |
| --- | --- | --- | --- | --- |
| Accounts and sessions | Completed and verified for current flows | AccountController.java, Accounts.java, Sessions.java, Tokens.java, Account.tsx | Registration, BCrypt, login, refresh, logout and profile covered. Review recovery before public launch. | P0 · keep refresh cookies private and check token rotation |
| Security at public boundary | Requires improvement | SecurityConfig.java, Accounts.java, application-prod.yml | Validate proxy origins, CSRF protections, throttling, XSS controls, logs and HTTPS in staging | P0 · preserve authenticated object checks |
| Personal tracking | Partially implemented | WalletService.java, Wallet.tsx, V6 | Opening, cash in/out, expenses, history and totals exist. Define allowance, categories and manual fund sources before adding fields. | P1 · private paise accounting, no bank claims |
| Budget | Not implemented | WalletService.java supplies actual funds only | Define monthly cap, category limits and planned costs. Deduct reserved costs once, divide spendable remainder by inclusive days with explicit paise rounding. | P1 · projections never post cash |
| Connections | Completed and verified for pair flows | ConnectionService.java, V2, V3 | Invite, decide, remove and pair history exist. Retain self and duplicate checks when adding groups. | P0 · accepted participants only |
| Shared expenses | Partially implemented | ExpenseCommand.java, ExpenseService.java, Expenses.tsx, V3 | Multiple participants, categories, dates, EQUAL and EXACT exist. Persistent groups and percentage splits need consent and rounding rules. | P1 · exact totals, no unilateral posting |
| Balances and corrections | Completed and verified for current flows | LedgerQueries.java, DisputeService.java, Ledger.tsx, V4 | Pair nets, dashboard, approval, disputes and reversals exist. Review outstanding and pending labels together. | P0 · preserve immutable ledger and locks |
| Manual settlements | Partially implemented | SettlementCommand.java, SettlementService.java, Settlements.tsx, V4 | Full and partial recording, receiver confirmation, rejection, cancellation, optional note and history exist. Specify dedicated reference and dispute lifecycle separately from expense disputes. | P0 · no double posting or implied refund |
| Recurrence and templates | Not implemented | ExpenseService.java is the existing creation path | Define schedule, timezone, review and unique occurrence key before retries | P1 · never bypass approval |
| Notifications | Partially implemented | NotificationService.java, Notifications.tsx, V5, V7 | Persistent inbox, read state and polling exist. Add limited reminders and deduplicated budget alerts after budget data. | P1 · recipient isolation |
| Reports | Partially implemented | LedgerQueries.java, WalletService.java | History and totals exist. Add date/category filters, monthly summaries, budget utilization and CSV after classification. | P2 · scope exports and prevent spreadsheet formula injection |
| PWA | Completed and verified for existing automated paths | main.tsx, sw.js, pwa.spec.ts | Real device and student acceptance pending | P2 · public offline assets only |
| Infrastructure | Partially implemented | docker-compose.yml, application.yml, V8 | Local PostgreSQL and Actuator exist. Images, CI/CD, public hosting, GitOps and monitoring remain planned. | P2 · isolate databases and secrets |
| Payment initiation | No longer required | Product F18 retired. V4 and SettlementCommand.java store method labels only. | No integration code, provider schema or removal migration identified. Keep historical UPI labels. | P0 · no transfers, credentials or bank verification |

## Previous checkpoints (historical)


## 2026-12-26 · DB-SEC local V8 applied · supersedes pre-cutover notes

Moved both supplied role password entries from the untracked template to Git-ignored .env and blanked the template fields. No password resets. Compose validation and both TCP logins passed. Paused only the identified old BalanceHub API. Left idle psql untouched. Created a Windows CurrentUser DPAPI-encrypted full backup and successfully restored it on isolated PostgreSQL 17. Compared all public table counts and owners, triggers, history and ledger and wallet sums. Rehearsed role preparation and V8 on that copy.

Local balancehub_data preserved. Flyway applied V8 as balancehub_migration, validated eight migrations twice and reported no pending work on repeat. Verified migration ownership of 15 tables and two functions, six enabled triggers, restricted default function ACLs and column updates. App lacks TEMP, schema CREATE, history reads/writes, ledger UPDATE and all application table DELETE/TRUNCATE/TRIGGER grants. API restarted on 127.0.0.1:8080 (PID 15268 at verification), health UP, all ten JDBC sessions balancehub_app. Anonymous dashboard, wallet history and notification count returned 401. Prior 25-test synthetic suite passed. No rerun of full suite or frontend tests during local cutover.

Next action — verify signed-in dashboard, notification count and wallet history with an authorized synthetic local account. No account credentials used or records created for this check. Do not repeat V7 ownership preparation. No deployment, MP-014 or real pilot authorized.

## Historical evidence


## 2026-12-26 · DB-SEC IN PROGRESS · supersedes earlier next-task notes

Owner approved the Vercel and Render architecture and limited current work to database security. MP-013 synthetic scope remains verified. Real pilot, MP-014 and deployment stay deferred.

Read-only local audit found PostgreSQL 17.12 at V7, admin ownership of 15 tables and two trigger functions, and 12 admin sessions including inspection. Both restricted roles exist. Migration lacked Flyway history access. App lacked required audit reads and wallet row locking. See [evidence and cutover](DATABASE_SECURITY.md).

Implemented local ownership preparation, Flyway V8 column grants and wallet protection, separate migration command, app-only startup checks and integration fixtures. Backend `./mvnw.cmd -B -ntp -Dbrowser=true verify` passed 25 tests with zero failures, errors or skips on disposable PostgreSQL, including synthetic dump/restore and restricted runtime workflows. Quiet Compose validation exited 0 and Git ignores .env. No frontend changes or separate frontend verification this phase.

Next action — recheck ignored .env for nonempty SPRING_DATASOURCE_PASSWORD and SPRING_FLYWAY_PASSWORD by name only. Both absent at last check. Verify both logins against loopback, then follow DATABASE_SECURITY.md for downtime, protected backup and isolated restore before ownership transfer. No local role changes, V8 application, post-cutover smoke, managed DB checks or deployment performed. Do not restart the new API against V7 or fall back to admin.

## Previous baseline


Last updated: 2026-12-26 (Asia/Kolkata)
Owner: Daksh Pethani
Project name: **BalanceHub** (owner-selected). Existing MP- task identifiers intentionally retained for continuity.
Baseline inspected in the owner repository on 2026-12-25.

## Verified state

- Requirements established: six-person PG sharing, selective connections, bidirectional history, notification and dashboards.
- Documentation baseline created; specifications proposed.
- Backend scaffold, profiles, security and integration tests implemented. Frontend preview, routing, responsive styling, account forms, session and API helpers and tests implemented. See DEVELOPMENT_LOG for paths and retries.
- Added .gitignore, .env.example, docker-compose.yml and ignored .env. Updated README and local Docker instructions. Updated port references in README, .env.example, Compose, DATABASE, DECISIONS, LOCAL_DEV_DOCKER and the repository handbook. See DEVELOPMENT_LOG for evidence.
- MP-002 verified. Local credential moved to ignored .env and template field cleared. MP-003 verified. MP-004 verified. MP-005 verified. MP-006 verified. Resolved stale pre-connection JVM returning 403 on both connection routes. Rebuilt and restarted backend, verified loaded classes and added two-user regression and scripts/Test-ConnectionRoutes.ps1. MP-007 verified for creation, private list/detail and pending shares. MP-008 verified for share decisions, ledger posting, dashboard and history. MP-009 verified for external payment recording and recipient confirmation. MP-W01 verified for private wallets and distinct shared totals. MP-010 verified for two-party dispute decisions and cash-neutral reversals. MP-011 verified for notification polling and payment synchronization. MP-012 verified in Edge. MP-013 synthetic verification passed. Real pilot deferred by owner. DB-SEC precedes MP-014.

## Task tracker

Status meanings: NOT_STARTED, IN_PROGRESS, BLOCKED, VERIFIED (commands/evidence required), DEFERRED. Keep stable task IDs aligned with ROADMAP.

| ID | Status | Evidence / remaining work |
|---|---|---|
| MP-001 | VERIFIED | AGENTS, README and 16 docs present. Git and empty source directories inspected. |
| MP-002 | VERIFIED | Healthy, authenticated SQL via host 5435 returned expected role and database. |
| MP-003 | VERIFIED | Maven Wrapper build, PostgreSQL tests and packaged dev health passed. See DEVELOPMENT_LOG for changed files and retries. |
| MP-004 | VERIFIED | React preview and quality checks passed. |
| MP-005 | VERIFIED | Registration, login, refresh, logout, own profile and browser tests. |
| MP-006 | VERIFIED | Scoped connection workflows, audit, mesh and browser tests. |
| MP-007 | VERIFIED | Equal/exact expenses, notifications, idempotency, private history and removal guards. |
| MP-008 | VERIFIED | Pair-locked posting, repeatable-read dashboard, member activity, concurrency and rollback tests. |
| MP-009 | VERIFIED | Reservations, decisions, locked posting, history and rollback. See DEVELOPMENT_LOG for evidence. |
| MP-W01 | VERIFIED | Private wallet API, manual history, linked shared bills and payments, dashboard and rollback tests. See DEVELOPMENT_LOG. |
| MP-010 | VERIFIED | Private dispute and correction history, consent, audit, removal and rollback. See DEVELOPMENT_LOG. |
| MP-011 | VERIFIED | Persistent inbox, receiver approvals, synchronized debt and wallets. See DEVELOPMENT_LOG for the two-session evidence. |
| MP-012 | VERIFIED | Manifest, mobile UX, offline recovery and no queued writes. Physical-device checks remain for pilot readiness. |
| MP-013 | VERIFIED | Synthetic scope only. Six-person API reconciliation, read timings, isolated restore and [checklist](PILOT_CHECKLIST.md). Live trial deferred. |
| DB-SEC | VERIFIED | Prior local V8 evidence plus disposable authenticated smoke. |
| MP-014 | PENDING | Local images built. CI and scans remain pending. |
| MP-015 | NOT_STARTED | Approved deployment. |
| MP-016 | IMPLEMENTED | Owner-led groups, percentage splits and review templates. |
| MP-017 | IMPLEMENTED | Monthly wallet reporting, CSV and payment review reminders. |
| MP-018 | DEFERRED | Push/real time/debt suggestions. |
| MP-019 | DEFERRED | Public release review. |

## Environment / integration inventory

| Item | Actual verified value |
|---|---|
| Repo path | C:\Users\DELL\BalanceHub |
| Remote / branch / HEAD | origin / main / use git rev-parse HEAD |
| Java, Spring Boot, Maven | Temurin 21.0.13.1, Boot 4.1.3, Maven Wrapper 3.9.11 |
| Node / npm / React | 24.16.0 / 11.13.0 / 19.3.1 (Vite 8.4.6) |
| DB | PostgreSQL 17, balancehub-db, balancehub_admin, balancehub. Exclusive host bind 127.0.0.1:5435 passed. Compose maps to 5432 and names volume balancehub_data. Running 17.12, V1 through V7 applied |
| Compose/volume status | Compose v5.5.1, Engine 29.8.1, healthy, balancehub_data mounted at /var/lib/postgresql/data |
| API / frontend URL | 127.0.0.1:8080 (dev JAR running at last check) / 127.0.0.1:5173 (dev default) |
| Last Flyway migration | V7__sync_indexes.sql succeeded |
| API OpenAPI | not generated |
| Last verification/test commands | Maven verify with browser enabled passed 25 tests including launcher for 8 Edge tests. Frontend checks and build passed with 20 Vitest tests |
| CI/deployment | none verified |
| Known blockers | No synthetic gate failures. Original session test source unavailable after replacement. See HANDOFF. Original missing net report could not be reproduced. Signed dashboard verified at zero and both signs |

## Update procedure

After each coding task replace stale values with observed evidence, update task status, add concise changed paths, checks/pass/fail, blockers, decisions and next exact task; sync HANDOFF and append DEVELOPMENT_LOG. Use date in owner's timezone; don't record secrets. Do not mark a task VERIFIED on the basis of generated source alone. If a repo/branch differs, inspect actual status and note mismatch.
