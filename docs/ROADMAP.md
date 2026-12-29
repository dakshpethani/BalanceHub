# Development roadmap

## Pending work

Updated 2026-12-27. Unchecked items remain open. Optional enhancements are outside the committed release scope.

### Account security and rollout

- [x] Test STARTTLS, SMTP acceptance, verification and password reset on disposable V13.
- [x] Owner confirmed both emails reached the controlled inbox on 2026-12-27.
- [x] Persist SMTP requests, retry failures and recover interrupted leases on the disposable database.
- [x] Add registered-recipient verification and recovery, one activity email preference, V14 notification delivery and optional Resend support with mocked tests.
- [x] Select delivery mode from the running backend. Owner confirmed Inbox receipt for one controlled V14 Gmail reset on disposable PostgreSQL.
- [ ] Before release, review delivery metrics and validate the chosen provider on approved inboxes, including activity messages.
- [x] Restrict forwarded client IPs to explicit proxy peers and clean expired sessions automatically.
- [ ] Verify the real proxy path and SMTP failure behavior with an approved provider. Check delivery throughput under load.
- [ ] Review the [lost inbox proposal](RECOVERY_CODES_PROPOSAL.md) before implementation.
- [x] 2026-12-27. Owner authorized the live V10 to V14 upgrade. Encrypted backup, isolated restoration, migration, grants and runtime checks passed.
- [ ] Publish the local feature branch only after approval.

### Application development

- [ ] Extend group administration, financial analytics and reports.
- [ ] Profile and optimize large transaction histories.
- [ ] Add opt-in push notifications.
- [ ] Complete privacy and account management controls, accessibility review and physical mobile device testing.

### Infrastructure and release

- [ ] Schedule the persistent private-network switch separately from the tested disposable Docker stack.
- [ ] Phase 7. GitHub Actions, branch checks, Trivy scans and GHCR publication.
- [ ] Phases 8–9. Approved Vercel and Render rollout, automated deployment and rollback.
- [ ] Phases 10–11. Minikube, Argo CD, Prometheus, Grafana, logging, alerts and independent security review.
- [ ] Phase 12. Approved six-person pilot, feedback fixes and final project documentation.

### Optional enhancements

- [ ] Consider weighted splits, debt simplification, advanced reminders, WebSocket updates and expanded financial exports.

## 2026-12-26 · Account recovery development branch

MP-019 includes an optional SMTP adapter and mandatory verification for all accounts in SMTP mode. Provider testing, persistent migration, release and privacy review remain open.

**BalanceHub: Collaborative Expense Management System**

Phases 1–6 have reached the local synthetic milestone. V14 is applied to the existing local database. Keep synthetic tests disposable. Phase 7 is next on authorization. See [status](PROJECT_STATUS.md) for checks and limits.

## Current sequence · 2026-12-26

This order supersedes the original milestone timing and dependencies. MP identifiers below remain useful for locating existing work.

| Phase | Work and exit evidence |
| --- | --- |
| 1 | Audit existing modules and align identity and manual-only scope. See PROJECT_STATUS. |
| 2 | Verify V8 grants, recovery and signed-in reads under balancehub_app in disposable PostgreSQL. Retain loopback 5435. |
| 3 | Verify personal spending and shared payment workflows. Specify allowances, personal categories, cash versus manual bank records, groups, percentage rounding, optional reference and receiver disputes. Preserve approved exact and equal splits. |
| 4 | Implement budgets, planned expenses, recurring templates, reports, scoped CSV, reminders and alerts in tested slices. Extend existing notifications. |
| 5 | Simplify existing navigation and dashboard. Check phone widths, keyboard access and readable financial labels. |
| 6 | Multi-stage backend and frontend images, non-root processes, .dockerignore, health checks and a private Compose network. Prove internal connectivity before changing loopback access. |
| 7 | GitHub Actions validates configuration, runs tests, formatting and builds, scans dependencies and images with Trivy and gates versioned GHCR publication. Require branch checks where supported. |
| 8 | With approval deploy Vercel and Render in separate demonstration infrastructure. Verify private same-region database, restricted roles, restore, HTTPS and origin handling. |
| 9 | Protected CD after passing CI, deployment history, smoke tests and compatible rollback. |
| 10 | Local Minikube namespace, deployments, services, Ingress, ConfigMaps, protected Secrets, separate PostgreSQL PVC, probes, resource limits, enforced network policies, rolling updates, rollback and HPA where supported. Argo CD reconciles reviewed Git manifests. |
| 11 | Protect Actuator, Prometheus and Grafana. Check availability, latency, errors, JVM memory, pools, container resources, redacted structured logs, alerts and final security review. |
| 12 | Obtain pilot approval before student testing. Collect feedback, resolve findings and prepare final-year documentation. |

