# REST API contract (v1 and proposals)

## 2026-12-27 · Account delivery mode

`POST /api/v1/auth/recovery/mode` takes no body or user identity. Like other auth POSTs it requires an allowed Origin and `X-BalanceHub: 1`. Invalid origin or missing header returns 403. Success returns 200 and `Cache-Control: no-store` with only `{"mode":"email"}`, `{"mode":"test"}` or `{"mode":"disabled"}`. The response reflects smtp-inbox, local-inbox or neither respectively. It discloses no provider settings, account status or codes. It performs no lookup or send and consumes no recovery attempt.

Request and confirmation contracts are unchanged. For syntactically valid addresses outside the test allowlist, local-inbox applies its request limits and returns the same empty 204 without issuing a challenge. Email mode accepts normal registered addresses. Account existence and provider delivery are never reported by the request endpoint.

## 2026-12-27 · Registered email delivery

GET /api/v1/notifications/email-preferences returns {"enabled":false} by default. PATCH the same route with exactly one boolean enabled field to update your own setting. Both require a bearer session with application access. The acting account comes from authentication. Invalid bodies, including extra address or user fields, return 400. Anonymous access returns 401. Verification policy still applies. There is no arbitrary email submission endpoint.

Registration with smtp-inbox queues a combined welcome and verification code. Manual resends and password resets remain independent of activity preferences. A 201 or 204 acknowledges the application action, not provider acceptance or inbox receipt.

## 2026-12-27 · Account security

Recovery and verification routes and response schemas are unchanged. SMTP 204 acknowledges persisted work only. The queue admits up to 64 pending jobs across workers. A new request supersedes previous pending work for that address and purpose. Each send attempt issues a fresh code that invalidates the previous one. Use the most recently issued code, or request another if email arrived out of order. Confirmation cancels relevant queued work. No lost-inbox recovery API has been approved.

## 2026-12-26 · Account recovery development branch

Registration, login and refresh user objects and GET/PATCH /users/me profiles include booleans emailVerified and verificationRequired. When real email delivery is enabled, all accounts including existing accounts must verify before accessing financial features. Sign-in, sign-out, refresh, account profile, recovery and verification remain available. Unverified sessions cannot access connections, notifications, activity or financial endpoints. Verification unlocks the current session on the next request. Password reset does not verify an address. Protected application requests from an authenticated unverified user return 403 when verificationRequired is true. Access JWTs require a sid matching a live session family. Older tokens without sid require refresh or sign-in.

Either local-inbox or smtp-inbox adds these POST routes under /api/v1. Success returns 204 without a code or new session.

| Route | Body | Authorization |
| --- | --- | --- |
| /auth/recovery/request | {email} | Trusted Origin and X-BalanceHub header. Same response for unknown addresses. |
| /auth/recovery/confirm | {code,password} | Same origin checks and registration password policy |
| /users/me/verification | Empty | Bearer |
| /users/me/verification/confirm | {code} | Bearer matching the challenge owner |

Invalid, used, superseded, expired or mismatched codes return 400. Throttling returns 429. Local delivery failures or a full SMTP queue return 503. SMTP request acceptance returns 204 regardless of account existence or later transport failure.

**BalanceHub: Collaborative Expense Management System**

Activity and per-connection activity include SETTLEMENT_DISPUTED for both participants, including when filtered by type. A dispute remains a terminal REJECTED settlement with disputed=true. The activity event status is DISPUTED. Monthly planning lists templates from their start month onwards. A template never reserves cash.

## Phases 3–6 · V10 API additions

All paths below are relative to /api/v1. Require a valid bearer and an active user. Send a fresh UUID Idempotency-Key per POST intent and preserve the same body on retry. Invalid input returns 400, forbidden decisions 403, inaccessible records 404 and conflicting retries or duplicates 409. INR amounts are integer paise encoded as strings.

