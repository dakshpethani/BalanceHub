# Development log — append dated entries

**BalanceHub: Collaborative Expense Management System**

Use chronological entries, newest at bottom. Capture actual work, including partial progress, errors and decisions; do not rewrite earlier entries to hide failures. If past evidence was wrong, append correction and update status. Keep logs concise; never paste .env, DB credentials, token, real users' emails/expenses or raw sensitive logs.

## 2026-12-25 — Documentation baseline

- Task: planning before MP-001.
- Goal: project context persisted across new Codex sessions; original PG use case and Docker DB requirement recorded.
- Created documentation: AGENTS.md, README.md and product, business rules, architecture, database, API, UI, security, Docker, test, deployment, roadmap, decisions, status and handoff specifications.
- Decisions: see DECISIONS.md; most architecture/consent/stack choices proposed defaults, not owner approvals.
- Evidence: specifications prepared. No application implementation, Docker/DB startup, migration, tests, repository access or deployment verified.
- Next: MP-001 in owner's actual BalanceHub project; then MP-002 Docker setup.

## 2026-12-25 — Owner-selected name

- Owner selected **BalanceHub** as the project name.
- Updated all applicable project paths, Java package/class names, database/role/container/volume/network names, environment-variable identifiers and documentation references.
- Retained existing MP- roadmap task identifiers for session continuity and preserved scope and functional specifications.
- Existing project folder, running containers, database records, and source code were not accessed or changed. If already created, follow the safe rename guidance in LOCAL_DEV_DOCKER.md.
- Next: MP-001, then MP-002.

## Entry template (copy and append, delete this placeholder only if replaced with an equivalent template)

### YYYY-MM-DD HH:mm (Asia/Kolkata) — MP-XXX: task description
- Working directory / branch / commit (if observed):
- Owner request/decision:
- Changed files:
- Implementation and key behavior:
- Verification commands and results:
- Bugs or blockers:
- Remaining work / next exact task:
- Status/handoff updated:

## 2026-12-25 — MP-001 and MP-002

MP-001 verified at C:\Users\DELL\BalanceHub. Git status showed main without commits and untracked AGENTS.md, README.md and docs/. git remote returned no entries. git log failed because main has no commits. Reviewed 16 Markdown files under docs. Empty backend, frontend, database and scripts directories. No prior root environment or Compose files.

Added .gitignore, .env.example, docker-compose.yml and local ignored .env. Updated README.md, docs/LOCAL_DEV_DOCKER.md, PROJECT_STATUS.md, HANDOFF.md and DEVELOPMENT_LOG.md. PostgreSQL only. No schema changes.

git check-ignore -v .env matched .gitignore line 1. Initial Docker pipe unavailable. docker desktop start --detach succeeded and docker info reported 29.8.1. Compose v5.5.1. No matching BalanceHub containers or volumes or listener on 5433 observed. docker compose --env-file .env.example config --quiet exited 0 with a process-only dummy password. docker compose config --quiet exited 1 with blank local POSTGRES_PASSWORD. No startup, health, authenticated SQL or application tests run.

MP-002 blocked pending owner entry of POSTGRES_PASSWORD in ignored .env outside chat. Next run docker compose config --quiet. Recheck existing container, port and volume before docker compose up -d --wait postgres. Check docker compose ps and inspect the persistent balancehub_data mount (usually balancehub_balancehub_data). Verify authenticated TCP psql with current_database(), current_user and server version. Preserve any existing data. Stop after MP-002.

## 2026-12-25 — MP-002 port change

MP-001 verified. C:\Users\DELL\BalanceHub remains on main without commits. Owner reserved the previous host ports for another project. The earlier listener check did not establish availability. Only BalanceHub was changed.

Updated docker-compose.yml, .env.example, README.md and docs/{DATABASE,DECISIONS,LOCAL_DEV_DOCKER,BalanceHub_Development_Handbook,PROJECT_STATUS,HANDOFF,DEVELOPMENT_LOG}. Host JDBC URL is jdbc:postgresql://localhost:5435/balancehub. Docker clients use postgres:5432. Existing .gitignore passed git check-ignore for .env and .env.local. No change needed to ignore rules or local credentials.

Exclusive Windows TCP bind to 127.0.0.1:5435 succeeded and was released. Docker Engine 29.8.1 showed no balancehub-db or matching volume. docker compose --env-file .env.example config --quiet exited 0 with a process-only dummy password. Resolved postgres:17, balancehub-db, balancehub, balancehub_admin, 127.0.0.1:5435 to 5432 and explicit balancehub_data at /var/lib/postgresql/data. No volume migration required. Local docker compose config --quiet exited 1 with blank POSTGRES_PASSWORD.

MP-002 BLOCKED. Owner must save a strong POSTGRES_PASSWORD in ignored root .env outside chat. Next run docker compose config --quiet, recheck port and existing resources, then docker compose up -d --wait postgres. Check docker compose ps and the mount. Verify authenticated SQL through host port 5435 with SELECT current_database(), current_user, version(). Startup, health and SQL checks remain unrun. No application tests exist. Stop after MP-002.

## 2026-12-25 — MP-002 VERIFIED

MP-001 and MP-002 verified in C:\Users\DELL\BalanceHub on main with no commits. Moved local password from untracked .env.example to ignored .env and restored blank template field. Neither file staged. Updated PROJECT_STATUS.md, HANDOFF.md and DEVELOPMENT_LOG.md.

docker compose config --quiet initially exited 1 with blank .env password, then 0 after correction. Exclusive loopback bind passed. docker compose up -d --wait postgres exited 0. docker compose ps showed healthy balancehub-db on 127.0.0.1:5435 -> 5432. docker inspect confirmed balancehub_data mounted at /var/lib/postgresql/data. Windows TCP connect passed. Authenticated psql via host.docker.internal:5435 exited 0 and returned balancehub, balancehub_admin, PostgreSQL 17.12, server port 5432 and zero public tables. No application tests exist.

Leave PostgreSQL running and preserve the volume. Scope ends here. When authorized, start MP-003 by reviewing ROADMAP, ARCHITECTURE, DATABASE and TESTING and inspecting backend before scaffolding Spring Boot. Flyway owns schema.

## 2026-12-25 — MP-003 VERIFIED

C:\Users\DELL\BalanceHub, main, no commits. MP-001 and MP-002 remain verified. Added backend/pom.xml, Maven Wrapper scripts and properties, com.balancehub application and security config, dev/prod YAML, test profile and PostgreSQL integration suite. Updated README, ARCHITECTURE, DATABASE, LOCAL_DEV_DOCKER, TESTING, BalanceHub_Development_Handbook, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Temurin 21.0.13.1, Spring Boot 4.1.3, Boot-managed Jupiter 6.0.3 and Testcontainers 2.0.5. Wrapper generation initially lacked a POM and succeeded after adding it. PostgreSQL rejected Asia/Calcutta from the Windows JVM. Set UTC at application startup and tested the session zone. Disabled extra probe groups to satisfy status-only health. Final backend command .\mvnw.cmd -B -ntp verify exited 0 with 3 passed, 0 failures/errors/skips. Tests used isolated postgres:17.

Packaged dev JAR used a temporary loopback port (49705) and BalanceHub on localhost:5435. Invoke-RestMethod GET /actuator/health returned UP. docker compose exec -T postgres psql confirmed only flyway_schema_history and zero applied migrations. Temporary JVM stopped. Leave the local database and volume intact. No V1 until MP-005. No frontend, remote CI, deployment or production smoke checks run.

Next MP-004. Inspect git status and frontend, then review ROADMAP, FRONTEND_PWA, API_CONTRACT and TESTING before scaffolding React TypeScript Vite. No MP-003 blockers. Keep secrets out of Git.

## 2026-12-25 — MP-004 VERIFIED

C:\Users\DELL\BalanceHub on main, no commits. MP-001 through MP-003 previously verified. Added frontend package and lockfile, TypeScript, Vite, Tailwind, ESLint and Playwright configuration, index.html, public/wallet.svg, src/main.tsx, style.css, api/client.ts and tests, e2e navigation tests and output ignores. Updated README, FRONTEND_PWA, LOCAL_DEV_DOCKER, BalanceHub_Development_Handbook, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Node 24.16.0, npm 11.13.0, React 19.3.1, TypeScript 6.0.3, Vite 8.4.6. Initial production build failed on unavailable Manrope latin.css and first browser run had an overview timeout. Switched to packaged index.css. From frontend, npm.cmd run format:check, typecheck, verify and test:e2e all exited 0 on rerun. ESLint, TypeScript, 9 Vitest tests, production build and 4 Edge tests passed at 320/375/768/1440 px. Inspected production screenshots at 375 and 1440 and rechecked after mobile CSS adjustments. Test servers stopped. No backend, DB or deployment checks run this frontend-only session.

