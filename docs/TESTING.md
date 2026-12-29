# Test strategy and definition of done

## 2026-12-27 · Recovery mode and delivery

Use the [no-send mode check](LOCAL_DEV_DOCKER.md#check-the-exact-origin-without-sending-mail) on ports 5173 and 8080. The disposable stack asserts test mode on its proxy before creating any synthetic account. Automated coverage includes the auth header and origin rules, a registered address outside the local allowlist, generic 204 responses, mock SMTP delivery, disabled and unknown modes, and changing modes on an open browser tab. The Edge runner checks the local inbox workflow end to end. No provider credentials are needed.

ControlledMailIT has a separate single-message option. **Only with fresh authorization for one recovery email** use a dedicated Windows PowerShell process at the repository root, with the approved sender in ignored .env. This test imports the SMTP settings into that process only. It creates an existing account fixture in empty disposable PostgreSQL, checks email mode, sends at most one reset to the approved separate mailbox, consumes the code in memory and checks session revocation and login. Only the mailbox owner can confirm receipt. Never copy a code into chat or a report.

```powershell
. .\scripts\BalanceHub-Local.ps1
if ((Get-BalanceSetting BH_SMTP_HOST) -ne 'smtp.gmail.com') { throw 'Check Gmail host' }
foreach ($key in 'BH_SMTP_HOST','BH_SMTP_USER','BH_SMTP_FROM','BH_SMTP_PASSWORD') {
    [Environment]::SetEnvironmentVariable($key, (Get-BalanceSetting $key), 'Process')
}
$address = Read-Host 'Approved separate test address' -AsSecureString
$env:BH_TEST_RECIPIENT = [Net.NetworkCredential]::new('', $address).Password.Trim().ToLowerInvariant()
Set-Location backend
.\mvnw.cmd -B -ntp '-Dtest=ControlledMailIT' '-Dbalancehub.controlledMail=recovery-only' test
if ($LASTEXITCODE) { throw 'Inspect the current Surefire report before any further action' }
```

Close the dedicated process. Do not redirect native stderr into a terminating PowerShell pipeline. If a wrapper exits unexpectedly, inspect the timestamp, test counts and provider acceptance markers in the local Surefire report before concluding that delivery failed. Never retry an external test without approval.

## 2026-12-27 · Preserved database V14 upgrade

The older balancehub.controlledMail=approved option requires explicit approval for all three messages. It allows one verification, one synthetic activity alert and one reset for the separate address. Never use it for a recovery-only check. The test is outside standard test selection. Normal tests remain mocked.


## Registered recipient tests

RegisteredMailTest uses the smtp-inbox account workflow with a mock transport and three synthetic accounts. It replaces the prior sender-only smoke harness. No recipient or external provider credentials are required. AccountDeliveryTest exercises recipient validation, the Resend request builder and loopback SMTP refusal. BalanceHubApplicationTest checks authenticated preferences, committed and rolled-back notifications, concurrency, failures and deduplication. The Edge account flow persists and reloads the activity switch. Run Maven verify with -Dbrowser=true and the disposable private stack.

The isolated Playwright runner uses one worker to reduce contention on the shared local API. The two-user scenarios still use separate browser contexts and the backend suite still races concurrent requests.

## 2026-12-27 · Account security

Run durableDeliveryAndSessionPruning with AccountDeliveryTest to exercise concurrent claims, simulated transport errors, interrupted worker leases, timeout recovery, retry exhaustion, private session cleanup and proxy header handling. The worker interruption case abandons a committed lease and advances its due time on the disposable database. It does not restart a real SMTP process. The isolated private stack expects V14. Never put live provider credentials in test fixtures.

## 2026-12-26 · Verification and recovery

The disposable private stack enables balancehub.require-verification with local-inbox and verifies a 403 before confirming a synthetic code, then checks authenticated reads. The Edge recovery case simulates the policy flag in browser responses. Java integration checks actual authorization and concurrent limits. Mail tests validate message construction, address restrictions and profile conflicts without contacting a provider.

## 2026-12-26 · Account recovery development branch

From backend run .\mvnw.cmd -B -ntp '-Dbrowser=true' verify with Docker and Edge available. The runner enables local-inbox and passes a per-run ignored inbox path to Playwright. The browser signs in, verifies, signs out, resets and signs in again. scripts/Test-PrivateStack.ps1 -Build checks Docker sandbox delivery without printing codes. Never point these tests at the preserved database.

**BalanceHub: Collaborative Expense Management System**

Budget regression coverage includes ₹500 personal spending, a ₹400 share on a ₹1,000 purchase, a payer with zero allocation, a ₹200 share paid by a friend, tracked and untracked bills, approval alerts, pending, cancelled, rejected, disputed and reversed shares, partial and full settlements and bilateral browser totals. Assert original-month attribution and unchanged wallet and ledger outcomes.

Regression coverage includes future template month visibility, bilateral disputed payment activity in both timelines, denied updates to protected financial columns and the offline Budget navigation fallback. Run the full backend browser verification against disposable PostgreSQL. Do not create live test accounts.

Run restrictedRuntimeServesSignedInAccount against disposable PostgreSQL 17. It registers and signs in a synthetic account, verifies balancehub_app and reads dashboard, wallet summary, history and unread count. Keep the preserved database free of synthetic registrations. Future gates include paise rounding, month boundaries, reserved upcoming costs, category caps, recurrence retries, private network isolation and deployment smoke tests.

## Database security

The PostgreSQL 17 integration suite builds V7 as admin, applies database/prepare-local-roles.sql and runs V8 through V10 as migration. HTTP tests use balancehub_app. Verify SQLSTATE 42501 on forbidden operations. The older V6 to V7 fixture remains version-pinned. Synthetic restore evidence does not establish recovery of the local volume. See [cutover checks](DATABASE_SECURITY.md).


Verification must be recorded in PROJECT_STATUS and DEVELOPMENT_LOG with commands actually run, exit status, environment and blockers. These are proposed tests, not passing results.

## MP-005 and MP-006 integration checks

Install frontend dependencies with npm.cmd ci on first checkout. With Docker Desktop and Microsoft Edge available, run .\mvnw.cmd "-Dbrowser=true" verify from backend. This starts a random-port API backed by disposable PostgreSQL 17. Playwright uses Vite on 127.0.0.1:5194 and writes results to backend/target/browser-test.log. Synthetic registrations belong only in this isolated suite. Do not point BALANCEHUB_API_TARGET at persistent data during tests. Plain Maven verify skips the opt-in browser test. Standalone frontend navigation tests stub anonymous refresh and skip live account and pair flows. MP-006 runs two browser contexts for invitation, acceptance, removal, re-invite and rejection. The test server uses a separate Vite cache and port. Backend tests include concurrent crossed requests, six-member mesh, seventh-user isolation, filtering, cursors, rate limit, direction checks, history and pair reuse. Test financial removal blockers when their tables are introduced.

## Backend

From backend run .\mvnw.cmd verify (Linux CI uses sh mvnw verify) with JDK 21 and Docker. The integration suite activates the test profile, starts PostgreSQL 17 through Testcontainers and overrides datasource settings dynamically. No owner secrets are required. The HTTP server uses a random port. The tests check the UTC session, Flyway history, public health response and denied routes.

JUnit Jupiter (Boot-managed 6.0.3), Mockito for isolated pure logic, MockMvc for REST/validation/auth, Spring Boot integration tests + Testcontainers PostgreSQL 17 for real constraints, migrations, transaction locks and queries. No H2 substitute for financial integration. Inject Clock and deterministic UUIDs/test fixture identities; separate real auth principals and transactions. Use fresh containers or isolated schemas, never owner DB; disable external notifications in tests.

| Case | Expected result |
|---|---|
| Register/login/logout | Valid login; password hashed, secrets not returned, revoked refresh rejected, generic invalid-password response. |
| Concurrent refresh replay | Only one rotation succeeds; reuse revokes family; no valid reused session. |
| Crossed invite | Single canonical connection, pending until recipient explicitly accepts; self/duplicate prevented. |
| Six-member mesh | Create all pairs through explicit invites; exactly 15 connections and 5 accepted neighbors each. An isolated seventh user can't see any. |
| Equal split | 10001/3 = 3334,3334,3333 in UUID order; match frontend; reject invalid zero share and duplicate/overflow. |
| Exact split | Positive integer strings only, sum matches total, invalid currency/format/negative/exponent/decimal rejected. |
| Group-like lunch | Total 60000 split 6, payer self 10000 and five pending 10000 each; no ledger until approval. |
| Approval | Each debtor approves own share; five ledger entries; payer receivable 50000, each payable 10000; sum balances zero. |
| Both directions | A pays 30000 split between A/Daksh, Daksh approves; pair Daksh -5000, A +5000; dashboard receivable 40000 payable 5000 net 35000. |
| Pending settlement | Daksh declares 5000; no ledger change until A confirms. A confirms; pair zero; original history persists. |
| Duplicate creation | Same actor/key/payload -> same response, one expense. Different payload/key reuse -> 409. |
| Double approval | Two parallel requests with different keys; only one posting (other 409 invalid state); same key replays. |
| Concurrent settlements | Prevent oversubscribed pending reservation; lock/recompute on confirm; after debt direction changes return 409 and no extra entry. |
| Unauthorized actions | Unrelated user changes path UUID, nested share mismatches, payer approves own debt, sender confirms own settlement -> rejected, no data leak/no mutation. |
| Reject/cancel | No ledger; notifications/audit created exactly once; terminal state enforced. |
| Dispute approved | Debt remains; mutually approve correction -> single opposite entry, old entry intact and share REVERSED. |
| Dispute dismissal | Opposite party accepts; no new ledger; rejection remains OPEN; same actor cannot approve dismissal. |
| Reversal after settlement | Valid correction may flip direction; preserve exact history/amounts. |
| Remove pair | Pending items/non-zero/open disputes block; settled no-open permits; history still visible to pair. Reinvite no new duplicate pair. |
| Transaction rollback | Force insert/audit/notification failure; approved status, debt, idempotency success do not partially commit. |
| Notification privacy | Only recipient can read/mark own; replay produces no duplicate event; unread counts correct. |
| Race and snapshots | Separate thread/transactions validate lock order, no negative reservation, both users observe opposite pair balances; dashboard coherent. |
| Pagination | Same timestamp IDs resolve uniquely, no duplicates/skips for stable fixture, invalid cursor rejected, hidden records excluded. |
| Migrations | clean DB then upgrade from previous schema; Flyway validates; DB rejects invalid statuses, duplicate typed reference, self pairs. |
| Web security | expired/invalid JWT, anonymous, CSRF/origin, invalid role, rate limit, response no-store, no password/token logging. |

Property-style test random positive shares/splits: sum equals total, order deterministic; ledger sum across all parties = zero; balance(a,b)= -balance(b,a). Test boundary amounts and overflow with checked arithmetic. Confirm unique constraints directly using PostgreSQL. No tests silently disabled.

## Frontend

MP-004 checks from frontend with Node 24 and npm 11: npm.cmd run format:check, npm.cmd run typecheck, npm.cmd run verify (ESLint, Vitest, TypeScript and Vite build), then npm.cmd run test:e2e. Playwright launches local Microsoft Edge and its own Vite server at 127.0.0.1:5194. It checks navigation, keyboard activation, route focus, missing pages and horizontal overflow at 320, 375, 768 and 1440 CSS pixels. API unit tests stub fetch. No backend or real user data is required.

Vitest + Testing Library: exact currency parser/formatter and split preview, form validation, role/status controls and blank states, auth refresh single flight, retry same key, data invalidation, no optimistic money, no private cache after logout. Mock server with MSW where useful, then real API e2e. ESLint/Prettier/typecheck and production build.

Playwright real backend + isolated test DB: register 2 synthetic accounts, invite/accept, create/approve shared expense using separate contexts, assert opposite balances, create/confirm settlement, assert zero; reject path; unauthorized path; network timeout/retry; PWA offline shell with mutation disabled; mobile viewport, keyboard/accessibility navigation. Six-user test optional UI; mandatory backend integration.

## Full synthetic verification

Windows PowerShell:
```powershell
cd frontend
npm.cmd run format:check
npm.cmd run typecheck
npm.cmd run verify
cd ..\backend
.\mvnw.cmd -B -ntp "-Dbrowser=true" verify
```
CI shell ./mvnw verify; npm ci and equivalent scripts. Set non-watch test script for CI. If scripts not yet exist implement them first. Playwright installs browsers as documented; note docker/test prerequisites. Coverage targets: core pure split/balance/status and security critical paths high branch coverage (aim 90%+ core); backend/frontend overall meaningful coverage aim 75% initially, improve; don't invent percentage or exclude substantial logic.

## Release gate

All MVP acceptance tests, compile, lint/typecheck, build and migration verified; no P0/P1 security/correctness bugs; no secrets, no public admin; health, backup/recovery test for pilot; smoke against deployment; owner approves deployment. Record evidence and known limitations. A feature not fully tested remains IN_PROGRESS or BLOCKED.

## Connection authorization regression

BalanceHubApplicationTest.Connections.browserHeadersAuthenticateBothRoutesAndEnforceRecipientConsent uses two independent logins, the 5173 Origin and X-BalanceHub header. It checks signed-out denial, both perspectives, sender restrictions, rejection and acceptance after a reverse invite. Run the backend suite above for authenticated coverage. The local scripts/Test-ConnectionRoutes.ps1 probe only checks rejection semantics and never sends account credentials.
## MP-007 expense checks

Run the browser-enabled backend suite above. Check simultaneous same-key submissions, payload conflicts, invalid amount shapes, rejected connections, recipient-only visibility, notifications, audit, stable pagination and no postings. Disposable fixtures exercise removal blocks and settled history. The two-browser scenario drops a response after commit, retries with the same key and checks a single recipient-visible expense. Frontend verify tests bigint input, limits and stable remainder allocation. No real account data is needed.
## MP-008 ledger and decision checks

Use the same browser-enabled Maven command as MP-005. Test simultaneous decisions with matching and distinct keys, hidden shares, wrong roles, missing keys, rejection, cancellation, snapshot totals and private cursor history. The six-person scenario checks 50000 paise after lunch, then 40000 receivable, 5000 payable and 35000 net after a reverse dinner. A disposable-only constraint forces a notification insert failure for one synthetic bill, verifying rollback of the ledger, share, audit and idempotency reservation. Never run that fixture on the development database.
## MP-009 settlement checks

Run the browser-enabled Maven suite with Docker, frontend dependencies and Edge. Synthetic users test simultaneous reservations, same-key replay, changed payloads, incorrect roles, zero debt, a change in direction, cancellation, rejection, partial and full confirmation, and scoped history. A test-only constraint blocks a notification for one fixture in disposable PostgreSQL to exercise rollback. The mobile browser flow records an external payment, verifies the balance remains until receiver confirmation and checks both pair views settle. Never test by sending funds.
## MP-W01 regression coverage

Run Maven verify with -Dbrowser=true. BalanceHubApplicationTest checks private wallet provisioning, replay and conflicts, invalid amounts, insufficient funds, ₹5,000 less ₹600 before approval, independent cash and debt, linked payment privacy, delayed import, cursor history, competing withdrawals and forced confirmation rollback. The connections Edge scenario covers all manual forms, retry after a lost bill response, signed shared net and wallet receipt. Only disposable PostgreSQL receives test transactions.

## MP-010 regression coverage

Use BalanceHubApplicationTest on isolated PostgreSQL. Exercise dismissal rejection and acceptance, duplicate and outsider requests, simultaneous approval replay, removal at zero debt with pending work, rollback on notification failure, history after removal and direction change after confirmed payment. The two-context Edge test revisits the original lunch, opens a dispute, requests and approves a reversal and checks both shared net and wallet cash.

## MP-011 synchronization

Run .\mvnw.cmd -B -ntp "-Dbrowser=true" verify in backend with Docker Desktop available. The paymentInboxCashAndDebtSynchronizeAcrossParticipants test checks ownership of read actions, cursor pagination, unread state, wallet postings and cancellation. The two-session Edge test uses separate registered accounts on isolated PostgreSQL. Check that an invitation becomes accepted without reloading and expense and correction events refresh the other session.

Against ₹500 posted, replay one ₹200 request concurrently under the same key. Expect two successful responses for a single pending item and debit. Observe unchanged debt before confirmation, then ₹300 on both dashboards and one receipt. Race two different ₹200 keys against ₹300. Expect one 201 and one 409. Rejection preserves ₹300, the original cash debit and one rejected record for each party.

## MP-012 PWA checks

Frontend npm.cmd run verify checks direct offline write rejection. Backend Maven verify with -Dbrowser=true runs Playwright against the production build at 127.0.0.1:5194 with the disposable PostgreSQL API. Check manifest parsing, decoded icon dimensions, synthetic install prompt handoff, cache cleanup and exact allowlist, keyboard skip navigation, minimum navigation targets, offline deep links, API failures and reconnect. The signed-in account test disables saving during wallet review, checks for zero replayed writes and verifies private profile data stays out of the offline page after logout.

For device acceptance, install from an HTTPS origin on supported Android and iOS devices, launch standalone, check safe areas and keyboard behavior, then verify worker upgrades after closing previous windows. Automated headless tests do not perform OS installation.

## MP-013 measurement and recovery

See [PILOT_CHECKLIST.md](PILOT_CHECKLIST.md). The six-person API fixture tests all 15 pairs, a seventh account with no access, exact wallet and ledger totals, receipt replay and tied notification cursor boundaries. ExpenseSplitTest and frontend money tests exercise sizes 2 through 51. PilotDatabase tests upgrading a populated V6 schema to V7, validating migrations, repeated migration, custom-format dump, single-transaction restore, table equality and direct constraint rejection on the restored copy.

PilotReads performs six authenticated loopback GETs concurrently per round with a shared HTTP client. It discards one warm-up round per route and reports the nearest-rank p95 of 60 full response times from ten rounds. The ordinary-read target is under 500 ms. Timing misses are printed separately from correctness assertions. This sample represents a short local run with synthetic history. It cannot establish production throughput.

## Combined login allowance

Each browser-enabled verification shares one API and loopback address. The Java connection fixtures issue 51 successful logins including the signed-in V8 probe, account lifecycle adds three attempts, the missing-account test adds six and the browser fixtures add six. Those 66 attempts exceed the normal per-address allowance of 60 in 15 minutes. application-test.yml sets 100 only for disposable tests. Accounts.java retains the production default and the per-account failure limit. The rateLimit test must still return 429 on the sixth invalid attempt. Always check login status before extracting a bearer token.

## Phase 3–6 verification

Frontend npm.cmd run format:check and npm.cmd run verify passed lint, 21 unit tests, type checking and Vite production build. Backend .\mvnw.cmd -B -ntp -Dbrowser=true verify passed 29 tests with zero failures, errors or skips, including the browser harness with nine Edge scenarios. Six synthetic latency checks passed. PostgreSQL dump and restore matched 20 public tables and all six history/provisioning triggers. The focused two-test run also passed. scripts/Test-PrivateStack.ps1 -Build verified all three health checks, SPA fallback, role separation, private ports, registration, login, token refresh and four protected reads. Interactive pause was not exercised.

Run the isolated stack using the command in LOCAL_DEV_DOCKER without -Interactive for automated checks. The launcher generates a fresh project and credentials and cleans up only that project. Use synthetic data. The default docker-compose.yml remains reserved for the original V8 setup.

## Dynamic recipient checks

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Show-MailStatus.ps1` on the developer host. This read-only local admin view groups retained account jobs by anonymous mailbox number. Numbers apply to one snapshot only. Match by request time in India. The queue keeps only the latest request per mailbox and purpose. Challenge state is current, not historical. ACCEPTED records provider submission, not receipt. A recovery request before registration cannot generate a challenge for a future account. Wait for the 60-second cooldown and request again after registration. Never share codes.

RegisteredMailTest queues three registrations before collecting mail, checks normalized recovery addresses, rejects cross-account verification, confirms that a reset leaves the other password intact, and checks replay denial. Run this with disposable PostgreSQL and the mock transport.