- POST /wallet/transactions accepts optional category (shared expense categories) and fundSource (CASH, BANK, UNSPECIFIED) for manual records. History includes both. A linked settlement still takes only settlementId.
- POST /expenses accepts optional groupId and splitType PERCENT with shares [{userId,basisPoints}]. Basis points are positive integer strings totaling 10000. The server allocates exact paise, persists EXACT and returns the resulting shares. Group owner must have accepted connections to every invited participant selected and each must have joined.
- POST /settlements accepts optional reference up to 64 ASCII letters, numbers, dot, underscore, slash or hyphen. POST /settlements/{id}/dispute requires a nonblank reason up to 200 characters from the intended receiver. Responses include reference, decisionReason and disputed. A dispute is a terminal REJECTED record with disputed=true, leaves debt unchanged and produces SETTLEMENT_DISPUTED.
- GET /planning?month=YYYY-MM defaults to the current Indian month. Returns month, limits, categories, kinds, spent, income, reserved, remaining, daily, rows, items, groups and pending. Daily is null outside the current month. Remaining is null without a total cap. Groups and pending incoming/outgoing reflect current state. Only the owner sees the accepted group member list. CSV exports filtered budget rows. CASH_IN is budget income. Spending includes PERSONAL_EXPENSE, CASH_OUT and the actor's SELF or APPROVED allocations by expense date. Shared rows use the share UUID, kind SHARED_EXPENSE and source ALLOCATION. No other participant amounts, original bill debit, opening balance or settlements appear. Gross wallet flows remain available via /wallet and /wallet/transactions.
- POST /planning returns 200 with {id}. Use the following action-specific fields. The server derives the actor and records a private audit event.

| action | Additional fields | Effect |
| --- | --- | --- |
| LIMIT | month, category, amount | Current month only. TOTAL, LOW, ALLOWANCE or expense category. Upsert plan without posting funds. |
| PLAN | label, amount, starts, category, cadence | ISO date from today, ONCE, MONTHLY or TEMPLATE. |
| RECORD | id, month, fundSource | Reviewed expense in current month. Scheduled item already recorded returns 409. Templates are reusable. |
| STOP | id | Deactivate plan. Preserve wallet entries. |
| GROUP | name, members | Invite 1–50 distinct accepted peers by UUID. |
| ACCEPT, DECLINE, LEAVE | id | Act on own group membership. |
| REMOVE | id, member | Owner removes an accepted member. |
| REMIND | id | Sender reminds intended receiver of a pending payment once per local day. |

Notifications also include GROUP_INVITATION, GROUP_CHANGE, LOW_FUNDS, BUDGET_LIMIT and SETTLEMENT_REMINDER.

Implemented endpoints use /api/v1. Settlement method values describe past actions outside BalanceHub. Only the receiver can confirm receipt. A confirmation records their statement, never bank verification. The optional note and reference are private to the participants. No bank callbacks or payment initiation routes exist. Future routes below are design proposals.

Base URL /api/v1, JSON UTF-8, UUID lowercase strings, ISO 8601 UTC timestamp, ISO date, all money as decimal integer paise strings. For INR display divide exactly by 100. All endpoints authenticated unless marked public. Actor is always principal; IDs in path/body identify resources/other participants, not the current user. All private responses Cache-Control: no-store. Use DTOs and OpenAPI checked against code when implemented.

## Common conventions

- Standard success: object below (no redundant envelope); list { "items": [...], "nextCursor": null } with opaque cursor, default limit 20 max 100. Bad cursor 400. Stable descending created_at,id; optional filters explicit. 201 create, 200 decisions/reads, 204 simple logout, 204 marking read. Do not automatically use 204 for financial writes (idempotency records response).
- Error application/problem+json:
```json
{
  "type": "about:blank", "title": "Conflict", "status": 409,
  "code": "SETTLEMENT_BALANCE_CHANGED",
  "detail": "The outstanding balance changed. Review this settlement.",
  "requestId": "server-request-id",
  "fieldErrors": []
}
```
400 VALIDATION_ERROR; 401 UNAUTHENTICATED/INVALID_CREDENTIALS; 403 FORBIDDEN for known action not allowed, 404 NOT_FOUND for hidden/unrelated resource; 409 CONNECTION_EXISTS, INVALID_STATE, CONNECTION_HAS_OPEN_ITEMS, SETTLEMENT_BALANCE_CHANGED, INSUFFICIENT_BALANCE, IDEMPOTENCY_CONFLICT; 429 RATE_LIMITED, 500 INTERNAL_ERROR (safe generic detail). Duplicate normalized email -> 409 EMAIL_IN_USE; note account enumeration consideration in SECURITY. 401 expired access token -> one single-flight refresh and retry same original key. No stack traces.
- Writes to wallet transactions, expenses, shares, settlements, disputes and corrections require Idempotency-Key UUID. All other mutating operations must have deterministic state/unique constraints and safe retry behavior. Read business rules.
- Endpoint status transitions and authorization below mandatory. GET never changes state.