## Milestone reference

Implement in dependency order, one verified vertical slice at a time. Approximate 8–10 weeks if owner has time; no deadlines promised. Use the audit for current completion status. Living authoritative task statuses in PROJECT_STATUS. Owner can reorder only if dependencies and invariants preserved. No speculative code generation for later milestones.

| ID | Milestone / task | Depends on | Exit criteria |
|---|---|---|---|
| MP-001 | Repository inspection, docs integration, confirm defaults | — | AGENTS/docs accessible, current git/worktree recorded, owner repo actual state reconciled. |
| MP-002 | Local PostgreSQL in Docker | MP-001 | Compose, .env.example, ignored env, healthy DB, psql connection, safe volume documented, pgAdmin optional. |
| MP-003 | Backend Spring Boot scaffold | MP-002 | Maven wrapper, Java21 compatible Boot, proper modules/config, health and PostgreSQL connection, CI-test profile. |
| MP-004 | Frontend scaffold | MP-001 | React TS Vite, router, styling, API error handling, build/lint/typecheck. |
| MP-005 | Auth and profiles | MP-003,MP-004 | V1 migration, hash/auth/refresh/CSRF, login/register/me UI, integration tests. |
| MP-006 | Bidirectional connections | MP-005 | V2 migration, canonical pairs and scoped invite workflows; two separate users can accept; mesh test. |
| MP-007 | Expenses and shares | MP-006 | V3 + required notification/audit/idempotency schema arranged using forward-only migrations (may implement V4/V5 before workflow); exact math and split preview; pending approval, no debt yet. |
| MP-008 | Ledger + approvals + dashboard | MP-007 | V4/V5 schema available; approved entry once, pair totals both sides, six-person and race tests, dashboard and history. |
| MP-009 | Settlement recording | MP-008 | Create/reserve and confirm/reject/cancel with lock and idempotency; zero balance case and conflicts tested. |
| MP-W01 | Personal wallets | MP-009 | Private history, opening funds, cash flows, optional linked payments, shared dashboard and retry tests. |
| MP-010 | Disputes, correction and audit | MP-008,MP-009 | Participant workflows, consented ledger reversal, open-item removal checks, audit privacy. |
| MP-011 | Notification and activity UX | MP-007,MP-008,MP-009,MP-010 | Polling, unread, targeted navigation, stable pagination, access control and duplicate event tests. |
| MP-012 | PWA and mobile hardening | MP-004,MP-011 | Responsive UI, installable, offline static shell, no offline financial writes, no private caches, accessibility. |
| MP-013 | MVP testing & six-user pilot readiness | MP-012 | Owner-selected synthetic scope on 2026-12-26. Six-user reconciliation, isolated PostgreSQL and browser checks, backup rehearsal and [pilot checklist](PILOT_CHECKLIST.md). Real trial deferred pending separate approval. |
| DB-SEC | Database security (verified locally) | MP-013 synthetic | Verify restricted logins, backup and isolated restore, ownership, V8 and runtime grants on the preserved local DB. |
| MP-014 | GitHub Actions, GHCR and Trivy | DB-SEC | Tests in CI, container build and scan, no secrets; explicit repo authorization for push. |
| MP-015 | Vercel and Render demonstration | MP-014 | Owner-approved cost and architecture; secure HTTPS, DB private, backup/restore, release smoke. |
| MP-016 | Groups, recurring templates and percentage splits | MP-013 + approval | Specs/API updated first; scoped membership/pair consent, tested. |
| MP-017 | Analytics/export/reminders | MP-013 + approval | Privacy scoped exports; rate-limited reminders, opt-ins. |
| MP-018 | Push/real time / debt optimization | MP-016 + approval | Consent/outbox; no unrelated debt transfers; test graph suggestions separately. |
| MP-019 | Public launch review | MP-015 + approval | Password reset/email verification, privacy/retention review, abuse controls, support, recovery. |

Migration dependencies: V1 users, V2 connections and audit_logs, V3 expenses, V4 settlements/disputes/ledger, V5 notifications/idempotency. MP-007 replaces the V2 removal guard with pair-locked financial and unresolved-item checks. MP-007 creates pending expense with notification/audit/idempotency atomically: ensure V4 and V5 exist first, even if feature code only uses V5. Never change an applied migration to fit a later task; order schema migrations ahead of corresponding features.

## Historical estimate (superseded)

Week 1: MP-001–004; week 2: MP-005–006; weeks 3–4: MP-007–008; week 5: MP-009; week 6: MP-010–011; week 7: MP-012; week 8: MP-013; weeks 9–10: MP-014–015 if owner ready. Later features separate. Record actual time/blocks in log rather than promise dates.
