# Next-session handoff

## 2026-12-29 - Live Gmail API checks

The owner ended live testing after confirming recovery receipt for two authorized mailboxes. Both recovery jobs matched different registered users and Gmail API accepted each on attempt one. The first code was consumed and Gmail accepted the password-change notice. The owner reported login and verification success, but the last database snapshot did not corroborate a post-reset login for the first account or new verification for the second. No third recipient, fresh registration, resend or opted-in activity delivery was verified with Gmail API. No mail warnings or errors were observed. Google reported an estimated refresh grant expiry of 2027-01-05 13:01 UTC. The no-send probe now reports grant lifetime. No more live sends requested.

Next prepare the production OAuth audience and replacement offline grant, then follow docs/DEPLOYMENT.md. Keep release approval, isolated database restore and HTTPS checks outstanding. Do not repeat live testing unless requested.

Gmail API is active on the host. Check running endpoints before starting services. Keep secrets only in ignored .env. Use the local mail status script to match new requests by time. Review Google publishing requirements before the Testing grant expires around 2027-01-05. No cloud rollout or commit performed.


## 2026-12-29 - Gmail HTTPS transport

Resume with docs/GMAIL_API_SETUP.md. The project root .env lacked the Gmail API settings on inspection. Run scripts/Test-GmailApi.ps1 first and optionally -CheckToken to validate the sender grant without sending. Do not start real workers for a no-send check. Live delivery requires separate authorization. Earlier changes remain staged from the interrupted publication request. The Gmail API edits are separate working tree changes. Review both before any later commit.


## 2026-12-29 - Dynamic mail recipients and GitHub preparation

Owner requested GitHub publication of feature/account-recovery. Check the remote branch before further work. Use scripts/Show-MailStatus.ps1 to correlate app requests by time without sharing addresses. No further live sends requested. Keep the V15 database intact.


## 2026-12-29 - Gmail and registered account recovery

Host Gmail is restored. Check both running endpoints with scripts/Start-Frontend.ps1 -CheckOnly before restarting. Use the Windows guide for startup. The preserved database is already at V15. Do not repeat migration or resend codes. Live verification and reset passed with owner confirmation. Keep activity mail opt-in and test financial events only on disposable PostgreSQL. Next review the existing release checklist and pending lost-inbox decision. No deployment or publication was requested.


## 2026-12-28 · Host services stopped on request