## Auth and profile

Implemented in MP-005. All four auth POSTs require an exact allowed Origin and X-BalanceHub: 1 through the same-origin proxy. The bh_refresh cookie is scoped to /api/v1/auth. Only Bearer tokens authenticate GET and PATCH /users/me. Passwords require at least 12 Unicode code points and at most 72 UTF-8 bytes. Display names are trimmed, nonblank and limited to 80 UTF-16 units. Validation fieldErrors can contain field names. Login errors for unknown accounts and wrong credentials use the same INVALID_CREDENTIALS response. Connection lifecycle endpoints are also implemented.

| Method & path | Body / result | Rules |
|---|---|---|
| POST /auth/register (public) | {email,displayName,password} -> 201 {id,email,displayName} | Normalize email, validate password; login separately. |
| POST /auth/login (public) | {email,password} -> 200 {accessToken,tokenType:"Bearer",expiresIn:900,user:{id,email,displayName}} | Set opaque refresh cookie, CSRF/origin guards; generic credentials failure. |
| POST /auth/refresh (cookie) | empty -> same login response | Rotate/revoke token family on reuse; enforce CSRF. |
| POST /auth/logout (cookie) | empty -> 204 | Revoke session, expire cookie; may accept expired access token if valid refresh cookie. |
| GET /users/me | {id,email,displayName,createdAt} | Only authenticated owner. |
| PATCH /users/me | {displayName} -> profile | Email changes and password resets excluded from profile PATCH; no mass assignment. |

## Connections

MP-006 implements requests, list, detail and decisions. MP-008 implements the member-scoped balance and share activity endpoints. Send the access Bearer token on every connection request. Existing pending invitations return 200 in either direction. A new invitation or re-invitation returns 201. An accepted pair returns 409 CONNECTION_EXISTS. A self-invite returns 400 and an unknown or inactive invite target returns generic 404. A non-member gets 404, a member acting in the wrong role gets 403 and an invalid transition gets 409. Re-invitation preserves id and createdAt and resets requestedByMe relative to the new sender.

| Method & path | Body/query / result | Rules |
|---|---|---|
| POST /connections/requests | {email} -> 201 connection DTO or 200 existing pending | Match exact normalized email; not self; reverse pending not auto-accepted. |
| GET /connections | status?, limit?, cursor? -> connection DTO page | Only requester/recipient pairs. Default all visible statuses, optionally ACCEPTED. |
| GET /connections/{id} | connection DTO | Pair members only. |
| POST /connections/{id}/accept | empty -> 200 DTO | Recipient only, pending. |
| POST /connections/{id}/reject | empty -> 200 DTO | Recipient only, pending. |
| POST /connections/{id}/cancel | empty -> 200 DTO | Requester only, pending. |
| POST /connections/{id}/remove | empty -> 200 DTO | Either; net=0 and open-item check. |
| GET /connections/{id}/balance | {connectionId, balancePaise, receivablePaise,payablePaise,currency,pendingIncomingPaise,pendingOutgoingPaise, pendingSettlementCount} | Perspective current user. |
| GET /connections/{id}/activity | limit,cursor -> activity page | Participant only, relevant shares and settlements. |

Connection DTO: {id,status,otherUser:{id,displayName},requestedByMe,createdAt,updatedAt}. Do not return full directory or others' email without explicit need.

## Expenses and shares

MP-007 implements creation, list and detail. MP-008 implements share decisions. Each requires a UUID Idempotency-Key. Approval and cancellation take no payload. A rejection reason is optional, trimmed, limited to 200 characters and sent only in the payer notification. A fresh command against a terminal share returns 409 INVALID_STATE. Send a UUID Idempotency-Key with POST /expenses. The authenticated payer and normalized request define replay scope. A valid retry returns the saved 201 JSON and a different valid payload on the same key returns 409. Only one of participantIds (EQUAL) or shares (EXACT) is valid. Use positive decimal digit strings without leading zeros for paise. Repeated participants, zero shares, unsupported fields, a future date or a split without another person return 400. Unavailable or unaccepted peers return 403. SHARED excludes the payer even with a self-share. Nonparticipants receive 404 for detail.

