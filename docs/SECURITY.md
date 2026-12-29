# Security and privacy

The recovery mode endpoint requires the existing trusted Origin and X-BalanceHub header. It accepts no address, performs no account lookup and returns only the delivery mode with caching disabled. Server-side restrictions apply even to direct requests. The test profile checks the synthetic address pattern before issuing a challenge and again before writing a file. An unsupported address receives the same generic acknowledgement. Client settings cannot enable SMTP. The production transport always uses a registered address resolved from the database.

## 2026-12-27 · Registered email delivery

The API never accepts an activity email destination, subject or template from the browser. Before dispatch the worker rechecks the notification owner's current database email, active status, verification, opt-in time and unread state. It checks pending/confirmed resource state and participant identity. Account jobs match the supplied lookup digest against the stored account and send only to its registered address. Only a single mailbox is allowed. Templates omit amounts, personal names, notes, categories and counterparties. No provider response bodies are logged. Opt-out stops unclaimed activity messages. It cannot recall mail already submitted.

Production requires Gmail API using the sender-only gmail.send grant. See [OAuth setup](GMAIL_API_SETUP.md). Only the backend holds refresh credentials. Short-lived access tokens stay in process memory. HTTPS endpoints are fixed and redirects disabled. Never log HTTP headers, request bodies, provider responses or MIME content. Do not enable Java HTTP wire debugging. Reject missing configuration and revoked grants without bypassing verification. Local SMTP requires STARTTLS. Keep the synthetic inbox isolated.

## 2026-12-27 · Account security

The backend disables automatic forwarded-header handling. Registration, login and account actions use the direct peer unless its IP matches BH_TRUSTED_PROXIES. Only a single literal X-Forwarded-For value from an explicitly trusted peer is accepted. Multiple, malformed and comma-separated values fall back to the peer. Never trust an edge that appends client-supplied values or an address shared with untrusted clients. Login and registration remain process-local. Validate the actual proxy chain before public use.

The account worker never stores plaintext codes in the queue. Unknown addresses receive the same admission and asynchronous processing as known addresses. Interrupted jobs have bounded retry leases. Avoid enabling real mail on restored copies with pending jobs. See the [recovery-code proposal](RECOVERY_CODES_PROPOSAL.md) for the unapproved lost-inbox flow.

## 2026-12-26 · Account recovery development branch

Local test delivery accepts only synthetic @example.test addresses with a restricted local part. Never enable local-inbox for shared or public environments. Anyone with inbox access can reset these synthetic accounts. Codes use 32 random bytes, expire after 15 minutes and are single use. Only digests go into PostgreSQL. Plaintext files live in sandbox tmpfs or ignored test output. No mail provider is configured.

Across instances sharing PostgreSQL, allow four requests per purpose/address, 20 requests per IP and 30 confirmations per IP per 15 minutes. Login, refresh and confirmation serialize on the account. Reset invalidates unused challenges and all sessions. Each authenticated request checks the JWT family against active sessions. Confirmation writes an audit event. SMTP mode enforces verified access for all accounts using current database state on every authenticated request. A bounded background worker performs lookup and delivery. Only sanitized warning text is logged on failure. Rate-limit keys are hashed, not anonymized. The peer IP can be a shared reverse proxy. Review trusted proxy configuration, provider limits, retention and timing before public use. Existing login and registration counters remain process-local. See [OWASP recovery guidance](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).

**BalanceHub: Collaborative Expense Management System**

The V10 runtime guard checks both table and column privileges. It refuses history access, schema creation, application table DELETE, TRUNCATE or TRIGGER privileges, and UPDATE on ledger, immutable expenses, audit, wallet transactions or plan receipts. Each of the six expected enabled triggers must target its expected table and invoke the expected function. These startup checks complement the V8–V10 grants and participant checks. They do not replace periodic privilege reviews.

The isolated stack publishes only the frontend to 127.0.0.1. The private network has no database host port. Use generated disposable environment secrets and avoid printing Compose interpolation or container environments. Do not reuse these credentials. The bootstrap job alone receives both role passwords, migration receives only its own password and the API receives only the application credential plus its JWT secret. Use HTTPS and Secure cookies outside this loopback test. Reports and CSV contain private data. CSV cells are quoted and spreadsheet formula prefixes escaped.

