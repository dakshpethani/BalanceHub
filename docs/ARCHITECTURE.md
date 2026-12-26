# System architecture

**BalanceHub: Collaborative Expense Management System**

BudgetActivity.SQL provides one actor-scoped source for planning rows and limit checks. WalletService serializes recognition checks on the wallet row after pair locks, even when approval has no associated cash write. Low funds uses actual wallet flows. Reporting never rebuilds the ledger.

The optional compose.private.yml overlay maps the same local roles onto the existing external V10 volume. It requires a deliberate service cutover and keeps migration separate from API startup. Default Compose retains its loopback database binding.

## Local application containers

A browser connects to the non-root nginx frontend on loopback. nginx handles SPA fallback and sends /api requests to api:8080 on the web network. Only the API and one-shot provisioning and migration jobs can access db:5432 on the internal database network. API runs Java 21 as UID 10001 with the application password alone. Role creation and Flyway finish before the API starts. Health gates order startup. The disposable DB uses tmpfs. The existing Compose PostgreSQL and named volume remain separate.

PlanningController and PlanningService reuse MoneyCommands and WalletService. Monthly reports use a repeatable-read snapshot. BudgetAlerts persists threshold notifications inside the wallet or limit transaction. Recurring drafts are derived from calendar rules on read, so no background scheduler or external payment service is needed.

One PostgreSQL ledger supports both perspectives. Personal cash records and forecasts stay separate from posted debts. No component initiates payments, connects to a bank or verifies a payment externally.

## Owner-approved target · 2026-12-26

Keep the modular monolith. Development uses Docker Compose PostgreSQL 17 with balancehub_data. The planned public path is HTTPS to React + Vite on Vercel, proxied to a Java 21 Spring Boot container on Render, then private Render PostgreSQL with external access disabled. Separate provisioning, one-shot Flyway and application processes. See [database roles](DATABASE_SECURITY.md) and [deployment boundaries](DEPLOYMENT.md).

GitHub Actions, GHCR and Trivy form the planned delivery pipeline. Argo CD targets local Minikube staging. Prometheus and Grafana provide monitoring. Only database security is active.


## Approach

Mobile-first responsive PWA with a Java modular monolith and PostgreSQL database. Logical peer connections model a graph; clients communicate with a central REST API (not directly with peers). Prefer a single application deployment and PostgreSQL transaction boundary for all financial changes. Scale only after measurements.

```mermaid
flowchart TD
  A[Mobile PWA / Desktop browser] -->|HTTPS REST| B[Spring Boot API]
  B --> C[Auth / connections]
  B --> D[Expense / ledger / settlement]
  B --> E[Notification / audit]
  C --> P[(PostgreSQL)]
  D --> P
  E --> P
  E -. later outbox .-> F[Web push / SSE]
```

## Technologies

- Java 21, compatible supported Spring Boot release, Maven wrapper; dependencies Web, Validation, Data JPA, Security, PostgreSQL JDBC, Flyway PostgreSQL support, Actuator, test and Testcontainers. Swagger/OpenAPI via compatible springdoc; check dependency compatibility at setup; avoid hardcoding future release assumptions.
- Frontend React + TypeScript + Vite; Tailwind CSS; React Router; TanStack Query; React Hook Form/Zod if useful; web manifest and a small first-party service worker. No Redux unless actual cross-feature state requires it. Pin npm lockfile; use npm ci in CI.
- PostgreSQL 17 Docker, pgAdmin optional; Flyway forward migrations. Redis, native app, WebSocket, Firebase and paid cloud not MVP requirements.
- REST JSON /api/v1; server-generated UUID; UTC timestamps; Asia/Kolkata UI currency/date formatting. Auth access JWT; refresh opaque token hashed in DB and HttpOnly cookie. Modular code, DTOs not entities.
- Standard environment configuration: profiles dev/test/prod, never real secrets committed, production fail-fast for missing security configuration.

## Proposed backend package layout