Preview only, no live accounts or balances. For local viewing run npm.cmd run dev in frontend and open http://127.0.0.1:5173. Next MP-005. Review ROADMAP, DATABASE, SECURITY, API_CONTRACT and DECISIONS against SecurityConfig and the frontend client, then implement V1 and registration with PostgreSQL integration tests. Preserve ignored .env and database volume.

## 2026-12-25 — MP-005 VERIFIED

C:\Users\DELL\BalanceHub on main, no commits. MP-001 through MP-004 previously verified. Added V1 users and refresh_sessions, account controller and services, JWT validation, security filters, origin and custom header checks, limits and PostgreSQL integration tests under backend/src plus dependencies in backend/pom.xml. Updated frontend/src account forms, routing, session and API helpers, CSS, Vite proxy and frontend/e2e. Synchronized README, SECURITY, API_CONTRACT, DATABASE, FRONTEND_PWA, LOCAL_DEV_DOCKER, BalanceHub_Development_Handbook, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

From backend, .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 8 tests, zero failures/errors/skips, including a launcher for 5 passing Edge tests. Isolated postgres:17 covered V1, normalized duplicate email, bcrypt, invalid credentials, JWT rejection, denied requests, concurrent rotation/replay, logout, profile and account state. Initial Playwright output caused a Surefire stream warning. Redirected to target/browser-test.log and verified again. Frontend npm.cmd run format:check, typecheck and verify passed including lint, 10 Vitest tests and production build. Browser account test used only an isolated PostgreSQL database.

Packaged dev backend on temporary port 55927 returned health UP. BalanceHub localhost:5435 reported V1 success and three tables including Flyway history. Temporary backend and test servers stopped. No local test users inserted. No deployment or remote CI run. See LOCAL_DEV_DOCKER for temporary dev JWT key and start commands. Production needs managed secrets and HTTPS. Logout revokes refresh access, issued JWTs expire within 15 minutes. Limits are process-local. No email verification or recovery.

Next MP-006. Read ROADMAP, BUSINESS_RULES, API_CONTRACT, DATABASE and SECURITY. Inspect actual Git state and V1 before adding V2 canonical connections and invite lifecycle tests with two isolated users. Preserve applied V1, ignored secrets and the local volume.

## 2026-12-25 — MP-006 VERIFIED

C:\Users\DELL\BalanceHub on main with no commits. MP-001 through MP-005 previously verified. Added V2__connections.sql, ConnectionController and ConnectionService. Updated SecurityConfig, Problems and BalanceHubApplicationTest. Added frontend Connections.tsx, connections.css and connections.spec.ts, updated main.tsx, api/session.ts, Playwright and Vite config. Updated README, API_CONTRACT, DATABASE, FRONTEND_PWA, SECURITY, TESTING, ROADMAP, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

V2 includes audit_logs early so re-invites preserve an audit trail. Authenticated pairs support exact email invite, filtered cursor list, detail, accept, reject, cancel, remove and re-invite. Financial balances and activity remain later work. Invite rate limit is process-local.

Initial verify passed with optional browser launcher skipped. First browser run hit the existing port 5173 project lock. Kept that server running and isolated Playwright on 5194 using e2e mode and its own cache. Final backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 10 tests and zero failures/errors/skips including the launcher for 6 passing Edge tests. PostgreSQL 17 Testcontainers confirmed concurrent crossed invites, permissions, canonical reuse, audit, 15 accepted pairs for six users and no seventh-user visibility. Frontend npm.cmd run format:check, typecheck and verify passed (ESLint, 10 Vitest tests, build). Packaged dev smoke on temporary port 51096 returned UP. BalanceHub on 5435 confirmed V1 and V2 success, connections and audit_logs. Temporary backend stopped. No test accounts added to local DB. No remote CI or deployment run.

Next MP-007. Inspect Git state, ROADMAP, BUSINESS_RULES, DATABASE, API_CONTRACT and ConnectionService.checkRemoval first. Add forward migrations for expenses, ledger dependencies, notifications and idempotency, reusing V2 audit_logs. Replace the V2 fail-closed guard with pair-locked net and open-item checks and test them when the financial schema exists. Preserve V1/V2, local volume and ignored secrets.

## 2026-12-25 — MP-006 authorization incident resolved

C:\Users\DELL\BalanceHub, main, no commits. Stale BalanceHub PID 2600 started 15:21:20 IST, before SecurityConfig changed at 15:22:36 and ConnectionController was created at 15:23:28. The stored MP-006 smoke log was for temporary port 51096, not the old server. Its original request logs were unavailable. jcmd confirmed PID 2600 ran from this backend directory with AccountController loaded and no ConnectionController. Invalid bearer probes with the same browser Origin and X-BalanceHub header returned 401 UNAUTHENTICATED on /users/me and 403 FORBIDDEN on GET /connections and POST /connections/requests both directly and via Vite. The pre-MP-006 chain denied unmapped routes.

Added two-user HTTP regression in BalanceHubApplicationTest.java and scripts/Test-ConnectionRoutes.ps1. Updated LOCAL_DEV_DOCKER, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG. No Spring security, proxy, database or API contract change. Backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 (11 tests, no skips, including launcher for 6 passing Edge tests). Isolated PostgreSQL covered successful authenticated list, send, accept and reject, sender 403, outsider 404 and invalid credentials 401. Frontend npm.cmd run format:check, typecheck and verify passed including lint, 10 Vitest tests and production build.

Sandbox loopback checks could not reach host listeners. Host checks succeeded. Initial process check stopped without changes because the launcher command did not match the expected path. Verified actual JVM working directory, main class and loaded classes before replacing only PID 2600 with the verified packaged dev JAR. New PID 41368 logged startup on 8080 and returned health UP. Both connection classes loaded. Root .\scripts\Test-ConnectionRoutes.ps1 -IncludeVite twice verified 401 UNAUTHENTICATED for both invalid-token requests on 8080 and 5173. Left backend and existing Vite running. No live account credentials used. New ephemeral signing key invalidates old access tokens. Reload for cookie refresh or sign in again.

Next MP-007 when authorized. Recheck live processes before launching duplicates. Review BUSINESS_RULES, API_CONTRACT, DATABASE and ConnectionService.checkRemoval. Preserve V1/V2 and reuse audit_logs. Replace the fail-closed guard with locked financial checks as schemas arrive. Connection balance and activity remain future work.

## 2026-12-25 — MP-007 VERIFIED

C:\Users\DELL\BalanceHub on main with no commits. MP-001 through MP-006 previously verified. Added expense controller, command validation, service and V3-V5 Flyway migrations under backend/src/main. Updated SecurityConfig, ConnectionService, backend integration tests and test-only registration capacity. Added frontend/src/expenses views, styling, bigint utilities and tests. Updated frontend API/session, main routes and navigation and connection browser tests. Updated README, ROADMAP, FRONTEND_PWA, DATABASE, API_CONTRACT, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Expense creation locks accepted pairs in ascending connection UUID order. Idempotency reservation, saved response, shares, audit and notifications commit together. No posted balances. Recipients see only their share and no total. Pair removal checks net, pending shares/settlements, open disputes and pending corrections. Preserve V1-V5 and reuse the existing schema.

First backend test run passed tests but Windows blocked Spring Boot repackage while PID 41368 held the output JAR. Verified and stopped only that BalanceHub JVM. Fixed frontend picker URL typecheck. Final backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 13 tests (0 failures/errors/skips) including launcher for 6 passing Edge tests. Isolated PostgreSQL covered concurrency, privacy, denied writes, pagination, guard fixtures and zero ledger posting at creation. Browser test dropped a committed response and verified the retry reused the key with one expense visible. Frontend npm.cmd run format:check, typecheck and verify passed (13 Vitest, lint, build).

Started a separate ignored dev JAR copy (PID 8888, 8080) so Maven can replace its own artifact. Dev key rotated. PostgreSQL localhost:5435 shows successful V1-V5. Health UP. Both ports 8080 and 5173 returned 401 on anonymous GET/POST expenses and invalid bearer connection probes. Vite left running. No real accounts used for testing. No remote CI or deployment. The draft and retry key live in memory only. Check expense history if the page is closed after an uncertain submission.

Next MP-008 when authorized. Inspect live processes, BUSINESS_RULES, DATABASE, API_CONTRACT, TESTING and ExpenseService. Implement authenticated share approval/rejection and payer cancellation under pair-first locks, atomic single posting on approval, dashboard and scoped balance/history. No share decisions or posted debt in MP-007.

