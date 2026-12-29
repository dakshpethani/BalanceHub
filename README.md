# BalanceHub: Collaborative Expense Management System

For real password recovery use [the registered account site on 5173](http://127.0.0.1:5173/login/recovery). The [Windows startup guide](docs/LOCAL_DEV_DOCKER.md#registered-email-recovery-on-windows) covers Gmail configuration and a no-send check. The UI reads delivery mode from the connected backend. The Docker sandbox on 5196 accepts only synthetic @example.test addresses for recovery.

## 2026-12-26 · Account recovery development branch

This branch requires Flyway V15. Use only disposable tests described in docs/TESTING.md. The existing local database is at V15. Use scripts/Start-Backend.ps1 -SmtpInbox for the verified host startup. The sandbox uses a synthetic inbox. See [email configuration](docs/EMAIL_CONFIGURATION.md) for production Gmail API and optional local SMTP. Use only authorized recipients for live tests. See docs/DEPLOYMENT.md before testing it.

BalanceHub helps students, roommates, friends and families track personal funds, share expenses and reconcile payments made elsewhere. The receiver confirms receipt manually. BalanceHub neither moves money nor verifies bank balances. See the [feature audit](docs/PROJECT_STATUS.md) and [phase order](docs/ROADMAP.md).

## Running Phases 3–6 locally

The existing balancehub_data database on 127.0.0.1:5435 is verified at V15. Start the current API as balancehub_app. Keep synthetic test accounts in disposable PostgreSQL. The following sandbox is separate.

From the repository root in PowerShell with Docker Desktop running Linux containers, use the following command for a temporary demonstration.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-PrivateStack.ps1 -Build -Interactive
```

Wait for the sandbox prompt, then open http://127.0.0.1:5196 and register a synthetic account. Press Enter to end the demonstration. Omit -Interactive for automated smoke testing. Use -Port with an unused loopback port if necessary. No existing passwords are needed. All sandbox records disappear when the database stops.

## Local V15 environment

The existing local database has completed the [V8 cutover](docs/DATABASE_SECURITY.md). New installations must prepare roles and migrate first. Store the existing balancehub_app password as SPRING_DATASOURCE_PASSWORD and balancehub_migration password as SPRING_FLYWAY_PASSWORD in ignored .env. Supply only the matching secret to each process. POSTGRES_PASSWORD is for local administration. Normal startup validates the schema with Flyway disabled. Run migrations separately with `--migrate`.


## Shared expense tracking and personal accounting

BalanceHub helps PG residents, roommates and friends track shared meals, bills and individual purchases without repeatedly forwarding WhatsApp payment reminders. One member records an expense; selected connected members receive their own share, approve or dispute it, and see the same underlying transaction from their respective sides. The app tracks what is payable and receivable and records settlements made outside BalanceHub.

## Start here

This repository contains the project specifications and local PostgreSQL configuration. The Spring Boot backend exposes GET /actuator/health. From backend, run .\mvnw.cmd verify with Java 21 and Docker Desktop. See [current status](docs/PROJECT_STATUS.md) and [database setup](docs/LOCAL_DEV_DOCKER.md).

1. Extract the archive into a temporary folder. Copy **the contents** (AGENTS.md, README.md, docs/) to the BalanceHub repository root, not inside an extra folder. If a README or docs already exists, reconcile it instead of overwriting it.
2. With Codex opened in the BalanceHub project root, ask it to read AGENTS.md, then follow its startup instructions.
3. Start with the first unverified roadmap task. Keep the Markdown files in your Git repository along with the code so that new sessions have the same project record.
4. At the end of each session, ask Codex to update the status/handoff/log. Review these files and commit them when satisfied.
5. On the next day, open the same working copy (or the branch containing the latest handoff), and give Codex the resume prompt below. Successful continuity depends on the current files being accessible in that session.

### Resume prompt

```text
Read AGENTS.md and follow its session startup instructions.
Read README.md, docs/PROJECT_STATUS.md, docs/HANDOFF.md and the latest
docs/DEVELOPMENT_LOG.md entry. Inspect Git status, recent commits and the actual code.
Read relevant technical specs, then resume the next approved unfinished task.
Preserve existing changes, verify your work, and update status, handoff and log.
Don't assume any planned work is complete.
```

## Intended repository layout

```text
BalanceHub/
  AGENTS.md
  README.md
  docs/
    PRODUCT_REQUIREMENTS.md
    BUSINESS_RULES.md
    ARCHITECTURE.md
    DATABASE.md
    API_CONTRACT.md
    FRONTEND_PWA.md
    SECURITY.md
    LOCAL_DEV_DOCKER.md
    TESTING.md
    DEPLOYMENT.md
    ROADMAP.md
    DECISIONS.md
    PROJECT_STATUS.md
    HANDOFF.md
    DEVELOPMENT_LOG.md
  backend/                       # Spring Boot 4.1.3, Maven Wrapper 3.9.11
  frontend/                      # React + TypeScript + Vite preview
  database/                      # optional local database scripts; no app DDL here
  docker-compose.yml             # local PostgreSQL 17
  .env.example                   # local configuration template
  .env                           # local only, ignored
  .gitignore
  .github/workflows/             # CI when ready
```

## Proposed stack

| Component | Default |
|---|---|
| Client | React, TypeScript, Vite, Tailwind CSS, TanStack Query, React Router |
| App type | Responsive installable Progressive Web App |
| API | Spring Boot (Java 21), Maven, Spring Web/Validation/Security/Data JPA |
| Data | PostgreSQL 17 via Docker Compose, Flyway |
| Money | INR integer paise; JSON decimal strings |
| Auth | Secure access JWT + rotating refresh-cookie sessions |
| Alerts | Persisted in-app notifications; polling MVP, WebSocket/push later |
| Tests | JUnit, Mockito, Spring MockMvc, Testcontainers; Vitest, Testing Library, Playwright |
| Deployment | Planned Vercel frontend, Render API and private Render PostgreSQL. See [deployment](docs/DEPLOYMENT.md). |

Choose supported compatible dependency versions at scaffold time, pin them in lockfiles/POM, document exact versions in status; no invented release numbers.

## Local baseline

- Windows 11, PowerShell, Docker Desktop running Linux containers.
- PostgreSQL service: postgres; container: balancehub-db; database: balancehub; maintenance role: balancehub_admin.
- PostgreSQL host: localhost:5435; internal Docker port: 5432.
- Optional pgAdmin: localhost:5050; frontend: localhost:5173; API: localhost:8080.
- See [Docker setup](docs/LOCAL_DEV_DOCKER.md) for templates and commands. Never commit real credentials.
- See [roadmap](docs/ROADMAP.md) for phased implementation, not an automatic deadline.

## Frontend preview

From frontend, run npm.cmd ci on first checkout and npm.cmd run dev. Open http://127.0.0.1:5173. Start the backend using the local Docker guide for /register, /login, /profile and /connections. Invite another registered user by their exact email. Use /expenses/new to review and submit equal or exact splits. /expenses lists paid and shared expenses. Recipients can approve or reject their pending shares. Payers can cancel pending shares. Only approved expense shares and recipient-confirmed payments change balances. Open a connection where you owe money to record an external payment. Use /settlements for payment history and pending decisions. The signed-in overview shows balances and recent activity. BalanceHub does not move money.

## Specification index

| File | Purpose |
|---|---|
| [Product requirements](docs/PRODUCT_REQUIREMENTS.md) | Features and user acceptance |
| [Business rules](docs/BUSINESS_RULES.md) | Ledger, split and settlement rules |
| [Architecture](docs/ARCHITECTURE.md) | Technical layout and modules |
| [Database](docs/DATABASE.md) | Tables, constraints, migration plan |
| [API contract](docs/API_CONTRACT.md) | REST interface and endpoint behavior |
| [Frontend/PWA](docs/FRONTEND_PWA.md) | Screens, data handling, mobile UX |
| [Security](docs/SECURITY.md) | Auth, privacy, authorization, risk |
| [Local/dev Docker](docs/LOCAL_DEV_DOCKER.md) | Windows and DB setup |
| [Testing](docs/TESTING.md) | Verification and acceptance cases |
| [Deployment](docs/DEPLOYMENT.md) | CI/CD and release |
| [Roadmap](docs/ROADMAP.md) | Dependency-ordered tasks |
| [Decisions](docs/DECISIONS.md) | Decisions/defaults/open topics |
| [Status](docs/PROJECT_STATUS.md) | Verified progress |
| [Handoff](docs/HANDOFF.md) | Next session plan |
| [Development log](docs/DEVELOPMENT_LOG.md) | Chronological record |

## Personal wallet

After signing in, add your initial balance on the overview. Cash In, Cash Out and Personal expense track private funds. Open Wallet history for older entries. Select the wallet option for a shared bill. External payment recording starts with tracking enabled. Each party decides separately. BalanceHub never holds or sends money.

## Correcting an approved share

Open Expenses, select the original bill and choose Report a problem under the affected approved share. Open a dispute to flag it, or request a full reversal. The other party reviews the proposal on that same bill. A reversal can change who owes whom after settlement. It never refunds wallet cash.

## Shared updates and payment approvals

Use the isolated V15 stack for this source. Open Notifications for persistent updates and read controls. The signed-in overview lists incoming payments under Pending approval. Confirm only after receiving money externally. Tracking starts enabled for payment submissions and receipts. Clear the wallet checkbox for money outside your tracked funds. Rejection and cancellation never create a refund.

## Installing BalanceHub

Open the app online at http://127.0.0.1:5173 on the development computer or at its HTTPS address. When the browser offers installation, choose Install app in the header. On iPhone or iPad, open the HTTPS site in Safari and choose Share → Add to Home Screen if available. Browser support varies.

After the first online visit the app can display a public offline screen. An open tab disables financial controls when offline. Reconnect to refresh balances and review any unfinished entry. A submitted request that lost its response may already have succeeded. Check history before starting a new one.

## Synthetic pilot rehearsal

See the [six-person checklist](docs/PILOT_CHECKLIST.md) for financial expectations, recovery and future device checks. Use the [full verification commands](docs/TESTING.md#full-synthetic-verification). The harness creates its own test PostgreSQL instance. The local backup script defaults to schema only.
