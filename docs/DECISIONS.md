# Architecture decisions and open questions

## 2026-12-27 · Backend selects account delivery

The owner approved a bodyless POST /api/v1/auth/recovery/mode with the existing auth origin and custom header checks. Use a single frontend build for all modes. The running API selects email, test or disabled from the active profiles. Unknown responses cannot enable email. The host and disposable sandbox retain separate databases. Authorization for a single controlled reset was specific to this run.

## 2026-12-27 · Registered email delivery

Owner approved one opt-in activity email setting under Notifications and an optional Resend HTTPS adapter for future deployment. Keep the smtp-inbox profile switch for both transports and BH_SMTP_FROM as sender only. Reuse committed notifications as the activity outbox. Registration uses the existing challenge queue. V14 is authorized on disposable PostgreSQL only. No real messages or cloud changes in this work.

## 2026-12-27 · Account security

The owner will set SMTP values locally and authorize a controlled recipient separately. Credentials alone do not authorize delivery. The owner requested a [separate recovery-code design](RECOVERY_CODES_PROPOSAL.md) for review only. Existing verification rules continue. No persistent migration or publication was requested.

**BalanceHub: Collaborative Expense Management System**

## 2026-12-26 · Account recovery development branch

Owner approved the following access policy. When real email delivery is enabled, all accounts including existing accounts must verify before accessing financial features. Sign-in, sign-out, refresh, account profile, recovery and verification remain available. Unverified sessions cannot access connections, notifications, activity or financial endpoints. Verification unlocks the current session on the next request. Password reset does not verify an address. No external email, existing database migration or deployment is authorized by this change.

2026-12-26 · Owner clarified that budget utilization follows personal allocations. Supersede earlier gross spending rules for planning. Use the original expense date for recognized allocations. Keep existing manual cash-out treatment, historical notifications, actual wallet flows and shared ledger calculations.

2026-12-26 · Owner approved Phases 3–6 with disposable PostgreSQL only. Preserve V8 and the original running services. One pooled wallet uses manual cash or bank labels. An allowance is a projection. Calendar months use Asia/Kolkata. Reserve planned costs once from the lower of tracked funds and remaining budget. Use largest remainder for percentage splits. Require review before recording a recurring draft.

Implementation decisions for this slice include owner-created group expenses with individual opt-in, a disputed payment represented as a reasoned rejection and sender reminders limited to one per pending payment per local day. These choices preserve the existing posted ledger and receiver-confirmation contract.

Owner revision · 2026-12-26. Use the official title above, preserve the BalanceHub brand and all deployment identifiers. Retire F18. Keep existing settlement method labels and history. Use disposable PostgreSQL for authenticated checks.

Status values: OWNER_REQUIREMENT (explicit), PROPOSED_DEFAULT (reasonable design awaiting feedback, usable for planning), APPROVED (owner confirmed), SUPERSEDED. Never pretend inferred choices were explicitly authorized. If a major design changes, append dated entry with context and alternatives and update specs.

| ID | Status | Decision / rationale |
|---|---|---|
| D01 | OWNER_REQUIREMENT | Track expenses bidirectionally for PG friends; select specific members, notify each, show both dashboards; logical mesh. |
| D02 | APPROVED | Owner selected the project name BalanceHub. |
| D21 | PROPOSED_DEFAULT | PWA mobile-first compared with native apps, one codebase. |
| D03 | OWNER_REQUIREMENT | Database in Docker. |
| D04 | APPROVED | Owner selected PostgreSQL 17, balancehub DB, balancehub_admin local role, balancehub-db container, 127.0.0.1:5435 to 5432 and persistent balancehub_data volume name. Local passwords stay in ignored .env. pgAdmin remains optional. |
| D05 | PROPOSED_DEFAULT | Java 21 Spring Boot modular monolith; React TypeScript Vite, Maven, Flyway; owner's experience fits, no microservices needed. |
| D06 | PROPOSED_DEFAULT | Exact integer paise, INR-only, JSON decimal strings. Protect correctness and avoid binary float. |
| D07 | PROPOSED_DEFAULT | Require each recipient to approve before shared debt changes, keep pending separate; prevent unauthorized charging. |
| D08 | PROPOSED_DEFAULT | One undirected connection row (canonical UUID order), one posted ledger row per event; compute both views. |
| D09 | OWNER_REQUEST | External payment only. Recipient confirms debt settlement. Each party may separately record actual cash in a private tracking wallet (MP-W01, 2026-12-25). No custody or transfers. |
| D10 | PROPOSED_DEFAULT | Corrections use consented reversals, not delete/edit; disputes don't modify posted balances. |
| D11 | PROPOSED_DEFAULT | In-app notifications with polling MVP; push and WebSocket optional after pilot. |
| D12 | PROPOSED_DEFAULT | No mandatory groups; optional group workflows later; no whole group debt visibility or auto simplification. |
| D13 | PROPOSED_DEFAULT | Auth JWT short-lived + opaque cookie rotation, no localStorage; same-origin production. Email verification/password reset before public launch. |
| D14 | PROPOSED_DEFAULT | API base /api/v1, DTOs, typed errors and cursor pagination; UUID IDs. |
| D15 | PROPOSED_DEFAULT | Idempotency keys, pair-first locks and append-only audit; correct retries and race safety. |
| D16 | APPROVED | 2026-12-26 Vercel, Render API and private Render Postgres. Separate admin, migration and runtime. See DEPLOYMENT.md. Database security only for now. No spending or rollout authorized. |
| D17 | PROPOSED_DEFAULT | Groups, reminders/analytics, push, and debt simplification deferred; core pilot before extra features. |
| D18 | PROPOSED_DEFAULT | 50 debtors max, Rs 10 lakh per transaction, Asia/Kolkata dates; limits subject to pilot feedback. |
| D19 | PROPOSED_DEFAULT | Privacy: recipient sees own share and expense context, not others' amounts or count; payer sees all. |
| D20 | PROPOSED_DEFAULT | Root AGENTS.md + living markdown state tracked in project branch; future agents must inspect and update. |

## Open decisions before public launch or associated milestone

- Confirm PWA versus native, approval friction for trusted friends, UI theme, authentication and exact registration method.
- Confirm whether optional groups are essential in first release; proposed defer until individual/multi-friend workflow verified.
- Confirm whether recipient can see full bill size for shared meal; currently hidden from non-payer.
- Confirm public release data retention/export/deactivation, email verification/password reset design; do not launch public pilot without security/privacy review.
- Confirm cloud budget, region, domain, deployment target, and whether external push is necessary.
- Determine whether mutually confirmed settlement reversal/refund is required before wider use; currently confirmed records immutable in MVP. Require owner agreement for design.
- Exact dependency versions, Git repo URL/branch, local Docker port availability, tests and actual hardware unknown; inspect environment, no imagined results.

## Decision record template

Date/time and task ID:
Status / owner approval evidence:
Context:
Options considered:
Decision and consequences:
Changed files / migration/API implications:
Follow-up or rollback:

## MP-011 — 2026-12-25

The requested payment synchronization enables wallet tracking by default for new settlement declarations and confirmations. An explicit outside-wallet choice preserves independent tracking. No synthetic cash refund follows a rejection. Use the architecture's authenticated foreground polling with persistent notifications and shared state, leaving external push delivery for a later milestone.

## MP-013 — 2026-12-26

The owner limited this milestone to synthetic testing and a pilot checklist. Any real participant trial, invitations or deployment require a separate decision. Synthetic performance results and database recovery checks do not authorize a release.