## 2026-12-25 — MP-008 VERIFIED

C:\Users\DELL\BalanceHub on main with no commits. MP-001 through MP-007 previously verified. Changed SecurityConfig, ExpenseController, ExpenseService and BalanceHubApplicationTest. Added ledger/LedgerController and LedgerQueries. Updated frontend main, Connections, expenses/Expenses, e2e/connections.spec.ts and added Ledger.tsx and ledger.css. Updated README, API_CONTRACT, FRONTEND_PWA, DATABASE, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Recipients approve or reject only their own pending shares. Payers cancel only pending shares. A pair lock, conditional share update, unique ledger reference, transactional audit, notification and saved idempotent response protect posting. Dashboard uses a repeatable-read snapshot. Share history is scoped to both parties. No new migration.

Resumed after an interrupted compile. Re-ran compile and verify. Final backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 15 tests, zero failures/errors/skips including launcher for 6 passing Edge tests. Frontend npm.cmd run format:check, typecheck and verify passed with lint, 13 Vitest tests and production build. Isolated PostgreSQL tests verified race handling, single posting, hidden shares, approval rollback on notification failure, no posting on reject/cancel, two-sided history and six-person totals (40000 receivable, 5000 payable, 35000 net in paise). Edge confirmed opposing balances and decision workflows.

Replaced the verified BalanceHub dev JVM on 8080 with PID 21300. Health UP, V1-V5 successful. Anonymous dashboard, activity, pair balance, connections and expenses checks returned 401 directly and through Vite on 5173. No real user data used for tests, no remote CI or deployment. Browser reload may need sign-in after development key rotation.

Next MP-009 when authorized. Review BUSINESS_RULES, DATABASE, SECURITY, API_CONTRACT and TESTING against the existing V4 settlement table and pair locks. Start with sender-scoped pending reservations and concurrent over-reservation tests. Require recipient confirmation for posting. Never move real funds. Notification inbox remains MP-011.

## 2026-12-25 — MP-009 VERIFIED

C:\Users\DELL\BalanceHub on main with no commits. MP-001 through MP-008 previously verified. Added settlement/SettlementController, SettlementCommand and SettlementService, extracted common/MoneyCommands for transactional replay. Updated ExpenseService, SecurityConfig, LedgerQueries and BalanceHubApplicationTest. Added frontend/src/settlements/Settlements.tsx, updated main.tsx, Ledger.tsx and e2e/connections.spec.ts. Updated README, API_CONTRACT, DATABASE, FRONTEND_PWA, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Records externally made payments only. Pending declarations reserve same-direction debt. Recipient confirmation recomputes current debt under the connection lock and posts one offsetting entry or returns 409 without changing the declaration. Cancellation and rejection release reservations. History, notifications and audit are scoped to the affected parties.

Backend .\mvnw.cmd "-Dbrowser=true" verify exited 0 with 18 tests and zero failures/errors/skips including launcher for 6 passing Edge tests. Plain verify first passed with the optional browser launcher skipped. Frontend npm.cmd run format:check, typecheck and verify passed (lint, 13 Vitest and production build). Disposable PostgreSQL tests covered identity, zero debt, reservation races, changed debt and direction, retry, concurrent confirmation with same and different keys, partial and full payment, rejection/cancel, history retention and forced notification rollback. Two mobile browser contexts verified pending 4001 paise leaves balances unchanged and confirmation settles both views. No local test accounts, real payments, production deployment or remote CI.

Verified MP-008 process identity before replacing PID 21300 with the packaged MP-009 dev copy PID 25420 on 8080. Health UP. V1 through V5 confirmed successful, no new migration. Anonymous settlement list/create/confirm and previous route probes returned 401 directly and through Vite 5173. Reload or sign in after temporary key rotation. Keep current DB volume and user changes.

Next MP-010. Review BUSINESS_RULES, API_CONTRACT, DATABASE, SECURITY, DECISIONS and TESTING for disputes and consent-based corrections. Inspect V4 disputes, share_corrections, unique reversal references, pair locking and common/MoneyCommands. Preserve posted ledger history. Inbox UI remains MP-011.

## 2026-12-25 — MP-W01 verified after MP-009

- Added V6__personal_wallets.sql and wallet/WalletController, WalletService and WalletChoice. Updated SecurityConfig, LedgerQueries, ExpenseService, SettlementController, SettlementService and BalanceHubApplicationTest. Frontend changes cover Wallet.tsx, main.tsx, Ledger.tsx, ledger.css, Expenses.tsx, Settlements.tsx and e2e/connections.spec.ts. Updated README, handbook, requirements, business rules, architecture, database, API, frontend, security, testing, local and deployment guides, decisions, roadmap and session records.
- Private cash is opt-in for shared workflows. Opening is separate from income and debits require funds. Each side can import its confirmed payment once. No historical cash inferred. Manual cash entries cannot identify the same real-world payment independently entered with a fresh key.
- Missing net was not reproducible. Before changes, Edge displayed positive and negative values under Net balance. LedgerQueries sums posted pair nets, dashboard netPaise is receivables minus payables and Ledger.tsx reads the signed string with BigInt. Now explicitly labeled Net shared balance with a separate cash card. The signed-out preview and failed dashboard reads do not show totals.
- Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0, 20 tests, no failures, errors or skips, including the launcher for 6 passing Edge tests. PostgreSQL verified 500000 less 60000 leaves 440000 paise immediately. Browser verified all manual kinds, 489999 after a retried bill, 494000 after receipt and shared zero and both signs. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, 13 Vitest tests and production build.
- Local BalanceHub backend replaced verified PID 25420 with PID 30064, backend/target/balancehub-dev-20261225171059.jar. Health UP on 8080, PostgreSQL 17 on 5435 with Flyway V1 through V6 successful, zero missing wallets. Anonymous GET wallet and GET/POST wallet/transactions returned 401 on 8080 and Vite 5173. Reload and sign in after temporary dev key rotation. Authenticated test writes used disposable PostgreSQL only. No remote CI, deployment or commit.
- Next MP-010 on authorization. Review correction rules and V4 share_corrections before implementing consented reversals. Add a regression asserting debt corrections leave wallet history unchanged.

Initial JDBC compilation failed on untyped optional queries. Replaced them with row list lookup. The first replay assertion compared serialized key order and now compares parsed JSON. Plain Maven verify passed with browser launcher skipped before the full suite. Corrected frontend API path typing after typecheck failed. Final checks above supersede these failures.

## 2026-12-25 — MP-010 VERIFIED

Added dispute/DisputeController and DisputeService. Updated SecurityConfig, LedgerQueries and BalanceHubApplicationTest. Added frontend/src/expenses/ShareIssues.tsx and updated Expenses.tsx, Ledger.tsx and e2e/connections.spec.ts. Updated README, API_CONTRACT, DATABASE, SECURITY, FRONTEND_PWA, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG.

Use Expenses → original bill → Report a problem. Mutual dismissal keeps debt posted. The requester may cancel a pending correction. Only the counterparty can approve or reject. Approval posts one opposite entry, marks the share and active dispute REVERSED and preserves actual cash. V4 already supplied constraints and ConnectionService already checked unresolved items. No migration required.

Plain Maven verify passed 21 tests counted with one optional launcher skipped before adding the rollback scenario. Final backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 22 tests, no skips, failures or errors. Includes launcher for six passing Edge tests. Covered participant isolation, dismissal, cancellation, rejection, duplicate replay, reversal after settlement, removal guards, immutable cash history and forced notification failure rollback on disposable PostgreSQL. Mobile scenario verified shared net −₹40.01 and wallet ₹4,940.00. Frontend npm.cmd run format:check, typecheck and verify passed including lint, 13 Vitest tests and build.

Local dev backend replaced verified PID 30064 with 36128. Health UP, V1–V6 successful and zero missing wallets. Anonymous history, creation, dismissal request and approval probes returned 401 on 8080 and Vite 5173. Sign in again after dev key rotation. No authenticated writes to local accounts, deployment, remote CI or commit. Main still has no commits.

Next MP-011 when authorized. Inspect V5 notifications and API_CONTRACT, then implement actor-scoped inbox reads and unread handling with isolation tests before wiring navigation and polling.

## 2026-12-26 — MP-011 VERIFIED

The previous handoff ended at MP-010. Resumed the saved synchronization changes, including the connection filter fix. The first run on December 25 failed because sending an invitation selected Pending and kept showing Request sent even after acceptance. Connections.tsx now selects All and suppresses stale mutation status. The fresh two-session test observed acceptance without a reload.

