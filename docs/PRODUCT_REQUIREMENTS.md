# Product requirements

## 2026-12-27 · Registered email delivery

Activity email is off by default. Opted-in verified users can receive connection requests, shared expense requests and decisions, settlement review requests and confirmations, reminders and budget or low-funds alerts. In-app notifications continue regardless of email preference. Do not email historical, already read or obsolete requests. Registration sends one welcome message with verification instructions when delivery is configured. Password reset and verification do not require activity consent.

## 2026-12-26 · Verification and recovery

When real email delivery is enabled, all accounts including existing accounts must verify before accessing financial features. Sign-in, sign-out, refresh, account profile, recovery and verification remain available. Unverified sessions cannot access connections, notifications, activity or financial endpoints. Verification unlocks the current session on the next request. Password reset does not verify an address.

**BalanceHub: Collaborative Expense Management System**

Phases 3–6 implement the approved scope on a disposable V10 stack. See PROJECT_STATUS for tested paths. Persistent groups are owner-led and invite-only. Percentage splits become exact paise. Budget and recurring controls are personal. Reports reflect tracked cash movement. Manual payment disputes reject the record without creating a refund.

Students, hostel residents, roommates, friends, families and individual users can track funds and bilateral obligations. The revised scope includes monthly allowances, manual cash and bank tracking, personal categories, monthly and category budgets, low-funds warnings, budget alerts and planned expenses. Keep forecasts visually distinct from recorded funds. Show monthly income and spending, daily budget, upcoming costs, shared totals, approvals and recent activity as data becomes available.

Planned recurring templates cover rent, hostel and mess fees, utilities, internet and groceries. Generate one reviewable occurrence per schedule and period even under retries. Preserve participant consent. Reports need date and category filters, personal versus shared totals, amounts pending confirmation, budget utilization and private CSV exports. See PROJECT_STATUS for gaps.

## Problem and audience

The owner lives in a PG with five friends (six residents total). One person pays a shared lunch or dinner bill, then manually messages each friend to recover money. Messages are scattered; opposite-direction expenses make it hard to know who owes whom.

Goal: connection-first expense management with a shared, auditable transaction and personalized dashboard on both sides. Six users can form a full logical mesh with five neighbors each and 15 unique pairwise connections; the app supports arbitrary network sizes, without automatically connecting all users. Backend is centralized.

## Personas and permissions

- Registered participant: manage own profile, accepted connections, own expenses/shares, settlements, notifications, and memberships.
- Expense payer/creator: record money already paid by them on behalf of selected connections; can withdraw unapproved shares, request correction/reversal for approved shares.
- Share debtor: see only their own share and relevant expense context; approve/reject, dispute approved share, track pair balance.
- Settlement sender: declare a payment already made outside the app; receiver confirms/rejects. Neither can assert the other received money.
- Group owner: create group and invite accepted connections; may manage group membership, not approve others' debts or access others' private transactions. No global admin UI in MVP.

## Scope and priorities