```text
backend/
  pom.xml
  mvnw
  mvnw.cmd
  src/main/java/com/balancehub/
    BalanceHubApplication.java
    common/               # errors, validation, money, clocks, pagination, idempotency
    config/               # Spring Security, CORS, Jackson, OpenAPI
    auth/                 # controller, service, repository, token
    user/                 # profile and repository
    connection/           # canonical pair and invite lifecycle
    expense/              # controller, application service, details, splits
    ledger/               # posting service, balance query, read DTO
    settlement/           # confirmation and balance guards
    dispute/              # request / reversal lifecycle
    notification/         # in-app notifications, future outbox worker
    audit/                # append-only audit events
    group/                # later
  src/main/resources/
    application.yml
    application-dev.yml
    application-prod.yml
    db/migration/V1__initial_schema.sql ...
  src/test/resources/application-test.yml
  src/test/java/com/balancehub/
```

MP-003 creates the application entry point and config package. The JVM runs in UTC before JDBC connects. Add feature packages with their roadmap tasks, starting with auth and user at MP-005.

Within each module create packages api (controller/request/response), application (service and transaction orchestration), domain (entity and rules), persistence (repository). Follow existing project style if scaffold found. Services perform authorizations and financial logic; controllers parse/validate, invoke services; repositories scope queries by authenticated participant; DTO mapping excludes secrets. Avoid circular module dependencies: common/config shared, user/auth base, connection depends user, expense and settlement depend connection/ledger, notification and audit invoked by workflows. Ledger posting internal only; no public create-entry endpoint.

## Key sequences

```mermaid
sequenceDiagram
  participant P as Payer
  participant API as Spring API
  participant DB as PostgreSQL
  participant R as Recipient
  P->>API: POST expense + Idempotency-Key
  API->>DB: Validate/lock pairs; save expense, shares, audit, notifications
  DB-->>API: commit
  API-->>P: 201 (pending)
  R->>API: GET notifications (polling)
  R->>API: POST own share approve + Idempotency-Key
  API->>DB: Lock pair; validate; approve; insert ledger & notifications
  DB-->>API: commit
  API-->>R: 200 approved
  P->>API: GET dashboard
  R->>API: GET dashboard
```

For settlements follow same pattern: create pending, validate and reserve, receiver confirms after locked net recompute, ledger and notifications in one transaction. Never deliver a push before transaction commits. Use outbox when actual external delivery exists.

## Client and server state

TanStack Query cached in memory, auth access token in memory. On reload call refresh; for cookie-auth endpoints enforce CSRF/origin requirements. Cursor pagination for history. Invalidate pair/dashboard/activity/notification caches after writes; polls while focused for incoming events. No optimistic money balances. Service worker caches versioned static assets only; private API data no-store, no persistent offline ledger or sensitive query caches. No token in localStorage.

## Operational requirements

Structured application logs include request ID, event category, latency, safe actor IDs only when necessary, never raw access tokens/passwords/financial payloads. Actuator health/readiness not expose internals publicly. DB connection pool bounded; timeouts. Provide migration backups and graceful stop. Optional metrics Prometheus/Grafana only with deployment demand. Strongly prefer same-origin frontend + API reverse proxy in production.

## Wallet boundary

The wallet package owns private cash history and exact aggregation. Expense and settlement services invoke WalletService within existing money command transactions when the actor tracks that payment. LedgerQueries composes a wallet summary into the same repeatable-read dashboard snapshot. Shared ledger queries remain independent of wallet rows. No asynchronous cash inference or second client write is needed.

## MP-011 visible-session synchronization

One authenticated query per signed-in tab polls the unread count and change revision every three seconds while visible. It checks again on focus and reconnect and backs off to ten seconds after errors. Revision changes invalidate actor-scoped financial queries. Active views refetch and inactive views are marked stale. The inbox also refreshes when only read state changes. Existing twenty-second refreshes provide a fallback. Writes refresh local views without optimistic money changes. No external broker or push service.

## Static recovery shell

The same-origin service worker is limited to explicit public assets and a navigation fallback. Browsers use the network for financial APIs. The offline page can recover without React, the API or a locally persisted account. Updates follow the normal worker waiting lifecycle to avoid interrupting financial reviews. Activation removes only older BalanceHub shell caches. No schema or REST contract change.