Changed backend notification/NotificationController and NotificationService, SecurityConfig, ConnectionService, SettlementController, SettlementService, V7__sync_indexes.sql and BalanceHubApplicationTest. Frontend changes cover Notifications.tsx, main.tsx, Connections.tsx, Ledger.tsx, ledger.css, settlements/Settlements.tsx and e2e/connections.spec.ts. Updated README, handbook, product, business, architecture, API, database, security, frontend, testing, local development, deployment, decisions and session documents.

Private persistent notifications and read state drive three-second visible-session polling with focus and reconnect checks. Settlement cash tracking defaults on. Each party may explicitly exclude funds outside their wallet. Only the receiver decides. Rejection and cancellation never imply a refund. The isolated test verified ₹500 outstanding until approval of ₹200, then ₹300 on both dashboards, one debit on duplicate replay, one receipt and retained rejected history. Concurrent conflicting amounts produced one 201 and one 409.

Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 23 tests, zero failures, errors or skips, including the launcher for 7 passing Edge tests. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, 13 Vitest tests and production build. Authenticated writes used isolated PostgreSQL. No real-account financial writes, remote CI, deployment, commit or push.

Docker was initially unavailable after resuming. Docker Desktop recovered, balancehub-db healthy on 5435 with balancehub_data. Local dev started backend PID 27952 from backend/target/balancehub-dev-20261226085731.jar on 8080 and Vite PID 15012 on 5173. Health UP. Flyway V1–V7 succeeded. Unauthenticated notification list, count, read, read-all, incoming payments, dashboard, wallet and connections returned 401 directly and through Vite. Sign in again if needed after the temporary key change.

Next MP-012 when authorized. Inspect frontend/index.html, Vite configuration and public assets against FRONTEND_PWA and SECURITY. Start with installability and verify private APIs remain excluded from offline caching.

## 2026-12-26 — MP-012 VERIFIED in automated checks

BalanceHub now has a standalone web manifest, original PNG icons, browser install prompt and profile guidance. Public recovery assets are isolated from session data. The worker precaches eight files and clears older BalanceHub shell caches on activation. The app disables writes offline and never replays a paused mutation. The retry button checks HEAD / before reloading. Mobile safe areas, touch targets, keyboard skip navigation and focus indicators are included.

Changed frontend/index.html, package.json, playwright.config.ts, vite.config.ts, public/{manifest.webmanifest,sw.js,offline.html,offline.css,offline.js,icon-192.png,icon-512.png,maskable-512.png,apple-touch-icon.png}, src/{Pwa.tsx,main.tsx,Account.tsx,style.css,api/client.ts,api/client.test.ts,api/session.ts} and e2e/{account.spec.ts,pwa.spec.ts}. Updated README, FRONTEND_PWA, ARCHITECTURE, SECURITY, TESTING, DEPLOYMENT, handbook and session records. No backend, schema, API or financial rule changes.

Frontend npm.cmd run format:check, typecheck and verify exited 0, including lint, 15 Vitest tests and production build. Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 with 23 tests, zero failures, errors or skips. Its launcher ran eight passing Edge tests against the production build and disposable PostgreSQL, including the two-session payment regression. Tested navigation at 320, 375, 768 and 1440 pixels. The local Vite site at 127.0.0.1:5173 returned HEAD 200. Edge in a temporary non-private profile reported zero manifest and installability errors.

No OS installation, physical Android/iOS checks, production deployment, remote CI, commit or push. Browser prompt handoff was simulated and obsolete cache cleanup was tested with a seeded older cache. Check actual standalone launch and worker replacement on target devices before pilot use. Keep existing local data.

Next MP-013 when authorized. Read TESTING and the six-person acceptance cases, compare automated coverage to the pilot checklist and identify remaining gaps. Obtain owner approval before any real pilot.

Initial lint flagged undeclared worker globals. Added explicit declarations. Initial browser verify had one failure in the offline retry test. With a second Edge debugging session attached, navigator.onLine reported true while requests failed. Changed retry to check a credential-free network response, detached the manifest inspection session and reran the focused test successfully with an intentionally disconnected API. Full verification then passed. Private Edge diagnostics initially reported in-incognito only, resolved by checking a temporary non-private test profile.

## 2026-12-26 — MP-013 VERIFIED for owner-selected synthetic scope

No real-user pilot, invitations, deployment, live data export, device installation, commit or push. See PILOT_CHECKLIST.md for steps, expected values, stop conditions and unrun live gates. Main remains uncommitted. No public API or schema change.

Changed backend test files BalanceHubApplicationTest, expense/ExpenseSplitTest, PilotDatabase and PilotReads. Added scripts/Backup-BalanceHub.ps1 and docs/PILOT_CHECKLIST.md. Updated frontend/src/api/session.test.ts and frontend/src/expenses/money.test.ts. Updated README, TESTING, ROADMAP, DECISIONS, DATABASE, LOCAL_DEV_DOCKER, handbook and the three session records.

Backend .\mvnw.cmd -B -ntp "-Dbrowser=true" verify exited 0 twice, including the final pagination and restored constraint checks. Final 25 tests with no failures, errors or skips, including launcher for 8 passing Edge tests. Frontend npm.cmd run format:check, typecheck and verify exited 0 including lint, final 20 Vitest tests and production build.

Six authenticated users, 15 pairs and a separate outsider were exercised through the API. ₹600 lunch, ₹300 reverse-direction dinner and confirmed ₹50 payment left the original payer with ₹400 shared receivables, no payables and ₹4,350 in cash. A held ₹750 and no shared debt. Four others owed ₹100 each. Every pair was antisymmetric and the six nets summed to zero at each checked stage. Two browser sessions verified synchronization separately.

Final p95 in milliseconds, 60 timed reads per route with six concurrent users after warm-up. Dashboard 40.339, expenses 6.849, settlements 5.333, wallet history 7.541, notification count 4.066 and activity 15.068. All under 500 ms locally. Earlier rehearsal also met target.

Populated V6 to V7 migration and validation passed. Restoring a full synthetic dump matched all 15 public tables and five named triggers. Direct restored-copy guard checks passed. Local schema-only script exited 0 and decoded backups/balancehub-schema-20261226T035032393Z.dump, ignored by Git. No full owner backup or restore performed. Docker Compose config quiet passed. BalanceHub PostgreSQL healthy on 127.0.0.1:5435. Frontend and health HTTP 200, admin probes 403 and anonymous financial/inbox probes 401.

Editing incident: the existing untracked session.test.ts was overwritten while adding tests. No Git objects or alternate repository copy were available to recover its exact original contents. Replacement coverage checks single-flight refresh, one retry with exact body and key, account switch, revocation and logout. Original test equivalence cannot be confirmed. Production session code was unchanged.

Next MP-014 only when authorized. Inspect existing build and CI configuration before preparing CI and local container builds. Keep a real pilot, physical-device acceptance, coverage measurement, hosted smoke and release approval separate.

## 2026-12-26 · DB-SEC IN PROGRESS · supersedes earlier next-task notes

Owner approved the Vercel and Render architecture and limited current work to database security. MP-013 synthetic scope remains verified. Real pilot, MP-014 and deployment stay deferred.

Read-only local audit found PostgreSQL 17.12 at V7, admin ownership of 15 tables and two trigger functions, and 12 admin sessions including inspection. Both restricted roles exist. Migration lacked Flyway history access. App lacked required audit reads and wallet row locking. See [evidence and cutover](DATABASE_SECURITY.md).

Implemented local ownership preparation, Flyway V8 column grants and wallet protection, separate migration command, app-only startup checks and integration fixtures. Backend `./mvnw.cmd -B -ntp -Dbrowser=true verify` passed 25 tests with zero failures, errors or skips on disposable PostgreSQL, including synthetic dump/restore and restricted runtime workflows. Quiet Compose validation exited 0 and Git ignores .env. No frontend changes or separate frontend verification this phase.

Next action — recheck ignored .env for nonempty SPRING_DATASOURCE_PASSWORD and SPRING_FLYWAY_PASSWORD by name only. Both absent at last check. Verify both logins against loopback, then follow DATABASE_SECURITY.md for downtime, protected backup and isolated restore before ownership transfer. No local role changes, V8 application, post-cutover smoke, managed DB checks or deployment performed. Do not restart the new API against V7 or fall back to admin.