Ports 5173 and 8080 were confirmed closed. Leave the host application stopped until requested. On the next authorized start, check the listeners and use the [temporary dev profile](LOCAL_DEV_DOCKER.md#temporary-local-sign-in-without-email-verification) unless the owner restores email. PostgreSQL and the separate sandbox were left untouched.

## 2026-12-28 · Keep host email verification paused temporarily

The owner requested the temporary local pause. The latest rerun started the dev API on 8080 with PID 19980 and restarted Vite on 5173. Use [sign-in](http://127.0.0.1:5173/login) and reload any old verification screen. Both paths returned disabled for recovery mode. Verify the current listener before restarting. Keep the sandbox on 5196 separate. No email recovery or outbound mail is available on the host during the pause.

Next, when the owner wants email restored, review the difference between opening the code field and actually requesting a new code. Follow [the restart guide](LOCAL_DEV_DOCKER.md#temporary-local-sign-in-without-email-verification) to re-enable -SmtpInbox and check the mode without sending. Obtain fresh approval for any external test. Do not change verification timestamps or rerun migrations.

## 2026-12-28 · Local application running

Use [the host login](http://127.0.0.1:5173/login). Vite was started against the existing healthy API on 8080. The sandbox on 5196 remains separate. Next, check the [no-send mode probes](LOCAL_DEV_DOCKER.md#check-the-exact-origin-without-sending-mail) before starting any duplicate process. See [the progress report](PROGRESS_REPORT.md) for release work and the pending lost-inbox decision. Leave the existing database, user edits and uncommitted branch intact. No fresh authorization for mail tests, publication or deployment.

## 2026-12-27 · Registered email recovery complete

Use http://127.0.0.1:5173/login/recovery for registered email. At handoff the updated Vite server proxied the verified dev,smtp-inbox API on 8080. The separate project bhcheck6cc7b71cffb6 on 5196 uses local-inbox only. Its updated UI links to 5173. Both servers and the disposable sandbox were left running. No change to balancehub_data or existing records.

Next, use the [no-send mode checks](LOCAL_DEV_DOCKER.md#check-the-exact-origin-without-sending-mail) before any restart. Expect email through 5173 and directly on 8080, test through the sandbox. Old Vite delivery flags are unused. If the user wants to reset their actual password they must request their own code on 5173. The approved isolated message reached the Inbox and its test code was consumed. That one-send authorization is exhausted. Never request or log codes. Do not repeat migrations or external tests.

Maven 40/40, Edge 11/11, frontend 21/21 and private stack smoke passed. ControlledMailIT passed per its fresh report despite a PowerShell wrapper exit 1. Use the [testing guide](TESTING.md#2026-12-27--recovery-mode-and-delivery) to avoid treating native warnings as errors. Keep the owner's Expenses.tsx line 118 edit, the only format:check failure. No commit, push or deployment.

## 2026-12-27 · Login and password recovery

Login at http://127.0.0.1:5173/login now opens a dedicated /login/recovery flow with separate request, reset and success screens. The host frontend was offline while port 5196 served the previous local-inbox UI. The sandbox cannot deliver real mail. Started Vite on 5173 targeting the healthy dev,smtp-inbox API on 8080. Confirmed Gmail configuration presence without revealing secrets. Rebuilt only the 5196 sandbox frontend and verified unchanged sandbox API and DB container IDs. The v4 PWA shell caches public offline assets and uses network-first authentication navigation. No evidence of a cached private form. No real sends or persistent data changes in this task.

Use port 5173 for registered accounts and 5196 only for synthetic testing. Verify active ports before restarting. Do not repeat migrations. External delivery was not authorized for this run. Preserve existing owner edits.


## 2026-12-27 · Preserved database V14 upgrade

Owner-authorized local upgrade completed on 2026-12-27. The preserved balancehub database on PostgreSQL 17.12, balancehub-db, balancehub_data, 127.0.0.1:5435 had V1 through V10 only. The new guard referenced account_challenges before V11 had run. All ten required security and delivery objects were absent. The read-only startup check blocked V10 with all four pending script names and all ten missing objects. The dedicated --migrate process applied V11 account_challenges, V12 account_rate_limits, V13 account_delivery_and_session_cleanup and V14 notification_email as balancehub_migration. No existing SQL file changed.

Next, confirm inbox receipt without requesting codes. Do not resend without fresh approval. Check health before restarting, use scripts/Start-Backend.ps1 -SmtpInbox -CheckOnly and never repeat V1 through V14. The 5196 sandbox has separate disposable accounts. Keep future signed-in tests isolated. Preserve existing changes including Expenses.tsx. No commit or push.

The previous startup had failed and no listener was present. Started the verified Java 21 API on 127.0.0.1:8080 with dev,smtp-inbox, PID 31960 at launch. Direct health returned UP and anonymous wallet and planning returned 401. No live account delivery jobs or pending notification emails were present. Maven verify reported 39 tests, zero errors or failures, one browser runner skipped. Separately, ControlledMailIT passed on disposable PostgreSQL for the approved recipient. Provider accepted verification, one synthetic budget alert and password reset. The test consumed codes in memory and verified access, session revocation, old password rejection and new login. Inbox receipt not independently verified. No synthetic account was added to the preserved database.


## 2026-12-27 · Local sandbox run

Started the isolated V14 stack with Test-PrivateStack.ps1 -Build -Interactive at http://127.0.0.1:5196. Project bhcheck6cc7b71cffb6 was left running at handoff. Database, API and frontend reported healthy. Verification gate, planning, dashboard, wallet, notification count, refresh and local inbox checks passed. No persistent migration, real email or full test rerun. Next, check whether the sandbox is still running before starting another. Use only synthetic accounts and stop the sandbox through its interactive prompt when finished.

## 2026-12-27 · Registered email delivery

Implemented registered-user email delivery locally on feature/account-recovery. V14 reuses committed notifications as the activity outbox. A single opt-in preference covers connection requests, shared expenses, settlement requests and confirmations, payment reminders and budget alerts. Registration queues a welcome and verification email. Verification and recovery use the registered address independently of activity consent. BH_SMTP_FROM remains the sender only. Gmail SMTP and Resend HTTPS are optional under smtp-inbox. No live email, persistent migration, service change, commit or push in this task.

Next, review the lost-inbox recovery proposal and arrange separately authorized provider testing before rollout. Check actual proxy behavior, provider failure handling and load. SMTP can duplicate a message after an ambiguous acceptance. Keep V10, its volume and host port untouched. This branch requires V14. Do not publish or migrate the preserved database without approval.

Preserve the owner edit in frontend/src/expenses/Expenses.tsx. See TESTING.md for the mocked transport and isolated browser runner.

## 2026-12-27 · Controlled SMTP acceptance

The owner approved a single controlled verification and reset test to the configured sender only. Moved the four SMTP settings from the tracked example into ignored .env and restored blank placeholders. Neither the index nor HEAD had populated SMTP fields. SmtpSmokeIT passed Maven verify on disposable V13 PostgreSQL (one test, zero failures, errors or skips). The provider accepted both messages using required STARTTLS. The test consumed codes in memory, verified wallet denial then access, and confirmed that password reset revoked the session, rejected the old password and accepted the new one. No live database changes, commit or push. The full suite was not rerun for this test-only addition.

The owner confirmed receipt of both the verification and password reset emails. Next, review RECOVERY_CODES_PROPOSAL.md with the owner before implementation. Do not resend without fresh approval. The recovery-code proposal and real proxy review remain pending. Keep the V10 database and existing services untouched.


## 2026-12-27 · Account security

On feature/account-recovery after fecf4c5, V13 adds persistent SMTP requests, retry leases, restricted expired-session cleanup and runtime privilege checks. Account endpoints trust forwarded IPs only from explicitly configured peers. The [lost-inbox recovery proposal](RECOVERY_CODES_PROPOSAL.md) is for review only. No recovery-code feature, external mail, persistent migration, commit or push. V10 remains untouched.

Next, wait for the owner to configure the four BH_SMTP settings locally and explicitly authorize a controlled recipient. Then test STARTTLS, receipt, retry, verification and password reset on disposable V13 only, following DEPLOYMENT.md. Review the recovery-code design before implementation. Do not point this branch at V10 or publish without separate approval.

Preserve the existing Expenses.tsx line 118 change. See PROJECT_STATUS.md for test evidence and the formatting exception.

**BalanceHub: Collaborative Expense Management System**

## 2026-12-26 · End-of-day checkpoint

All remaining work is pending. The owner requested a local commit on feature/account-recovery. Publication and persistent changes remain deferred. See [the pending checklist](ROADMAP.md#pending-work).

Next, arrange an approved sender and controlled recipient for an SMTP test on disposable V12 PostgreSQL. Follow DEPLOYMENT.md. Keep the existing V10 instance and services untouched.

## 2026-12-26 · Mandatory verification and SMTP development

Local feature/account-recovery now supports opt-in SMTP delivery and verification for all accounts before application access in SMTP mode. V12 adds shared PostgreSQL throttles for request and confirmation attempts. The frontend gates access and the private test stack exercises verification with synthetic addresses. The owner requested local changes only pending real mail testing. No real email, credentials, persistent database operations, commit, push or deployment. The existing database stays on V10.

Next, arrange an approved mail provider, sender and controlled recipient for a disposable V12 delivery test following DEPLOYMENT.md. Check SMTP egress, actual receipt, delivery failures and proxy IP handling. Review the in-memory queue and support for users without inbox access. Do not point this branch at V10. Persistent migration requires separate approval and a fresh backup and restore rehearsal.

## 2026-12-26 · Account recovery development branch

Implemented sandbox password recovery and email verification on feature/account-recovery. V11 adds challenges and verification status. Auth now checks live session families and reset revokes existing sessions. Added account screens, disposable inbox configuration, security tests and browser coverage. No real email, live migration, service restart, commit or push. The preserved database remains on V10.

Next, review production delivery and recovery abuse controls before enabling any external transport. Keep local-inbox restricted to disposable tests. Do not start this branch against V10. Obtain separate approval and rehearse backup and restore before any persistent migration. See TESTING.md for the isolated rerun.

## 2026-12-26 · GitHub initialization

The owner approved a public initial snapshot on main using the configured Git identity. Created [dakshpethani/BalanceHub](https://github.com/dakshpethani/BalanceHub) and configured origin after confirming the remote had no refs. Git was already initialized locally. Reviewed 135 staged paths, including the empty secret placeholders in .env.example. Local credentials, backups, dependency directories, test artifacts and build output remain excluded. Added .gitattributes and set the Maven shell wrapper to executable with LF endings.

This session is repository initialization only. Earlier no-remote and untracked-file notes are historical. No development branch, application changes, service restart or database operation. No tests rerun for this metadata-only change. Verify the published branch with git status -sb and git ls-remote origin refs/heads/main. Pending account recovery, email verification and CI work await a separate request.

## 2026-12-26 · Budget resolution, module audit and personal spending correction

The owner confirmed that the V10 migration resolved the Budget startup issue. A separate accounting error was then reproduced. The old report and warnings counted the full shared wallet debit and both settlement flows. The corrected backend uses personal entries and only the actor's SELF or APPROVED shares, assigned to the expense month. The ₹1,000 bill now consumes ₹400 of the ₹500 Entertainment limit. Wallet cash flow remains ₹1,000. Income excludes settlements. No schema change, data repair, notification deletion or ledger modification.

The owner authorized restarting only the verified BalanceHub API. Confirmed the prior JAR, port and working directory, then restarted the tested build on 127.0.0.1:8080. PID 11952 at verification, health UP, ten JDBC sessions as balancehub_app, anonymous planning 401. No live test account or frontend restart. Signed-in checks used disposable PostgreSQL.

**Verification.** Frontend format:check and npm.cmd run verify passed, including lint, 21 tests, type check and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 30 tests with zero failures, errors or skips. Nine Edge scenarios passed, including both budget views after settlements. All six synthetic latency checks passed and restore matched 20 tables and six triggers. scripts/Test-PrivateStack.ps1 -Build passed with non-root read-only images, private DB and API, V10, restricted login, proxy authentication, refresh and protected reads. The optional persistent overlay passed configuration checks only. It has not been started.

**Next action.** Use the [local Docker runbook](LOCAL_DEV_DOCKER.md) for any future private-volume switch. Obtain a maintenance window and verify a fresh backup restore before changing the active network. No live port change, cloud deployment or Phase 7 authorization.

Changed BudgetActivity, PlanningController, BudgetAlerts, WalletService, ExpenseService, LedgerQueries, BalanceHubApplication and BalanceHubApplicationTest. Frontend changes cover Planning, Settlements, sw.js, connections.spec.ts and pwa.spec.ts. Added compose.private.yml, hardened compose.sandbox.yml and Test-PrivateStack.ps1. Updated business rules, API, architecture, testing, security, PWA, deployment, decisions, local runbook and continuity documents. Before fixes the template and disputed-activity assertions failed, followed by a failing ₹400 allocation assertion in the new budget regression. Focused reruns and full verification passed.

## Earlier handoff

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

Changed V9__financial_details.sql, V10__planning.sql, BalanceHubApplication, SecurityConfig, ExpenseCommand/Service, SettlementCommand/Controller/Service, WalletService, BudgetAlerts, PlanningController and PlanningService, BalanceHubApplicationTest, PilotDatabase and BudgetTest. Frontend work covers main, Wallet, Ledger, Notifications, Expenses, Settlements, Planning, planning.css, percent.ts, its unit test and planning.spec.ts. Added both Dockerfiles and .dockerignore files, frontend/nginx.conf, compose.sandbox.yml, database/sandbox-roles.sql and scripts/Test-PrivateStack.ps1. Updated README, agent guidance, specifications, roadmap, runbooks and continuity documents.

Initial frontend image build omitted tsconfig.json from the context. Type checking also found an extra dispute control in the compact row. The first Compose health assertion ran before nginx completed its first probe. Fixed the allowlist, limited disputes to detail view and waited for Docker health. Reruns passed. No migrations executed on the preserved volume.

Use Docker Desktop with Linux containers, JDK 21, Maven Wrapper, Node 24 and Edge. Git main has no commits. Preserve untracked files. Use the isolated stack for a demonstration and keep real financial data out of it.

## Historical handoff (superseded)


## 2026-12-26 · Phases 1 and 2 complete within the approved local scope

Official title and manual settlement scope aligned. F18 retired. Keep BalanceHub branding, method metadata, all existing identifiers and V1–V8 unchanged. The earlier V8 cutover evidence stands. Owner selected disposable PostgreSQL only for signed-in verification. The new restrictedRuntimeServesSignedInAccount test passed registration, login and dashboard, wallet summary, history and unread count under balancehub_app. No persistent account, fresh live smoke, production DB validation or deployment. No current blocker for Phase 3.

**Next task — Phase 3 personal accounting.** Trace WalletService.java, Wallet.tsx, dashboard totals and V6 against an opening 500000 paise, shared payment 60000 and partial receipt. Add any missing regression for 440000 remaining before receipt, unchanged cash on debt-only correction and exactly one credit on actual receipt. Use disposable data. Specify personal categories, monthly allowance and manual fund sources before API or schema changes. Do not repeat role preparation or start CI or hosting.

Frontend npm.cmd run format:check and npm.cmd run verify passed including lint, 20 Vitest tests, typecheck and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 26 tests, no failures, errors or skips, including 8 Edge cases through the browser harness. All six synthetic latency checks passed and restore verified 15 tables and five history/provisioning triggers. Docker Compose quiet validation passed.

First combined run failed in the login helper before concurrent withdrawals. The suite makes 61 attempts against a 60 per-address allowance. The original missing token response had no recorded status. Added an explicit HTTP 200 assertion and set only the test profile to 100 logins. Production settings and failure throttling unchanged. Full rerun passed.

Changed AGENTS.md, README.md and all 18 docs Markdown files for identity, scope, audit and continuity. Code and tests touched backend/pom.xml, BalanceHubApplicationTest.java, application-test.yml, frontend/index.html, public/{offline.html,manifest.webmanifest,sw.js}, src/main.tsx, src/settlements/Settlements.tsx and e2e/pwa.spec.ts. Offline cache v3 refreshes metadata.

Use Java 21, Maven Wrapper, Docker Desktop, Node with locked dependencies and Edge. Run commands from backend and frontend respectively. See PROJECT_STATUS for remaining feature gaps. Git main has no commits and files remain untracked. Protect all existing work.

## Earlier checkpoints (superseded)


## 2026-12-26 · DB-SEC local V8 applied · supersedes pre-cutover notes

Moved both supplied role password entries from the untracked template to Git-ignored .env and blanked the template fields. No password resets. Compose validation and both TCP logins passed. Paused only the identified old BalanceHub API. Left idle psql untouched. Created a Windows CurrentUser DPAPI-encrypted full backup and successfully restored it on isolated PostgreSQL 17. Compared all public table counts and owners, triggers, history and ledger and wallet sums. Rehearsed role preparation and V8 on that copy.

Local balancehub_data preserved. Flyway applied V8 as balancehub_migration, validated eight migrations twice and reported no pending work on repeat. Verified migration ownership of 15 tables and two functions, six enabled triggers, restricted default function ACLs and column updates. App lacks TEMP, schema CREATE, history reads/writes, ledger UPDATE and all application table DELETE/TRUNCATE/TRIGGER grants. API restarted on 127.0.0.1:8080 (PID 15268 at verification), health UP, all ten JDBC sessions balancehub_app. Anonymous dashboard, wallet history and notification count returned 401. Prior 25-test synthetic suite passed. No rerun of full suite or frontend tests during local cutover.

Next action — verify signed-in dashboard, notification count and wallet history with an authorized synthetic local account. No account credentials used or records created for this check. Do not repeat V7 ownership preparation. No deployment, MP-014 or real pilot authorized.

See [backup recovery](DATABASE_SECURITY.md). Never use the old admin API jar.

## Historical notes


## 2026-12-26 · DB-SEC IN PROGRESS · supersedes earlier next-task notes

Owner approved the Vercel and Render architecture and limited current work to database security. MP-013 synthetic scope remains verified. Real pilot, MP-014 and deployment stay deferred.

Read-only local audit found PostgreSQL 17.12 at V7, admin ownership of 15 tables and two trigger functions, and 12 admin sessions including inspection. Both restricted roles exist. Migration lacked Flyway history access. App lacked required audit reads and wallet row locking. See [evidence and cutover](DATABASE_SECURITY.md).

Implemented local ownership preparation, Flyway V8 column grants and wallet protection, separate migration command, app-only startup checks and integration fixtures. Backend `./mvnw.cmd -B -ntp -Dbrowser=true verify` passed 25 tests with zero failures, errors or skips on disposable PostgreSQL, including synthetic dump/restore and restricted runtime workflows. Quiet Compose validation exited 0 and Git ignores .env. No frontend changes or separate frontend verification this phase.

Next action — recheck ignored .env for nonempty SPRING_DATASOURCE_PASSWORD and SPRING_FLYWAY_PASSWORD by name only. Both absent at last check. Verify both logins against loopback, then follow DATABASE_SECURITY.md for downtime, protected backup and isolated restore before ownership transfer. No local role changes, V8 application, post-cutover smoke, managed DB checks or deployment performed. Do not restart the new API against V7 or fall back to admin.

## Historical handoff


2026-12-26 — MP-013 VERIFIED for owner-selected synthetic scope

No real-user pilot, invitations, deployment, live data export, device installation, commit or push. See PILOT_CHECKLIST.md for steps, expected values, stop conditions and unrun live gates. Main remains uncommitted. No public API or schema change.

Changed backend test files BalanceHubApplicationTest, expense/ExpenseSplitTest, PilotDatabase and PilotReads. Added scripts/Backup-BalanceHub.ps1 and docs/PILOT_CHECKLIST.md. Updated frontend/src/api/session.test.ts and frontend/src/expenses/money.test.ts. Updated README, TESTING, ROADMAP, DECISIONS, DATABASE, LOCAL_DEV_DOCKER, handbook and the three session records.

Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 twice, including the final pagination and restored constraint checks. Final 25 tests with no failures, errors or skips, including launcher for 8 passing Edge tests. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, final 20 Vitest tests and production build.

Six authenticated users, 15 pairs and a separate outsider were exercised through the API. ₹600 lunch, ₹300 reverse-direction dinner and confirmed ₹50 payment left the original payer with ₹400 shared receivables, no payables and ₹4,350 in cash. A held ₹750 and no shared debt. Four others owed ₹100 each. Every pair was antisymmetric and the six nets summed to zero at each checked stage. Two browser sessions verified synchronization separately.

Final p95 in milliseconds, 60 timed reads per route with six concurrent users after warm-up. Dashboard 40.339, expenses 6.849, settlements 5.333, wallet history 7.541, notification count 4.066 and activity 15.068. All under 500 ms locally. Earlier rehearsal also met target.

Populated V6 to V7 migration and validation passed. Restoring a full synthetic dump matched all 15 public tables and five named triggers. Direct restored-copy guard checks passed. Local schema-only script exited 0 and decoded backups/balancehub-schema-20261226T035032393Z.dump, ignored by Git. No full owner backup or restore performed. Docker Compose config quiet passed. BalanceHub PostgreSQL healthy on 127.0.0.1:5435. Frontend and health HTTP 200, admin probes 403 and anonymous financial/inbox probes 401.

Editing incident: the existing untracked session.test.ts was overwritten while adding tests. No Git objects or alternate repository copy were available to recover its exact original contents. Replacement coverage checks single-flight refresh, one retry with exact body and key, account switch, revocation and logout. Original test equivalence cannot be confirmed. Production session code was unchanged.

Next MP-014 only when authorized. Inspect existing build and CI configuration before preparing CI and local container builds. Keep a real pilot, physical-device acceptance, coverage measurement, hosted smoke and release approval separate.

## Earlier PWA handoff (historical)


2026-12-26 — MP-012 VERIFIED in automated checks

BalanceHub now has a standalone web manifest, original PNG icons, browser install prompt and profile guidance. Public recovery assets are isolated from session data. The worker precaches eight files and clears older BalanceHub shell caches on activation. The app disables writes offline and never replays a paused mutation. The retry button checks HEAD / before reloading. Mobile safe areas, touch targets, keyboard skip navigation and focus indicators are included.

Changed frontend/index.html, package.json, playwright.config.ts, vite.config.ts, public/{manifest.webmanifest,sw.js,offline.html,offline.css,offline.js,icon-192.png,icon-512.png,maskable-512.png,apple-touch-icon.png}, src/{Pwa.tsx,main.tsx,Account.tsx,style.css,api/client.ts,api/client.test.ts,api/session.ts} and e2e/{account.spec.ts,pwa.spec.ts}. Updated README, FRONTEND_PWA, ARCHITECTURE, SECURITY, TESTING, DEPLOYMENT, handbook and session records. No backend, schema, API or financial rule changes.

Frontend npm.cmd run format:check, typecheck and verify exited 0, including lint, 15 Vitest tests and production build. Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 23 tests, zero failures, errors or skips. Its launcher ran eight passing Edge tests against the production build and disposable PostgreSQL, including the two-session payment regression. Tested navigation at 320, 375, 768 and 1440 pixels. The local Vite site at 127.0.0.1:5173 returned HEAD 200. Edge in a temporary non-private profile reported zero manifest and installability errors.

No OS installation, physical Android/iOS checks, production deployment, remote CI, commit or push. Browser prompt handoff was simulated and obsolete cache cleanup was tested with a seeded older cache. Check actual standalone launch and worker replacement on target devices before pilot use. Keep existing local data.

Next MP-013 when authorized. Read TESTING and the six-person acceptance cases, compare automated coverage to the pilot checklist and identify remaining gaps. Obtain owner approval before any real pilot.

## Earlier synchronization handoff (historical)


2026-12-26 — MP-011 VERIFIED

The previous handoff ended at MP-010. Resumed the saved synchronization changes, including the connection filter fix. The first run on December 25 failed because sending an invitation selected Pending and kept showing Request sent even after acceptance. Connections.tsx now selects All and suppresses stale mutation status. The fresh two-session test observed acceptance without a reload.

Changed backend notification/NotificationController and NotificationService, SecurityConfig, ConnectionService, SettlementController, SettlementService, V7__sync_indexes.sql and BalanceHubApplicationTest. Frontend changes cover Notifications.tsx, main.tsx, Connections.tsx, Ledger.tsx, ledger.css, settlements/Settlements.tsx and e2e/connections.spec.ts. Updated README, handbook, product, business, architecture, API, database, security, frontend, testing, local development, deployment, decisions and session documents.

Private persistent notifications and read state drive three-second visible-session polling with focus and reconnect checks. Settlement cash tracking defaults on. Each party may explicitly exclude funds outside their wallet. Only the receiver decides. Rejection and cancellation never imply a refund. The isolated test verified ₹500 outstanding until approval of ₹200, then ₹300 on both dashboards, one debit on duplicate replay, one receipt and retained rejected history. Concurrent conflicting amounts produced one 201 and one 409.

Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 23 tests, zero failures, errors or skips, including the launcher for 7 passing Edge tests. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, 13 Vitest tests and production build. Authenticated writes used isolated PostgreSQL. No real-account financial writes, remote CI, deployment, commit or push.

Docker was initially unavailable after resuming. Docker Desktop recovered, balancehub-db healthy on 5435 with balancehub_data. Local dev started backend PID 27952 from backend/target/balancehub-dev-20261226085731.jar on 8080 and Vite PID 15012 on 5173. Health UP. Flyway V1–V7 succeeded. Unauthenticated notification list, count, read, read-all, incoming payments, dashboard, wallet and connections returned 401 directly and through Vite. Sign in again if needed after the temporary key change.

Next MP-012 when authorized. Inspect frontend/index.html, Vite configuration and public assets against FRONTEND_PWA and SECURITY. Start with installability and verify private APIs remain excluded from offline caching.

## Previous milestone (historical)


2026-12-25 — MP-010 VERIFIED

Added dispute/DisputeController and DisputeService. Updated SecurityConfig, LedgerQueries and BalanceHubApplicationTest. Added frontend/src/expenses/ShareIssues.tsx and updated Expenses.tsx, Ledger.tsx and e2e/connections.spec.ts. Updated README, API_CONTRACT, DATABASE, SECURITY, FRONTEND_PWA, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Use Expenses → original bill → Report a problem. Mutual dismissal keeps debt posted. The requester may cancel a pending correction. Only the counterparty can approve or reject. Approval posts one opposite entry, marks the share and active dispute REVERSED and preserves actual cash. V4 already supplied constraints and ConnectionService already checked unresolved items. No migration required.

Plain Maven verify passed 21 tests counted with one optional launcher skipped before adding the rollback scenario. Final backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 22 tests, no skips, failures or errors. Includes launcher for six passing Edge tests. Covered participant isolation, dismissal, cancellation, rejection, duplicate replay, reversal after settlement, removal guards, immutable cash history and forced notification failure rollback on disposable PostgreSQL. Mobile scenario verified shared net −₹40.01 and wallet ₹4,940.00. Frontend npm.cmd run format:check, typecheck and verify passed including lint, 13 Vitest tests and build.

Local dev backend replaced verified PID 30064 with 36128. Health UP, V1–V6 successful and zero missing wallets. Anonymous history, creation, dismissal request and approval probes returned 401 on 8080 and Vite 5173. Sign in again after dev key rotation. No authenticated writes to local accounts, deployment, remote CI or commit. Main still has no commits.

Next MP-011 when authorized. Inspect V5 notifications and API_CONTRACT, then implement actor-scoped inbox reads and unread handling with isolation tests before wiring navigation and polling.

## Earlier wallet handoff (historical)

2026-12-25 — MP-W01 verified after MP-009

- Added V6__personal_wallets.sql and wallet/WalletController, WalletService and WalletChoice. Updated SecurityConfig, LedgerQueries, ExpenseService, SettlementController, SettlementService and BalanceHubApplicationTest. Frontend changes cover Wallet.tsx, main.tsx, Ledger.tsx, ledger.css, Expenses.tsx, Settlements.tsx and e2e/connections.spec.ts. Updated README, handbook, requirements, business rules, architecture, database, API, frontend, security, testing, local and deployment guides, decisions, roadmap and session records.
- Private cash is opt-in for shared workflows. Opening is separate from income and debits require funds. Each side can import its confirmed payment once. No historical cash inferred. Manual cash entries cannot identify the same real-world payment independently entered with a fresh key.
- Missing net was not reproducible. Before changes, Edge displayed positive and negative values under Net balance. LedgerQueries sums posted pair nets, dashboard netPaise is receivables minus payables and Ledger.tsx reads the signed string with BigInt. Now explicitly labeled Net shared balance with a separate cash card. The signed-out preview and failed dashboard reads do not show totals.
- Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0, 20 tests, no failures, errors or skips, including the launcher for 6 passing Edge tests. PostgreSQL verified 500000 less 60000 leaves 440000 paise immediately. Browser verified all manual kinds, 489999 after a retried bill, 494000 after receipt and shared zero and both signs. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, 13 Vitest tests and production build.
- Local BalanceHub backend replaced verified PID 25420 with PID 30064, backend/target/balancehub-dev-20261225171059.jar. Health UP on 8080, PostgreSQL 17 on 5435 with Flyway V1 through V6 successful, zero missing wallets. Anonymous GET wallet and GET/POST wallet/transactions returned 401 on 8080 and Vite 5173. Reload and sign in after temporary dev key rotation. Authenticated test writes used disposable PostgreSQL only. No remote CI, deployment or commit.
- Next MP-010 on authorization. Review correction rules and V4 share_corrections before implementing consented reversals. Add a regression asserting debt corrections leave wallet history unchanged.

## Previous milestone (historical)

2026-12-25 — MP-009 VERIFIED

C:\Users\DELL\BalanceHub on main with no commits. MP-001 through MP-008 previously verified. Added settlement/SettlementController, SettlementCommand and SettlementService, extracted common/MoneyCommands for transactional replay. Updated ExpenseService, SecurityConfig, LedgerQueries and BalanceHubApplicationTest. Added frontend/src/settlements/Settlements.tsx, updated main.tsx, Ledger.tsx and e2e/connections.spec.ts. Updated README, API_CONTRACT, DATABASE, FRONTEND_PWA, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Records externally made payments only. Pending declarations reserve same-direction debt. Recipient confirmation recomputes current debt under the connection lock and posts one offsetting entry or returns 409 without changing the declaration. Cancellation and rejection release reservations. History, notifications and audit are scoped to the affected parties.

Backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 18 tests and zero failures/errors/skips including launcher for 6 passing Edge tests. Plain verify first passed with the optional browser launcher skipped. Frontend npm.cmd run format:check, typecheck and verify passed (lint, 13 Vitest and production build). Disposable PostgreSQL tests covered identity, zero debt, reservation races, changed debt and direction, retry, concurrent confirmation with same and different keys, partial and full payment, rejection/cancel, history retention and forced notification rollback. Two mobile browser contexts verified pending 4001 paise leaves balances unchanged and confirmation settles both views. No local test accounts, real payments, production deployment or remote CI.

Verified MP-008 process identity before replacing PID 21300 with the packaged MP-009 dev copy PID 25420 on 8080. Health UP. V1 through V5 confirmed successful, no new migration. Anonymous settlement list/create/confirm and previous route probes returned 401 directly and through Vite 5173. Reload or sign in after temporary key rotation. Keep current DB volume and user changes.

Next MP-010. Review BUSINESS_RULES, API_CONTRACT, DATABASE, SECURITY, DECISIONS and TESTING for disputes and consent-based corrections. Inspect V4 disputes, share_corrections, unique reversal references, pair locking and common/MoneyCommands. Preserve posted ledger history. Inbox UI remains MP-011.