Reject payment-provider integration and credential collection. Never request banking OTPs, PINs or account credentials in settlement notes. Treat notes as private untrusted input. Keep test accounts isolated from the preserved database.

## Database release gate

Follow [role isolation and restore checks](DATABASE_SECURITY.md). Keep admin and migration secrets out of the API environment. Verify effective grants including PUBLIC, memberships and column privileges after each upgrade. Runtime startup checks selected invariants only. Keep JWT authorization and participant checks in place. Restrict all public traffic to HTTPS, disable Render external database access and verify private connectivity. Test encrypted backup restoration before any release and after changes to roles or schema.


Treat financial records as sensitive even though no funds are transferred. Threats: unauthorized record access, fraudulent unilateral expense addition, duplicate/replayed financial postings, compromised sessions, credential guessing, enumeration, injection, cross-site requests, logging/caching leakage, and unnecessary data retention.

## Authentication

Normalize/validate email, password length minimum 12, maximum chosen to fit password hashing (e.g. UTF-8 bytes <=72 for bcrypt); never silently truncate. Prefer Argon2id with configurable verified resource cost, otherwise bcrypt tuned appropriately; choose compatible implementation and document parameters. No plaintext password or logs. Access JWT short lifetime 15min signed with strong environment-managed key; validate algorithm allow-list, issuer, audience, expiry, subject UUID and account state. Do not put balances in claims.
 
Refresh: random opaque high-entropy token, hash at rest, 7-day proposed absolute family expiry, rotate on use using locked session record. If revoked token used again revoke family; concurrent legitimate refresh prevented client-side single-flight. Cookie HttpOnly, Secure in production, SameSite=Lax for same-origin deployments, scoped Path=/api/v1/auth, no broad Domain. Logout expires cookie and invalidates session; access token expires as designed (for immediate revoked-session enforcement use server check or denylist; document chosen behavior). If using session checks, include session/family ID claim and verify active family. Deactivated accounts denied.

Auth cookies require CSRF prevention: enforce trusted Origin/Referer (including login/logout/refresh) and an anti-CSRF token/header scheme for cookie-auth requests (e.g. separate readable CSRF cookie plus header validated server-side, bind token to session where applicable). Document concrete flow before auth implemented. Access Bearer-only APIs not automatically cookie-authenticated. Never disable CSRF indiscriminately. CORS explicit origins localhost:5173 dev; no wildcard credentialed CORS. Production same-origin preferred; TLS. No storing access token in web storage. No public password reset/email verification until secure delivery is approved; disclose limitations for pilot and implement verification before public launch.

## Authorization matrix

| Record/action | Permitted actor |
|---|---|
| User profile | Own, others only minimal display name/ID in authorized context |
| Connection | Pair members; only invite recipient accepts/rejects; requester cancels |
| Expense detail | Payer full share list; selected participants own share only |
| Expense pending decision | Recipient approve/reject; payer cancel |
| Dispute/correction request | Payer or approved-share user; other party decides |
| Settlement | Sender/receiver read; sender creates/cancels; receiver confirms/rejects |
| Ledger and dashboard | Only actor's pair-scoped records, no global query |
| Notification | Recipient only |
| Future groups | Active member sees authorized group context, not every member's private pair debts |

For every path and nested ID verify association and actor; no direct entity serialization; prevent IDOR/BOLA (guessing UUIDs gives no access). Repositories scope queries AND services verify actions inside transaction. Hidden records 404; known resource forbidden action 403. Ignore or reject unknown DTO fields (prefer strict request parsing for sensitive commands). API has no direct ledger-create endpoint.

## Abuse and data protection