Changed .env.example (blank admin placeholder, split credentials), database/prepare-local-roles.sql, V8__runtime_privileges.sql, BalanceHubApplication.java, application.yml, application-dev.yml, BalanceHubApplicationTest.java and PilotDatabase.java. Updated README and docs for ARCHITECTURE, DATABASE, DATABASE_SECURITY, SECURITY, DEPLOYMENT, ROADMAP, DECISIONS, LOCAL_DEV_DOCKER, BalanceHub_Development_Handbook, TESTING, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG. No owner data, secrets or Docker volumes changed.

## 2026-12-26 · DB-SEC local V8 applied · supersedes pre-cutover notes

Moved both supplied role password entries from the untracked template to Git-ignored .env and blanked the template fields. No password resets. Compose validation and both TCP logins passed. Paused only the identified old BalanceHub API. Left idle psql untouched. Created a Windows CurrentUser DPAPI-encrypted full backup and successfully restored it on isolated PostgreSQL 17. Compared all public table counts and owners, triggers, history and ledger and wallet sums. Rehearsed role preparation and V8 on that copy.

Local balancehub_data preserved. Flyway applied V8 as balancehub_migration, validated eight migrations twice and reported no pending work on repeat. Verified migration ownership of 15 tables and two functions, six enabled triggers, restricted default function ACLs and column updates. App lacks TEMP, schema CREATE, history reads/writes, ledger UPDATE and all application table DELETE/TRUNCATE/TRIGGER grants. API restarted on 127.0.0.1:8080 (PID 15268 at verification), health UP, all ten JDBC sessions balancehub_app. Anonymous dashboard, wallet history and notification count returned 401. Prior 25-test synthetic suite passed. No rerun of full suite or frontend tests during local cutover.

Next action — verify signed-in dashboard, notification count and wallet history with an authorized synthetic local account. No account credentials used or records created for this check. Do not repeat V7 ownership preparation. No deployment, MP-014 or real pilot authorized.

Initial login check stopped on absent local keys. Initial maintenance check blocked on eleven clients, resolved after identifying ten API connections and one idle psql session. First post-cutover audit misqualified catalog tables as public. Corrected schema qualification and reran successfully. Changed .env (ignored), .env.example, local DB ownership and V8 grants, DATABASE_SECURITY, PROJECT_STATUS, HANDOFF and DEVELOPMENT_LOG. No source changes.

## 2026-12-26 · Phases 1 and 2 complete within the approved local scope

Official title and manual settlement scope aligned. F18 retired. Keep BalanceHub branding, method metadata, all existing identifiers and V1–V8 unchanged. The earlier V8 cutover evidence stands. Owner selected disposable PostgreSQL only for signed-in verification. The new restrictedRuntimeServesSignedInAccount test passed registration, login and dashboard, wallet summary, history and unread count under balancehub_app. No persistent account, fresh live smoke, production DB validation or deployment. No current blocker for Phase 3.

**Next task — Phase 3 personal accounting.** Trace WalletService.java, Wallet.tsx, dashboard totals and V6 against an opening 500000 paise, shared payment 60000 and partial receipt. Add any missing regression for 440000 remaining before receipt, unchanged cash on debt-only correction and exactly one credit on actual receipt. Use disposable data. Specify personal categories, monthly allowance and manual fund sources before API or schema changes. Do not repeat role preparation or start CI or hosting.

Frontend npm.cmd run format:check and npm.cmd run verify passed including lint, 20 Vitest tests, typecheck and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 26 tests, no failures, errors or skips, including 8 Edge cases through the browser harness. All six synthetic latency checks passed and restore verified 15 tables and five history/provisioning triggers. Docker Compose quiet validation passed.

First combined run failed in the login helper before concurrent withdrawals. The suite makes 61 attempts against a 60 per-address allowance. The original missing token response had no recorded status. Added an explicit HTTP 200 assertion and set only the test profile to 100 logins. Production settings and failure throttling unchanged. Full rerun passed.

Changed AGENTS.md, README.md and all 18 docs Markdown files for identity, scope, audit and continuity. Code and tests touched backend/pom.xml, BalanceHubApplicationTest.java, application-test.yml, frontend/index.html, public/{offline.html,manifest.webmanifest,sw.js}, src/main.tsx, src/settlements/Settlements.tsx and e2e/pwa.spec.ts. Offline cache v3 refreshes metadata.

## 2026-12-26 · Phases 3–6 implemented and tested on disposable PostgreSQL

**Environment boundary.** The owner authorized disposable instances only. V8 and balancehub_data remain on their original services at 127.0.0.1:5435. The new backend requires V10. Do not restart the preserved API with this source or apply these migrations to it. See [private stack instructions](LOCAL_DEV_DOCKER.md).

| Phase | Implemented | Evidence and remaining limits |
| --- | --- | --- |
| 3 | Manual cash/bank labels, categories, owner-led groups with invitation consent, percentage allocation, payment reference and reasoned receiver dispute | Verified a 500000 opening, 60000 debit, pending approval, rejection without credit and one 20000 partial receipt after replay. A dispute closes the record as rejected. A new record is needed to resubmit. |
| 4 | Allowance and budget plans, daily calculation, category and low-funds alerts, recurring reviews, templates, reminders, monthly reports and filtered CSV | Rounding, low funds, deduplication, simultaneous recording, next-month projection, private reads and CSV download checked. Reports load the selected month in one response. Large monthly histories need profiling. |
| 5 | Budget navigation, compact dashboard link and spending summary, responsive review and reporting controls | Edge coverage includes 320, 375, 768 and 1440 navigation and a 360px budget flow. Physical-device and student testing remains pending. |
| 6 | Multi-stage Java and nginx builds, private Compose network, role and migration jobs, health gates and non-root application containers | Fresh V10, restricted JDBC identity, no published API or DB port, frontend isolated from DB, proxy authentication and reads verified. Only loopback HTTP for the test frontend. |

**Next task if authorized** — Phase 7, inspect the uncommitted repository and design GitHub Actions verification and Trivy image scans. Do not publish to GHCR, push, deploy or spend without approval. No Phase 7 work started.

Changed V9__financial_details.sql, V10__planning.sql, BalanceHubApplication, SecurityConfig, ExpenseCommand/Service, SettlementCommand/Controller/Service, WalletService, BudgetAlerts, PlanningController and PlanningService, BalanceHubApplicationTest, PilotDatabase and BudgetTest. Frontend work covers main, Wallet, Ledger, Notifications, Expenses, Settlements, Planning, planning.css, percent.ts, its unit test and planning.spec.ts. Added both Dockerfiles and .dockerignore files, frontend/nginx.conf, compose.sandbox.yml, database/sandbox-roles.sql and scripts/Test-PrivateStack.ps1. Updated README, agent guidance, specifications, roadmap, runbooks and continuity documents.

Frontend npm.cmd run format:check and npm.cmd run verify passed lint, 21 unit tests, type checking and Vite production build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 29 tests with zero failures, errors or skips, including the browser harness with nine Edge scenarios. Six synthetic latency checks passed. PostgreSQL dump and restore matched 20 public tables and all six history/provisioning triggers. The focused two-test run also passed. scripts/Test-PrivateStack.ps1 -Build verified all three health checks, SPA fallback, role separation, private ports, registration, login, token refresh and four protected reads. Interactive pause was not exercised.

Initial frontend image build omitted tsconfig.json from the context. Type checking also found an extra dispute control in the compact row. The first Compose health assertion ran before nginx completed its first probe. Fixed the allowlist, limited disputes to detail view and waited for Docker health. Reruns passed. No migrations executed on the preserved volume.

## 2026-12-26 · Existing local database upgraded to V10

The owner authorized migration of the existing database, superseding the earlier disposable-only migration restriction. Synthetic accounts remain disposable only. The original volume balancehub_data on balancehub-db, PostgreSQL 17.12, 127.0.0.1:5435/balancehub was verified before the change. V1–V8 had succeeded. V9 and V10 had previously run only in isolation. Normal startup deliberately disables Flyway and the guard queried missing V10 monthly_limits.

A new full Windows CurrentUser DPAPI archive at backups/balancehub-v8-20261226110104.dump.dpapi restored successfully on isolated PostgreSQL 17. Table counts, owners, triggers, checksums and money totals matched. V9 and V10 rehearsed successfully. All ten packaged SQL files matched source. Ran the same one-shot --migrate entry point as compose.sandbox.yml using the host JDBC URL and balancehub_migration. Flyway applied V9__financial_details and V10__planning. The second run validated ten with none pending. Existing application row counts, wallet and ledger sums and V1–V8 checksums were unchanged.