| Method & path | Body/query / result | Rules |
|---|---|---|
| POST /expenses | creation DTO below -> 201 expense DTO | Actor payer; accepted selected friends; exact total. |
| GET /expenses | role=PAID or SHARED (optional), category?, from?, to?, limit,cursor -> page | Only own paid/selected records. |
| GET /expenses/{id} | expense DTO | Payer all shares; selected other sees own share only, total hidden. |
| POST /expenses/{id}/shares/{shareId}/approve | empty -> 200 share DTO | Share recipient only, pending; ledger posted once. |
| POST /expenses/{id}/shares/{shareId}/reject | {reason?} -> 200 share DTO | Share recipient only; no ledger. Optional reason in audit/notification safely. |
| POST /expenses/{id}/shares/{shareId}/cancel | empty -> 200 share DTO | Payer only, pending; no ledger. |

Equal split example: actual UUID placeholders below must be replaced with valid UUIDs in clients/tests.
```json
{
  "description": "Lunch", "category": "FOOD", "expenseDate": "2026-12-25",
  "currency": "INR", "totalPaise": "60000", "splitType": "EQUAL",
  "participantIds": ["payer-uuid", "friend-a-uuid", "friend-b-uuid",
    "friend-c-uuid", "friend-d-uuid", "friend-e-uuid"]
}
```
Exact split replaces participantIds with shares: [{"userId":"friend-uuid","amountPaise":"12000"},{"userId":"payer-uuid","amountPaise":"3000"}]; totalPaise "15000", splitType EXACT. Do not accept both forms. Payer self optional; one or more other users. Optional replacementOfId owned by same payer; creation subject to ordinary approval and no unapproved replacement auto-netting. Server authoritative rounding. 
Expense payer DTO: {id,paidBy:{id,displayName},description,category,expenseDate,currency,totalPaise,splitType,shares:[shareDTO],createdAt}. Recipient DTO same common fields but **omit totalPaise**, share array contains only own share; splitType may be shown, no other participant list. Share DTO {id,user:{id,displayName},amountPaise,status,decidedAt,createdAt,openDisputeId?,pendingCorrectionId?}. Status values per DATABASE.

## Disputes and corrections

| Method & path | Body / result | Rules |
|---|---|---|
| POST /shares/{shareId}/disputes | {reason} -> 201 dispute | Payer or share recipient; approved share, no open duplicate. |
| GET /shares/{shareId}/disputes | list of dispute DTO | Same pair only. |
| POST /disputes/{id}/request-dismissal | empty -> 200 dispute | Either party, OPEN. |
| POST /disputes/{id}/accept-dismissal | empty -> 200 dispute | Other party only, DISMISS_PENDING -> DISMISSED. |
| POST /disputes/{id}/reject-dismissal | empty -> 200 dispute | Other party only -> OPEN. |
| POST /shares/{shareId}/corrections | {reason} -> 201 correction | Either, APPROVED share, only one pending. |
| GET /shares/{shareId}/corrections | list correction DTO | Same pair only. |
| POST /corrections/{id}/approve | empty -> 200 correction | Other party, reverses original ledger once, closes dispute as REVERSED. |
| POST /corrections/{id}/reject | empty -> 200 correction | Other party, no ledger. |
| POST /corrections/{id}/cancel | empty -> 200 correction | Requester, pending. |

Dispute DTO {id,shareId,openedById,reason,status,dismissalRequestedById?,resolvedAt?,createdAt}. Correction DTO {id,shareId,requestedById,reason,status,decidedAt?,createdAt}. Expose only authorized parties.

## Settlements

MP-009 implements all six routes below. Use a UUID Idempotency-Key for each POST and retain it when retrying the same intent. A declaration takes string paise from 1 to 100000000 and a method of CASH, UPI, BANK_TRANSFER or OTHER. Optional note and rejection reason are trimmed single-line text of up to 250 and 200 characters respectively. Do not send payment credentials. Sender and receiver are inferred. A same-direction reservation exceeding the unreserved debt returns 409 INSUFFICIENT_BALANCE. On confirmation a reduced or reversed debt that cannot cover the full declaration returns 409 SETTLEMENT_BALANCE_CHANGED. This keeps the record pending for rejection or cancellation. Terminal decisions with new keys return 409 INVALID_STATE. Wrong participant roles return 403 and unrelated records return 404.