- Rate-limit login, register, invites, notification polling and reminders. Proposed pilot: login 5 failures/account/15m with IP limits, invites 20/day/account, ordinary user reads 120/min, writes 30/min; tune and avoid account-lockout abuse. Return 429 with Retry-After. No hardcoded production values; no brute force unlimited.
- Exact email invite only, no public user directory. The MVP direct invite can reveal account existence to authenticated users. Use generic lookup failure, throttle, log abuse; before public release evaluate invitation-by-code/link and generic registration responses.
- Validate length, positive amount, exact split and enums; parameterized JPA/SQL, no dynamic user SQL. Limit body size; reject huge JSON/oversized lists. Validate sanitized notification text; frontend escapes all user-provided text. Don't include executable markup.
- Idempotency, unique constraints, row locks, immutable financial entries, correction audit as in BUSINESS_RULES. Store monetary writes only when visibly approved, no coerced approvals.
- Audit status changes and actor; no auth secrets, personal contacts, raw descriptions, receipt data, or tokens in logs. Limit diagnostic context and restrict operational access. No camera/SMS/contact-list permission.
- Secrets from env/secrets manager; .env ignored; rotate if exposed. Dev DB and pgAdmin bound to loopback, DB not public; production runtime role without DDL/delete/update ledger. Separate migration role. Backups encrypted and access-controlled.
- Cache-Control no-store auth/API; service worker never persist private responses. No public debug endpoints, Swagger or DB admin.
- Logging and data retention policy to be approved before public launch. Pilot users consent to record shared expenses; avoid storing actual payment references unless necessary; only masked notes. Account deletion/export needs design compatible with shared history; don't claim compliance without review.

## MP-005 local implementation

- Auth POSTs require an exact allowlisted Origin and X-BalanceHub: 1. The required non-simple header relies on same-origin requests and no cross-origin preflight permission. Never add permissive CORS. Use Vite proxy in dev and same-origin HTTPS in production. Bearer-only profile routes ignore the cookie.
- BCrypt cost 12 with per-password salt. Passwords exceeding 72 UTF-8 bytes are rejected. Limits per 15 minutes are 20 registrations and 60 login attempts per remote IP and five failed logins per normalized account. The bounded process-local counters reset on restart and successful login clears the account counter. Tune balancehub.limits.registrations, logins and failures before pilot. Proxy deployments need trusted client IP handling.
- HS256 with a Base64 environment key of at least 32 random bytes. Issuer balancehub, audience balancehub-api, UUID subject, 900-second lifetime. Profile reads and writes require ACTIVE status. Logout revokes refresh access. Already issued access tokens remain valid until expiry for active users.
- Refresh uses 32 random bytes, SHA-256 at rest, seven-day absolute expiry and an HttpOnly SameSite=Lax cookie with Secure outside dev. Serialize rotations by user row, lock the token row and commit family revocation on replay. Do not log auth bodies, headers or cookie values.
- Verify provider delivery and production proxy behavior before public release. Review shared login and registration throttling.
## MP-006 connection access

Only a valid active bearer principal can access pair endpoints. Scope reads and locks to pair members. A cookie alone grants no access. Limit each authenticated user to 20 invitation attempts per 24-hour window by default (balancehub.limits.invites). This bounded in-memory limit resets on restart. Include unsuccessful exact lookups in the limit. Do not record email in audit rows or return peer email. Invitation lookup still permits limited account discovery as noted above.
## Personal wallet

Authenticate all wallet reads and writes with bearer credentials. Only the active principal may read their wallet, including filtered history. Never accept an acting user or wallet ID. Linked imports require participation and derive the confirmed amount and direction on the server. Shared responses, notifications and activity omit wallet choices, balances and private descriptions. Keep responses and actor-scoped replay records private. Exclude wallet routes from offline caching and clear query state on logout.

## MP-010 dispute privacy

Check payer and exact share recipient against the canonical pair. Other participants on a multi-person bill have no access to this share's reasons or decisions. Only the peer of the current dismissal proposer can accept or reject it. Only the correction requester may cancel. Reasons are excluded from activity, audit payloads and notification summaries. Read access survives removal for past participants.

## Notification isolation

The bearer principal scopes inbox pages, unread and revision checks, read updates and incoming settlement filtering. No caller-supplied recipient selects the owner. A message link grants no additional access. Destination services independently check participation. Wallet amounts and tracking choices remain private. Logout clears user-specific query caches.

## MP-012 offline boundary

Precache only offline.html, offline.css, offline.js, manifest.webmanifest and the four public PNG icons with credentials omitted. Never cache a visited page, a private query or a token. Requests carrying Authorization, API endpoints, auth refresh, cross-origin requests and writes bypass the worker. Keep API no-store headers. The HTTP helper blocks offline POST and PATCH calls. Mutation retries and offline pausing are disabled to prevent replay. Closing a tab discards its local drafts.
