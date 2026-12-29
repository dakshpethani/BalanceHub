# BalanceHub — instructions for coding agents

**BalanceHub: Collaborative Expense Management System**

Build secure personal accounting and shared expense tracking for students, roommates, friends and families. Keep BalanceHub as the brand and balancehub as the database. Preserve the Java 21 Spring Boot modular monolith, React/Vite PWA, PostgreSQL 17 and Flyway. Use the current ROADMAP phase order and PROJECT_STATUS audit. Vercel and Render are future public targets. Minikube is local staging only.

Manual records only. Never initiate or verify payments, generate payment links or QR codes, integrate banks, hold funds or collect payment credentials. Preserve method labels and historical records. Keep migration secrets out of normal startup. Use disposable PostgreSQL for signed-in tests. Run Maven verify and frontend format:check and verify for affected paths. Include -Dbrowser=true for browser changes.

Project owner: Daksh Pethani. Project: BalanceHub, a mobile-first PWA for bidirectional shared-expense tracking and settlement recording. These instructions apply throughout this repository unless a more specific nested AGENTS.md explicitly refines them.

## Active database boundary

The existing local database was upgraded to V15 with owner authorization on 2026-12-29. Normal startup uses balancehub_app. Keep synthetic tests disposable. Do not repeat migration setup. Run scripts/Test-PrivateStack.ps1 -Build for an isolated private network check. Keep the original docker-compose.yml, balancehub_data and host port 5435 untouched. See docs/LOCAL_DEV_DOCKER.md for the sandbox instructions.

## Mandatory session startup (including every resumed or fresh session)

1. Locate the repository root containing this file. Read this file, README.md, docs/PROJECT_STATUS.md and docs/HANDOFF.md first. Read the relevant specifications listed below before changing code.
2. Inspect actual files, branch, git status and recent commits (if Git exists). Existing edits may belong to the owner: preserve them. Compare current implementation with documented status. Never assume planned work has been implemented.
3. If a handoff is stale, code and reproducible verification are evidence of actual state; the approved specifications govern intended behavior. Reconcile discrepancies without silently changing product scope. If a change would alter a financial invariant, public API contract, or approved architecture, obtain owner approval and document it.
4. Summarize the last verified state, current task, next step and any blockers. Continue the first incomplete approved task unless the owner gives a different request. Do not re-scaffold, wipe data, redo finished work, or start a new milestone just because chat history is missing.
5. Work in small vertical slices; inspect surrounding tests and conventions. Run applicable checks; distinguish commands actually run from suggested commands. If a test fails, investigate rather than claiming completion. Do not invent successful results.
6. Before ending ANY coding session (even if blocked/interrupted), update docs/PROJECT_STATUS.md (current state and evidence), docs/HANDOFF.md (concrete next action), and append a dated entry to docs/DEVELOPMENT_LOG.md. Update relevant API/schema/spec and docs/DECISIONS.md if a decision was approved or implementation differs from a previous assumption. Keep private credentials, real contacts and tokens out of docs/logs. Never commit or push unless requested; don't remove user edits.

## Source of truth / reading order

- README.md: orientation, installation and repository layout.
- docs/PRODUCT_REQUIREMENTS.md: roles, flows, scope and acceptance criteria.
- docs/BUSINESS_RULES.md: mandatory money, consent and ledger rules.
- docs/ARCHITECTURE.md: technology, modules, portability and design.
- docs/DATABASE.md: data model, PostgreSQL, constraints, migrations and transactions.
- docs/API_CONTRACT.md: REST requests, responses, authorization, errors, events.
- docs/FRONTEND_PWA.md: mobile-first interface, client behavior and accessibility.
- docs/SECURITY.md: threat model, user isolation, privacy, secrets.
- docs/LOCAL_DEV_DOCKER.md: Windows 11, Docker DB setup, commands/env.
- docs/TESTING.md: deterministic tests and quality gates.
- docs/DEPLOYMENT.md: CI/CD and cloud deployment.
- docs/ROADMAP.md: task IDs, ordering and exit criteria.
- docs/DECISIONS.md: approved choices, defaults, unresolved questions.
- docs/PROJECT_STATUS.md, docs/HANDOFF.md, docs/DEVELOPMENT_LOG.md: living state (update every session).

Owner's latest explicit direction overrides a proposed default. Don't silently override these financial rules. Files describe a **planned baseline**, not evidence of running software.

## Non-negotiable implementation guardrails

- PostgreSQL is the shared source of truth. A pair of users has one canonical undirected accepted connection, not two rows; a group of six fully connected people has 15 possible edges. Server is centralized; this is not blockchain, actual network P2P, or a bank.
- Single shared expense and immutable posted ledger entries; never duplicate independent debts for both sides. Same transaction appears from each participant's own perspective. Never expose one person's private relationship to unrelated members.
- Store INR amounts as exact integer paise (BIGINT), Java long with checked arithmetic; represent amounts in JSON as decimal strings; no float/double monetary arithmetic. Currency INR only until approved otherwise.
- Only accepted connections may be charged. Pending expenses/disputes are not posted debt. A participant must approve their own share; no unilateral charge becomes an enforceable app balance. Approved share and settlement posting are atomic, idempotent, concurrency-safe, auditable.
- Settlements record independently made payments and require recipient confirmation. No payment processing, bank credentials, UPI PIN, or automatic transfer. Preserve historical entries; use reversals and new entries, not mutation/deletion of posted money.
- Authorization in Spring Security AND application services/repositories. Derive user identity from auth; never trust userId from request as acting user. Don't return other people's expenses, balances or notification data.
- Use PostgreSQL in Docker for development. Flyway owns schema; Hibernate validate only. Never run destructive reset, docker compose down -v, drop/truncate, reset hard, force push, or broad cleanup without explicit consent and protective backup when appropriate.
- Do not embed or commit secrets, default production credentials, live personal info or generated build outputs. Use .env.example with placeholders and store .env outside git. Check relevant files before writing.
- Prefer modular monolith and React PWA; no unnecessary microservices, Redis, Kubernetes, payment gateway or infrastructure cost in MVP.
- Use clear code, DTO validation, consistent errors, migrations, tests; refrain from speculative abstractions. Never misrepresent mock data as real.
- Test money and authorization edge cases, not just happy paths. Use real PostgreSQL integration tests rather than H2 for database-specific behaviors.

## Definition of done for any task

Implementation and relevant docs agree; appropriate compile/lint/typecheck/tests executed or blockers stated; tests cover changes; no credentials leaked; security and financial invariants preserved; task status and next steps recorded. Completion status means **verified**, not just generated. Never make up a commit hash, deployment URL, seed user or test result.

## Suggested prompt for new Codex session

Read AGENTS.md and follow the startup workflow. Read the status, handoff, logs and relevant specs; inspect current repository and Git state. Resume the next approved unfinished task without overwriting completed or uncommitted work. Run relevant checks and update the handoff/status/log before finishing.