| Method & path | Body/query / result | Rules |
|---|---|---|
| POST /settlements | {connectionId,amountPaise,currency:"INR",method,note?,useWallet?} -> 201 settlement DTO | Actor debtor; receiver inferred from pair; pending reservation. |
| GET /settlements | status?,connectionId?,incomingOnly?,limit,cursor -> page | Sender or receiver only. |
| GET /settlements/{id} | settlement DTO | Sender or receiver only. |
| POST /settlements/{id}/confirm | empty or {useWallet?} -> 200 DTO | Receiver; lock pair; recheck debt; post opposite ledger. |
| POST /settlements/{id}/reject | {reason?} -> 200 DTO | Receiver; no ledger. |
| POST /settlements/{id}/cancel | empty -> 200 DTO | Sender; pending, no ledger. |

Settlement DTO {id,connectionId,sender:{id,displayName},receiver:{id,displayName},amountPaise,currency,method,note?,status,createdAt,decidedAt}. No payment credentials or actual funds movement.

## Dashboard and notifications

MP-008 implements the dashboard, balance and paginated share activity reads. MP-009 includes settlement events. The activity resourceId is the share or settlement UUID and type is the audit action. Payment notes are excluded from activity. A request event retains its PENDING status even after a decision. The unread count includes durable notifications. MP-011 implements the inbox, change checks and read actions.