Migration owns all 20 tables and both trigger functions. Six triggers enabled. Verified five new tables, six added columns and three explicit indexes. V9/V10 supplied the required grants without manual changes. The app can select and insert on the five tables, with updates limited to group_members.status, monthly_limits.amount and planned_items.active. New settlement decision grants are disputed and decision_reason. No schema creation, TEMP, Flyway history access or immutable ledger and wallet history updates/deletes. No privileged role flags.

Restarted the local API on 127.0.0.1:8080 (PID 18496 at verification). Startup guard passed, health UP, ten JDBC sessions as balancehub_app. GET /api/v1/planning and ?month=2026-12 returned 401 anonymously as requested. Five focused Maven tests passed with no failures, errors or skips including authenticated budget and wallet checks on disposable PostgreSQL. No signed-in live test, persistent test account or frontend restart. No application or migration files changed.

Resume by checking health and latest Flyway history before further development. Do not repeat ownership preparation or V9/V10. Phase 7 remains pending approval.

## 2026-12-26 · Budget resolution, module audit and personal spending correction

The owner confirmed that the V10 migration resolved the Budget startup issue. A separate accounting error was then reproduced. The old report and warnings counted the full shared wallet debit and both settlement flows. The corrected backend uses personal entries and only the actor's SELF or APPROVED shares, assigned to the expense month. The ₹1,000 bill now consumes ₹400 of the ₹500 Entertainment limit. Wallet cash flow remains ₹1,000. Income excludes settlements. No schema change, data repair, notification deletion or ledger modification.

The owner authorized restarting only the verified BalanceHub API. Confirmed the prior JAR, port and working directory, then restarted the tested build on 127.0.0.1:8080. PID 11952 at verification, health UP, ten JDBC sessions as balancehub_app, anonymous planning 401. No live test account or frontend restart. Signed-in checks used disposable PostgreSQL.

**Verification.** Frontend format:check and npm.cmd run verify passed, including lint, 21 tests, type check and build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 30 tests with zero failures, errors or skips. Nine Edge scenarios passed, including both budget views after settlements. All six synthetic latency checks passed and restore matched 20 tables and six triggers. scripts/Test-PrivateStack.ps1 -Build passed with non-root read-only images, private DB and API, V10, restricted login, proxy authentication, refresh and protected reads. The optional persistent overlay passed configuration checks only. It has not been started.

**Next action.** Use the [local Docker runbook](LOCAL_DEV_DOCKER.md) for any future private-volume switch. Obtain a maintenance window and verify a fresh backup restore before changing the active network. No live port change, cloud deployment or Phase 7 authorization.

Changed BudgetActivity, PlanningController, BudgetAlerts, WalletService, ExpenseService, LedgerQueries, BalanceHubApplication and BalanceHubApplicationTest. Frontend changes cover Planning, Settlements, sw.js, connections.spec.ts and pwa.spec.ts. Added compose.private.yml, hardened compose.sandbox.yml and Test-PrivateStack.ps1. Updated business rules, API, architecture, testing, security, PWA, deployment, decisions, local runbook and continuity documents. Before fixes the template and disputed-activity assertions failed, followed by a failing ₹400 allocation assertion in the new budget regression. Focused reruns and full verification passed.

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

## 2026-12-26 · GitHub initialization