| ID | Priority | Feature / acceptance |
|---|---|---|
| F01 | MVP | Register, login, refresh, logout, me, edit display name; another user cannot read secrets. |
| F02 | MVP | Invite by exact email; recipient accepts/rejects; duplicate/reverse requests cannot create duplicate pair; remove/reconnect under safe rules. |
| F03 | MVP | Individual expense: select one accepted friend; enter description/category/date/amount; payer sees pending share, recipient receives notification. |
| F04 | MVP | Multi-person expense: select 1+ accepted friends, optionally include payer; equal or exact splits; preview rounding and exact total before submit. |
| F05 | MVP | Recipient approves/rejects pending share; approved share posts a debt exactly once; unpaid/pending state is distinguishable. |
| F06 | MVP | Bidirectional pair balance and overall dashboard: receivable/payable/net with amounts in INR, pending items separately. |
| F07 | MVP | Expense and settlement history with date, amount, category, actor, status, and cursor pagination; pair detail includes relevant history only. |
| F08 | MVP | Record external cash/UPI/bank payment (method metadata only); recipient confirms or rejects; confirmed amount reduces pair debt. No actual fund transfer. |
| F09 | MVP | Persisted in-app notifications for request/approval/rejection, expense/share decisions, settlement, disputes; read/unread, badge, polling updates. |
| F10 | MVP | Correct an incorrect approved expense through consented reversal. Before approval payer may cancel pending shares. Preserve audit history. |
| F11 | MVP | Approved-share dispute: participant reports issue; flagged debt stays posted until consented reversal. Resolution is visible to each pair. |
| F12 | MVP | Installable responsive PWA, offline read-only shell, clear retry state, no offline financial writes. |
| F13 | Next | Optional PG/family/trip groups, accepted invitations, scoped group expenses, leave/removal safeguards. |
| F14 | Next | Percentage/weighted splits, recurring expense templates (review before posting), manual reminders with limits. |
| F15 | Next | Personal category/month analytics, export current user's visible history (CSV); do not expose private shares. |
| F16 | Next | Real-time notifications via authenticated WebSocket/SSE and opt-in web push, device token management. |
| F17 | Later | Debt simplification suggestions limited to explicitly participating group, no silent reallocation, preserve bilateral debts until joint approvals. |
| F18 | Retired | External payments are recorded manually. No payment initiation or bank verification. |

## Core flows

1. Daksh registers and invites five emails. Accepted friend requests establish one undirected pair each, not a duplicated directional list. All friends can independently invite each other.
2. Daksh pays Rs 600 at lunch, selects his five friends plus himself, equal split: Rs 100 each. Five pending shares/notifications, self share recorded without debt. Each friend can only approve their own Rs 100.
3. If all five approve, Daksh receivable Rs 500 and each friend payable Rs 100; nothing else changes.
4. Friend A pays Rs 300 at dinner for self and Daksh, equal split. After Daksh approves Rs 150, pair net = Daksh owes A Rs 50. Both original expenses remain visible. Other pairs are unaffected.
5. Daksh pays A Rs 50 externally, records settlement; until A confirms, pending settlement is shown and debt remains Rs 50. After A confirms, pair balance is zero. Both dashboards update.
6. If a friend rejects an incorrect share, no debt is posted. If they dispute an already-approved share, debt stays until a counterparty agrees to reverse. Both can see history.

## Non-functional requirements

- Correctness: deterministic minor-unit math, consistent reads and idempotency under retries; no contradictory dashboards.
- Privacy: only relevant participant records and permitted group membership data visible. User can see own data; no public leaderboard, no contact scraping.
- Responsiveness: common screens usable from 320px wide through desktop; keyboard accessible, WCAG 2.2 AA as design target.
- Reliability: database transactions and durable notifications; external delivery is retryable; money operations fail closed on conflicts.
- Performance target for pilot: p95 API latency under 500ms in controlled local/pilot load for ordinary reads; measure before claiming, not guarantee. Cursor pages bounded to 100.
- Security: HTTPS outside localhost, secure secrets, server-side validation, OWASP-inspired threat model, rate limiting.
- Maintainability: modular monolith, typed DTOs, migration versioning, tests, versioned project docs.
- MVP exclusions: real payment processing, banking integration, multicurrency, split optimization, group-wide monitoring of private debts, chat integration, ads, AI categorization, receipt OCR, native mobile binaries.

## MP-W01 — private wallet

Every registered user can maintain an initial balance, record income, cash out and personal purchases, and page through all entries. The signed-in overview must separate available balance, gross income and gross expenditure from shared receivables, payables and signed net. Wallet-funded bills reduce available funds in full at creation. Only participant consent affects shared debt. Each side controls its own settlement tracking. No payment processing or custody.

## MP-011 shared updates

A receiver sees incoming settlement requests in the existing pending section with sender, amount, date and review actions. Both parties see posted debt and history after the next visible poll or reconnect. A ₹200 request against ₹500 leaves ₹500 posted until confirmed, then both see ₹300. Rejection keeps the prior debt and terminal history. Offline users can return to the persisted inbox. No offline financial writes.