| Method & path | Response | Rules |
|---|---|---|
| GET /dashboard | dashboard below | Current user only; one consistent snapshot. |
| GET /activity | type?,limit,cursor -> activity page | Relevant share/settlement events only (no others' data). |
| GET /notifications | unreadOnly?,limit,cursor -> page | Own notifications only. |
| GET /notifications/unread-count | {count:3,revision:"7.4.2"} | Current user only. Treat revision as opaque. |
| PATCH /notifications/{id}/read | empty -> 204 | Own; idempotent. |
| POST /notifications/read-all | empty -> 204 | Own only, mark up to server receipt time. |

Example dashboard for Daksh after five lunch approvals and A's dinner approval:
```json
{
  "wallet": {"currency":"INR","balancePaise":"440000","openingPaise":"500000","incomePaise":"0","expenditurePaise":"60000"},
  "currency": "INR", "receivablePaise": "40000", "payablePaise": "5000",
  "netPaise": "35000", "pendingIncomingPaise": "0", "pendingOutgoingPaise": "0",
  "pendingSettlementCount": 0, "unreadNotifications": 2,
  "connections": [
    {"connectionId":"pair-a-uuid","otherUser":{"id":"friend-a-uuid","displayName":"Friend A"},"balancePaise":"-5000"},
    {"connectionId":"pair-b-uuid","otherUser":{"id":"friend-b-uuid","displayName":"Friend B"},"balancePaise":"10000"}
  ]
}
```
connections example excerpt only; production returns up to 10 pairs ordered by most recent pair activity; full list/balance via connection endpoints, totals across ALL posted pairs. pendingIncomingPaise = pending shares where me payer and other owes me if approved; pendingOutgoingPaise = pending shares where me recipient and owe other if approved. Settlement pending separately. 
Activity DTO {id,type,occurredAt,connectionId,resourceId,actor:{id,displayName},description,amountPaise,status}; type distinguishes share state/settlement or correction; activity item ID is stable event ID (audit event); no duplicate unrelated notifications. Scope each event to pair, include share reference, derive authorized display. 
Notification DTO {id,eventType,resourceType,resourceId,message,createdAt,readAt,expenseId?}. Event types CONNECTION_REQUESTED/ACCEPTED/REJECTED/REMOVED, SHARE_REQUESTED/APPROVED/REJECTED/CANCELLED, DISPUTE_OPENED/DISMISSAL_REQUESTED/RESOLVED, CORRECTION_REQUESTED/APPROVED/REJECTED/CANCELLED, SETTLEMENT_REQUESTED/CONFIRMED/REJECTED/CANCELLED. Send only to intended counterparty, default notification summaries safe and bounded. Each action unique event key uses audit/event UUID plus recipient.
 
## Earlier alternative API proposals (not active routes)

Groups: POST /groups, GET /groups, GET /groups/{id}, POST /groups/{id}/invitations, POST /groups/{id}/memberships/{id}/accept|reject|leave|remove; group visibility explicitly scoped. Expenses with groupId optional, still pair consent.
Analytics GET /analytics/summary?month=YYYY-MM; export GET /exports/activity.csv; reminder POST /connections/{id}/reminders; push registration POST /devices and DELETE /devices/{id}; scoped group simplification GET /groups/{id}/settlement-suggestions. Before implementation define exact DTOs, rate limits, consent and tests in this file.

## API verification

Generate OpenAPI at implementation time; document dev-only local /v3/api-docs and UI path, verify against live service. Do not enable public production docs by default. Build an integration suite with separate users, fresh DB, retry keys, authorization failures and concrete balance assertions (TESTING.md).

## MP-W01 — authenticated personal wallet under /api/v1

- GET /wallet returns the dashboard wallet object shown above. All amounts are decimal strings in paise. Dashboard netPaise remains signed shared debt only.
- GET /wallet/transactions accepts limit (1–100, default 20), opaque cursor and optional settlementId. Returns {items,nextCursor}, newest first. Each item includes id, kind, amountPaise, description, nullable expenseId and settlementId, and createdAt.
- POST /wallet/transactions requires UUID Idempotency-Key. Send {"kind":"CASH_IN","currency":"INR","amountPaise":"500","description":"Refund"} or {"settlementId":"<uuid>"} alone. Manual kinds are OPENING, CASH_IN, PERSONAL_EXPENSE and CASH_OUT. Amount is 1–100000000 paise. Optional description is 1–200 trimmed characters. The server derives direction and amount from a confirmed payment. Success returns 201 and the entry.
- POST /expenses, POST /settlements and POST /settlements/{id}/confirm also accept optional boolean useWallet. The default is false for expenses and true for settlement creation and confirmation as of MP-011. True posts SHARED_EXPENSE, SETTLEMENT_SENT or SETTLEMENT_RECEIVED respectively in the same transaction. Replacement bills cannot opt in. Shared responses omit wallet data.
- Invalid inputs return 400, missing authentication 401 and unrelated payment imports 404. Conflicts return 409 with OPENING_ALREADY_SET, INSUFFICIENT_WALLET_BALANCE, ALREADY_RECORDED, INVALID_STATE or IDEMPOTENCY_CONFLICT. Retry an uncertain write with its original key and body.

## MP-010 implementation notes

All dispute and correction routes above require active bearer authentication. Every POST requires a UUID Idempotency-Key. Creation accepts only a reason of 1–300 trimmed characters without control characters. Decisions accept an empty body or {}. Histories are newest-first arrays scoped to the affected share. Invalid input returns 400, unauthorized decisions by the wrong participant return 403, unrelated resources return 404 and stale or duplicate transitions return 409 INVALID_STATE.

Activity and notifications distinguish DISPUTE_OPENED, DISPUTE_DISMISSAL_REQUESTED, DISPUTE_DISMISSAL_REJECTED, DISPUTE_RESOLVED and CORRECTION_REQUESTED, CORRECTION_APPROVED, CORRECTION_REJECTED, CORRECTION_CANCELLED. An approved correction closes any active dispute as part of the same event. Reasons remain in pair-scoped history.

## MP-011 synchronization

GET /notifications returns {items,nextCursor} ordered by createdAt and id descending. Use unreadOnly, limit (1–100, default 20) and the returned cursor. A correction or dispute includes expenseId for navigation. Read actions require bearer authentication and affect only the active owner. Marking a foreign notice returns 404. Repeated reads retain the original read time. Connection transitions emit CONNECTION_REQUESTED, ACCEPTED, REJECTED, CANCELLED or REMOVED with the CONNECTION_ prefix.

Compare both count and revision from GET /notifications/unread-count. Changes trigger authenticated reads of canonical resources. GET /settlements?status=PENDING&incomingOnly=true restricts results to the authenticated receiver. The default incomingOnly=false includes both directions.

Settlement clients should send useWallet explicitly. Omitting it now tracks the debit on creation and the credit on confirmation. Send false for outside cash or when retrying a pre-MP-011 untracked command that originally omitted the field. A changed wallet choice with the same key conflicts. Insufficient tracked funds roll back the declaration. Never retry a conflict under a new key without checking the original record.