The owner approved a public initial snapshot on main using the configured Git identity. Created [dakshpethani/BalanceHub](https://github.com/dakshpethani/BalanceHub) and configured origin after confirming the remote had no refs. Git was already initialized locally. Reviewed 135 staged paths, including the empty secret placeholders in .env.example. Local credentials, backups, dependency directories, test artifacts and build output remain excluded. Added .gitattributes and set the Maven shell wrapper to executable with LF endings.

This session is repository initialization only. Earlier no-remote and untracked-file notes are historical. No development branch, application changes, service restart or database operation. No tests rerun for this metadata-only change. Verify the published branch with git status -sb and git ls-remote origin refs/heads/main. Pending account recovery, email verification and CI work await a separate request.

## 2026-12-26 · Account recovery development branch

Implemented sandbox password recovery and email verification on feature/account-recovery. V11 adds challenges and verification status. Auth now checks live session families and reset revokes existing sessions. Added account screens, disposable inbox configuration, security tests and browser coverage. No real email, live migration, service restart, commit or push. The preserved database remains on V10.

Changed the auth controllers, accounts, token and security classes, runtime guard, V11 SQL, Java tests, frontend account/session files and Playwright spec, sandbox Compose, frontend Dockerfile, smoke script, README and technical specifications.

Maven -Dbrowser=true verify passed 31 tests with zero skips, failures or errors, including the Edge runner (10 browser cases passed). Restore verified 21 public tables and six triggers. All six performance targets passed. Frontend format:check and verify passed including lint, 21 unit tests, type checking and build. Test-PrivateStack.ps1 -Build passed V11, private networking, role, refresh and synthetic inbox checks. Production email and live V10 upgrade were intentionally untested.

Next, review production delivery and recovery abuse controls before enabling any external transport. Keep local-inbox restricted to disposable tests. Do not start this branch against V10. Obtain separate approval and rehearse backup and restore before any persistent migration.

## 2026-12-26 · Mandatory verification and SMTP development

Local feature/account-recovery now supports opt-in SMTP delivery and verification for all accounts before application access in SMTP mode. V12 adds shared PostgreSQL throttles for request and confirmation attempts. The frontend gates access and the private test stack exercises verification with synthetic addresses. The owner requested local changes only pending real mail testing. No real email, credentials, persistent database operations, commit, push or deployment. The existing database stays on V10.

Updated backend mail dependencies, auth, verification policy, security filter, runtime guard, V12 SQL, integration and mail tests, environment template, frontend account/session/navigation, Docker build, Edge test, sandbox Compose and smoke script, README and specifications. The initial migration draft failed the startup guard due to a direct DELETE grant. Replaced it on fresh disposable fixtures with a restricted cleanup function. The first loopback SMTP test used incorrect line endings. Fixed the fixture and reran it.

Maven -Dbrowser=true verify passed 34 tests with no skips or failures, including the browser runner (10 Edge cases passed). Restore verified 22 tables and six triggers. All six performance checks passed. A subsequent targeted AccountDeliveryTest run passed all three mail tests including the added loopback STARTTLS refusal case. Frontend format:check and verify passed lint, 21 tests, type checking and build. Test-PrivateStack.ps1 -Build passed V12, restricted role, network isolation, unverified 403, verification, financial reads, refresh and local recovery delivery. No real provider or successful SMTP TLS exchange tested.

Next, arrange an approved mail provider, sender and controlled recipient for a disposable V12 delivery test following DEPLOYMENT.md. Check SMTP egress, actual receipt, delivery failures and proxy IP handling. Review the in-memory queue and support for users without inbox access. Do not point this branch at V10. Persistent migration requires separate approval and a fresh backup and restore rehearsal.

## 2026-12-26 · End-of-day checkpoint

All remaining work is pending. The owner requested a local commit on feature/account-recovery. Publication and persistent changes remain deferred. See [the pending checklist](ROADMAP.md#pending-work). Updated ROADMAP.md, PROJECT_STATUS.md, HANDOFF.md and this log. Reviewed the branch contents and empty SMTP placeholders. No tests rerun for this documentation and Git checkpoint. The verification results and limitations above still apply.

Next, arrange an approved sender and controlled recipient for an SMTP test on disposable V12 PostgreSQL. Follow DEPLOYMENT.md. Keep the existing V10 instance and services untouched.

## 2026-12-27 · Account security

On feature/account-recovery after fecf4c5, V13 adds persistent SMTP requests, retry leases, restricted expired-session cleanup and runtime privilege checks. Account endpoints trust forwarded IPs only from explicitly configured peers. The [lost-inbox recovery proposal](RECOVERY_CODES_PROPOSAL.md) is for review only. No recovery-code feature, external mail, persistent migration, commit or push. V10 remains untouched.

Changed backend auth controllers, delivery and session handling, client IP resolution, maintenance scheduler, application configuration and startup guard, V13 SQL, Java tests, .env.example, private-stack smoke script, README and account security, database, API, testing, deployment, decision and roadmap documents.

Docker was initially offline. After starting Docker Desktop, all five focused tests passed. Maven -Dbrowser=true verify passed 37 tests with no skips or failures, including the browser runner (10 Edge cases passed). All six performance targets passed. Restore verified 23 tables and six triggers. Test-PrivateStack.ps1 -Build passed private V13 checks including verification and restricted reads. Frontend verify passed lint, 21 tests, type checking and build. format:check and git diff --check reported the pre-existing trailing space in frontend/src/expenses/Expenses.tsx line 118. That owner edit is preserved. Interrupted delivery was simulated by abandoning a committed lease. Real SMTP, process restart and the public proxy path were not tested.

Next, wait for the owner to configure the four BH_SMTP settings locally and explicitly authorize a controlled recipient. Then test STARTTLS, receipt, retry, verification and password reset on disposable V13 only, following DEPLOYMENT.md. Review the recovery-code design before implementation. Do not point this branch at V10 or publish without separate approval.

## 2026-12-27 · Controlled SMTP acceptance

The owner approved a single controlled verification and reset test to the configured sender only. Moved the four SMTP settings from the tracked example into ignored .env and restored blank placeholders. Neither the index nor HEAD had populated SMTP fields. SmtpSmokeIT passed Maven verify on disposable V13 PostgreSQL (one test, zero failures, errors or skips). The provider accepted both messages using required STARTTLS. The test consumed codes in memory, verified wallet denial then access, and confirmed that password reset revoked the session, rejected the old password and accepted the new one. No live database changes, commit or push. The full suite was not rerun for this test-only addition.

Confirm inbox receipt of both messages with the owner without collecting codes. Do not resend without fresh approval. The recovery-code proposal and real proxy review remain pending. Keep the V10 database and existing services untouched.

Updated .env.example, SmtpSmokeIT, TESTING, ROADMAP, PROJECT_STATUS and HANDOFF. The generated test reports contained neither the sender address nor SMTP password. Existing Expenses.tsx whitespace remains untouched.

## 2026-12-27 · Inbox receipt confirmed

The owner confirmed receipt of both messages from the controlled SMTP test. Updated ROADMAP, HANDOFF and PROJECT_STATUS. No resend or test rerun was needed. Next, review the lost-inbox recovery proposal before implementation.

## 2026-12-27 · Registered email delivery

Implemented registered-user email delivery locally on feature/account-recovery. V14 reuses committed notifications as the activity outbox. A single opt-in preference covers connection requests, shared expenses, settlement requests and confirmations, payment reminders and budget alerts. Registration queues a welcome and verification email. Verification and recovery use the registered address independently of activity consent. BH_SMTP_FROM remains the sender only. Gmail SMTP and Resend HTTPS are optional under smtp-inbox. No live email, persistent migration, service change, commit or push in this task.

Updated auth and notification services, provider configuration, security matchers, migration, startup guard, private-stack version check, notification preference UI, account verification flow, Playwright configuration and tests. Replaced the sender-only smoke harness with RegisteredMailTest. Updated README, environment template and affected specifications, roadmap, status and handoff.

Six focused tests passed. Initial parallel Edge execution timed out in account, recovery and offline cases. With one isolated browser worker and unchanged assertions, Maven -Dbrowser=true verify passed 39 tests with zero failures, errors or skips and 10 Edge cases passed. All six performance targets passed and restore verified 23 tables and six triggers. Test-PrivateStack.ps1 -Build passed with disposable V14 and local inbox. Frontend verify passed lint, 21 tests, TypeScript and build. format:check still flags the pre-existing trailing space in Expenses.tsx at line 118. The four edited frontend files passed formatting. No live Gmail or Resend test.

Next, review the lost-inbox recovery proposal and arrange separately authorized provider testing before rollout. Check actual proxy behavior, provider failure handling and load. SMTP can duplicate a message after an ambiguous acceptance. Keep V10, its volume and host port untouched. This branch requires V14. Do not publish or migrate the preserved database without approval.

## 2026-12-27 · Local sandbox run

Started the isolated V14 stack with Test-PrivateStack.ps1 -Build -Interactive at http://127.0.0.1:5196. Project bhcheck6cc7b71cffb6 was left running at handoff. Database, API and frontend reported healthy. Verification gate, planning, dashboard, wallet, notification count, refresh and local inbox checks passed. No persistent migration, real email or full test rerun. Next, check whether the sandbox is still running before starting another. Use only synthetic accounts and stop the sandbox through its interactive prompt when finished.

## 2026-12-27 · Preserved database V14 upgrade

Owner-authorized local upgrade completed on 2026-12-27. The preserved balancehub database on PostgreSQL 17.12, balancehub-db, balancehub_data, 127.0.0.1:5435 had V1 through V10 only. The new guard referenced account_challenges before V11 had run. All ten required security and delivery objects were absent. The read-only startup check blocked V10 with all four pending script names and all ten missing objects. The dedicated --migrate process applied V11 account_challenges, V12 account_rate_limits, V13 account_delivery_and_session_cleanup and V14 notification_email as balancehub_migration. No existing SQL file changed.

Fresh full backup backups/balancehub-v10-20261227T080041902Z.dump.dpapi (126246 bytes, Windows CurrentUser DPAPI) was decrypted and restored into a disposable PostgreSQL 17 instance before the live upgrade. Rehearsal and live comparisons matched row counts and sorted record digests across all 20 original application tables, excluding only new columns. Expense, share, settlement, ledger and wallet amount totals matched in paise. Live checks found 4 users, 27 ledger entries and 32 wallet transactions. All 14 Flyway checksums match packaged and source SQL with zero failed or pending entries. All 23 public tables and four public functions belong to balancehub_migration. Both cleanup functions have fixed search paths and no PUBLIC execution. Six security triggers and the complete runtimeDatabaseGuard passed using balancehub_app. No runtime DDL or direct DELETE grant.

The previous startup had failed and no listener was present. Started the verified Java 21 API on 127.0.0.1:8080 with dev,smtp-inbox, PID 31960 at launch. Direct health returned UP and anonymous wallet and planning returned 401. No live account delivery jobs or pending notification emails were present. Maven verify reported 39 tests, zero errors or failures, one browser runner skipped. Separately, ControlledMailIT passed on disposable PostgreSQL for the approved recipient. Provider accepted verification, one synthetic budget alert and password reset. The test consumed codes in memory and verified access, session revocation, old password rejection and new login. Inbox receipt not independently verified. No synthetic account was added to the preserved database.

The first isolated restore matched, but launching Java failed because four java.exe paths were returned. Selected Java 21 and repeated the full protected backup and rehearsal before migration. A later Windows listener enumeration missed the socket. A direct TCP probe confirmed PID 31960 and was added to the duplicate-start check. Added BalanceHub-Local.ps1, Start-Backend.ps1, Update-Database.ps1, the --check-runtime entry point and ControlledMailIT. Updated README, database, security, local runbook, roadmap and status documents.

Next, confirm inbox receipt without requesting codes. Do not resend without fresh approval. Check health before restarting, use scripts/Start-Backend.ps1 -SmtpInbox -CheckOnly and never repeat V1 through V14. The 5196 sandbox has separate disposable accounts. Keep future signed-in tests isolated. Preserve existing changes including Expenses.tsx. No commit or push.

## 2026-12-27 · Login and password recovery

Login at http://127.0.0.1:5173/login now opens a dedicated /login/recovery flow with separate request, reset and success screens. The host frontend was offline while port 5196 served the previous local-inbox UI. The sandbox cannot deliver real mail. Started Vite on 5173 targeting the healthy dev,smtp-inbox API on 8080. Confirmed Gmail configuration presence without revealing secrets. Rebuilt only the 5196 sandbox frontend and verified unchanged sandbox API and DB container IDs. The v4 PWA shell caches public offline assets and uses network-first authentication navigation. No evidence of a cached private form. No real sends or persistent data changes in this task.

Updated Account.tsx, AccountActions.tsx, Recovery.tsx, main.tsx, style.css, the recovery browser spec and project documentation.

Maven -Dbrowser=true verify passed 39 tests without skips, including the Edge runner with 10 passing cases. Covered simulated recovery, expiry, single use, previous session revocation, password confirmation, cooldown and sign-in. All six performance checks and the 23-table restore passed. An additional Edge check initially intercepted Vite source modules. Narrowing the mock to /api/v1/** verified 320px and 1280px layouts, cancellation and double-click prevention. Frontend verify passed lint, 21 tests, TypeScript and build. format:check reports only the pre-existing trailing space at Expenses.tsx line 118.

Use port 5173 for registered accounts and 5196 only for synthetic testing. Verify active ports before restarting. Do not repeat migrations. External delivery was not authorized for this run. Preserve existing owner edits.

## 2026-12-27 · Recovery mode follows the connected API

Reproduced the Vite test-only guard on 5196 with Edge before changes. The host site on 5173 reached the reset step with the same intercepted request. The owner approved POST /api/v1/auth/recovery/mode and one real recovery email to a separate approved mailbox on disposable PostgreSQL. Replaced the build flags with a no-store response under existing auth POST rules. Sandbox requests outside the synthetic allowlist cannot create a challenge. Email requests retain the committed queue, registered recipient lookup, generic response, limits, expiry and single-use checks.

Changed backend auth AccountController, VerificationPolicy, AccountActions and AccountDelivery. Updated BalanceHubApplicationTest, AccountDeliveryTest, RegisteredMailTest and ControlledMailIT. Added frontend/src/api/delivery.ts and updated Recovery.tsx, Account.tsx, AccountActions.tsx, e2e/recovery.spec.ts, frontend/Dockerfile, compose.sandbox.yml, scripts/Test-PrivateStack.ps1 and .env.example. Updated README, API contract, decisions, security, frontend, local Docker guide, handbook, deployment, roadmap, testing, status and handoff.

Frontend npm.cmd run verify passed lint, 21 tests, type checking and build. npm.cmd run format:check exited 1 only for the existing Expenses.tsx line 118 edit. Backend .\mvnw.cmd -B -ntp '-Dbrowser=true' verify exited 0 with 40 tests, no failures, errors or skips. Edge passed 11 cases. All six latency gates and isolated restore of 23 tables and six triggers passed. Test-PrivateStack.ps1 -Build -Port 5197 passed including test mode and file delivery. Updated the 5196 sandbox API and frontend without restarting its database. Temporary sandbox inbox files expired with the API container.

Verified the existing backend PID and listener, all 14 checksums and runtime guard. Replaced the host API with dev,smtp-inbox and restarted Vite without mail flags. Verified health UP, email on 8080 and 5173, test on 5196, no-store responses, 403 with missing header or wrong origin and 401 for anonymous wallet. Edge at 320 and 1280 pixels verified the sandbox refusal, link, empty host input, one intercepted host submission, conditional status and no cached login/API data.

Gmail accepted exactly one reset for the isolated V14 fixture. The owner confirmed Inbox receipt. The dedicated PowerShell wrapper returned 1, while the fresh recovery-only Surefire report showed one pass and zero transport failures. The test consumed the code in memory and verified revocation and login. Reproduced PowerShell NativeCommandError from a native warning using RegisteredMailTest with mocked mail. Running that test with ordinary warning handling exited 0. No external retry, real-account test writes, schema change, deployment, commit or push. Next check modes without sending and retain the existing V14 database.

## 2026-12-28 · Startup and project progress

Reviewed the branch, roadmap, existing verification reports and service state. Only the host frontend was down. Started Vite from frontend with BALANCEHUB_API_TARGET=http://127.0.0.1:8080 and npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort. Confirmed the existing BalanceHub API owned 8080 and health was UP. Home, login, recovery and /src/main.tsx returned HTTP 200. The no-send mode check returned email on 5173 and 8080 and test on 5196. Anonymous wallet returned 401 on each. Existing balancehub-db healthy with balancehub_data on 5435.

Created docs/PROGRESS_REPORT.md and updated PROJECT_STATUS.md, HANDOFF.md and this log. No application changes, migrations, test mail, commit or push. Full Maven, frontend and private stack tests were not repeated for this operational check. git diff --check still flags the existing Expenses.tsx line 118 trailing space. Next, verify service state before restarting and review pending work with the owner.

## 2026-12-28 · Temporary local sign-in without verification

The owner reported missing mail. Before restart, 5173 and 8080 both returned email. Read-only aggregate checks found no recent account challenge or retained account delivery request and no matching error in the current log. Jobs are pruned after 15 minutes. In SMTP mode AccountActions.tsx opens a code field on Verify email without requesting a new code. The cause of the missing message is unproven.

Confirmed the same packaged jar and BalanceHub API PID 26408 on 8080. Preflight and startup validated 14 migration checksums and the runtime guard. Ran Start-Backend.ps1 -Background without -SmtpInbox for this local session. API PID 29148 reported UP. Login 200, delivery disabled on 5173 and 8080, sandbox 5196 test, anonymous wallet 401 across all three. A disposable Compose run on 5198 with the dev profile confirmed emailVerified and verificationRequired both false, signed-in dashboard and wallet 200, wrong password 401 and zero queued emails. Removed only that isolated project.

Updated PROJECT_STATUS, HANDOFF, PROGRESS_REPORT, LOCAL_DEV_DOCKER and DEVELOPMENT_LOG. No application, secret, live schema or verification record edits. No real messages or live sign-in tests. Full suites were not rerun for the profile switch. Restore SMTP on request using the documented launcher.

## 2026-12-28 · Requested local rerun

Restarted the verified BalanceHub API from PID 29148 to 19980 with Start-Backend.ps1 -Background and restarted Vite on 5173 targeting 8080. All 14 checksums and runtime checks passed. API health UP, login and entry module 200. Both paths reported disabled mode and anonymous wallet 401. Updated status, handoff and log only. No migration, test email or full test rerun. Keep verification paused until requested.

## 2026-12-28 · Requested shutdown

Matched both listeners to this checkout and stopped Vite PID 22072 and Java PID 19980. Loopback probes confirmed connection refused on 5173 and 8080. Left PostgreSQL and the test sandbox untouched. Updated the status, handoff and log. No application changes or test suite rerun. Await a start request.

## 2026-12-29 - Restore Gmail on the host

Verified the root mail settings and Gmail authentication over required STARTTLS. Restored a fresh encrypted backup in isolation before upgrading V14 to V15. Checked both host modes, added a frontend launcher, refresh session preflight and root Docker exclusions. Clarified which message to use and allowed entry of an existing reset code without another request. The owner confirmed verification, reset and login with fresh messages. Both challenges were consumed and all earlier refresh sessions revoked. Gmail accepted the change notice. Initial browser runs encountered overlapping builds and interrupted session restoration. Waited for the loaded profile before navigating again. Maven verify with -Dbrowser=true passed 40 tests and 11 browser cases. Frontend format:check and verify passed with 21 unit tests. The isolated private stack build passed. Mocked activity mail covered connections, shares, settlement requests, confirmations, reminders, budget alerts and opt-out. No commit or push.

## 2026-12-29 - Dynamic mail recipients and GitHub preparation

Recovery now normalizes addresses before validation, matching registration. No hardcoded test recipient was found. Three separate verification jobs reached SMTP acceptance. A skipped recovery request preceded registration. The owner reported receipt without identifying which three mailboxes were tested. Individual confirmation for the intended trio remains unverified. Eight targeted Maven tests passed, including three synthetic accounts, cross-account verification rejection, reset isolation, cooldown and replay checks.

## 2026-12-29 - Gmail HTTPS transport

Added Gmail API transport for registered account and opted-in activity mail. Production selects gmail-api over HTTPS using offline OAuth, with no SMTP or test fallback. Local development retains SMTP. Added synthetic production Compose startup, mock HTTP transport and configuration tests, and an offline configuration and optional OAuth-only probe. Maven verify passed 45 tests with the browser method skipped in that run. The separate browserFlow verify then passed all 11 Playwright cases. The OAuth probe rejected missing settings and passed a synthetic token response. The five required API settings were absent from the local root .env. The isolated file inbox stack and production-profile Docker startup passed on disposable V15 PostgreSQL. Docker used synthetic settings. The existing host API uses the prior SMTP build. No real Gmail API submission, deployment or GitHub publication occurred.

## 2026-12-29 - Live Gmail API checks

Moved Gmail OAuth settings from the tracked example into the ignored root .env, restored empty example credentials and checked the staged diff and reachable Git history for the supplied secrets. No matches. Google returned gmail.send only on repeated refreshes. The External Testing grant reported about seven days remaining, expiring around 2027-01-05. The host database was healthy with all 15 checksums and runtime guard passing. Restarted the identified BalanceHub host only. The API selected gmail-api with dev,smtp-inbox and both 8080 and 5173 reported email. An authorized recovery request through Vite produced a challenge and first-attempt Gmail API acceptance. The reset was consumed, earlier refresh sessions revoked and a password-change notice accepted. Frontend formatting, 21 tests, production build and private Compose configuration passed. Prepared the inactive Vercel template and deployment checklist. No public deployment.

The owner ended live testing after confirming recovery receipt for two authorized mailboxes. Both recovery jobs matched different registered users and Gmail API accepted each on attempt one. The first code was consumed and Gmail accepted the password-change notice. The owner reported login and verification success, but the last database snapshot did not corroborate a post-reset login for the first account or new verification for the second. No third recipient, fresh registration, resend or opted-in activity delivery was verified with Gmail API. No mail warnings or errors were observed. Google reported an estimated refresh grant expiry of 2027-01-05 13:01 UTC. The no-send probe now reports grant lifetime. No more live sends requested.
