# Business rules and accounting invariants

**BalanceHub: Collaborative Expense Management System**

## Personal plans, groups and payments

Use one private pool. Budget income includes CASH_IN only. Count PERSONAL_EXPENSE and manual CASH_OUT in full on the Asia/Kolkata date of the wallet entry. Exclude opening funds and both settlement directions from budget activity. Wallet history, gross totals and low funds checks retain actual tracked cash movements.

Use only the current user's allocated share in the original expense month and category, whether or not the payer tracked the cash. SELF counts immediately. APPROVED counts after consent, including while an informational dispute or correction request is open. PENDING, REJECTED, CANCELLED and REVERSED contribute zero. A payer without a SELF share contributes zero. A reversal removes the affected allocation from its original month. Evaluate replacement shares independently under the same consent rules.

A ₹1,000 wallet-funded bill with ₹400 allocated to the payer debits ₹1,000 and consumes ₹400 of a ₹500 Entertainment limit. The other ₹600 counts for the corresponding participants after approval. Partial and full payments never count again. Monthly and category totals, remaining budget, daily allowance, CSV and limit warnings use the same basis. Previously delivered notices remain historical.

Use Asia/Kolkata dates. Daily paise = floor(max(0, min(available, monthly cap − spent) − unrecorded scheduled costs) / calendar days left including today). With no cap use available funds. An allowance never adds funds. Unpaid scheduled costs remain reserved within their month. Monthly day 29–31 clips to the last valid day. Templates are independent quick entries. Scheduled recording is unique per plan and month. Budget and low-funds alerts are deduplicated by user, month and category.

Percentage shares use floor(total × basisPoints / 10000), then award one paisa in descending fractional remainder order with canonical UUID text ascending for ties. Reject zero shares. Group invitations do not imply expense consent. Only the receiver may dispute a pending payment. A disputed rejection releases the reservation and preserves the cash record.

The sender records a payment already made outside the app. The receiver independently checks receipt. Rejection or cancellation never implies a cash refund. Never infer verified bank funds from manual records.

This is an expense-sharing ledger, not a banking ledger or legal debt adjudication. User consent is required for posted app balances.

## Money

- Currency INR only. All monetary amounts use positive integer paise at storage/command boundaries. API sends base-10 integer **strings** (e.g. "10000" = Rs 100). Computed balances may be signed strings; no JS Number money calculations, floating-point math, or exponent notation. Java long with checked operations; use BigInteger for aggregate/intermediate math then validate range, or BigDecimal exact conversion at display boundary. PostgreSQL SUM(bigint) is numeric; validate range before conversion.
- Max individual expense/settlement 100000000 paise (Rs 10 lakh), a proposed product limit; max selected debtors 50. Amount must be at least 1 paisa; sum of shares including payer share equals total. For rounded split, reject if any selected participant receives zero.
- Equal split: canonical participant order by UUID lowercase string ordinal; floor(total/n) plus one paisa for the first remainder participants. Server computes; client previews. For 10001 paise among 3: 3334, 3334, 3333.
- Exact split: validated positive shares, no duplicates, total matches exactly. Payer optionally has a positive self-share; excluding payer means payer fronted the entire selected group amount. The payer's self-share is not a debt. Payer must choose at least one other accepted friend. Percentage splitting deferred; when approved use exact normalized basis points plus largest remainder, deterministic tie-break.
- Date of expense is user-selected ISO date (Asia/Kolkata UI default); audit timestamps UTC, immutable server clock. Validate date not in future relative to configured local product timezone; allow historic dates.

## Pair connection

Canonicalize two distinct UUIDs by lowercase hyphenated string ordinal, consistent with PostgreSQL UUID ordering. Store one pair low/high row and request actor. PENDING -> ACCEPTED or REJECTED (recipient only); requester may cancel PENDING -> CANCELLED. ACCEPTED -> REMOVED by either only if net zero and no unresolved pending shares, open disputes/corrections or pending settlements. Lock the pair; accepted status is checked for every new financial action. Old records remain visible to relevant participants after removal. Re-invite rejected/cancelled/removed pair under throttling using same row and new status + audit. Crossed invite returns existing request; other user must explicitly accept. Never implicitly approve.

## Share lifecycle

A single expense belongs to its payer/creator; persist all shares atomically. Non-self shares start PENDING, self share SELF. Recipient can APPROVE -> APPROVED and one posting, or REJECT -> REJECTED (no posting). Payer may CANCEL PENDING -> CANCELLED (no posting). Terminal transitions cannot be repeated except idempotent replay. Parent expense is immutable after submission: display status derived from share states; if corrected, create new replacement expense and link to old one. Expense is visible only to payer and selected participants with appropriate field filtering; participants do not see others' shares or total unless they are the payer (MVP default). A recipient may see own share even after rejection/cancellation.

Approved shares can have a dispute OPENed by either party with bounded reason, visible only to pair and payer. A dispute does not change balance. Either may request correction reversal (reason required, one open request per share); other approves or rejects; approval posts a reversing entry atomically and marks share REVERSED. Other party can dismiss an informational dispute only by mutual consent (a resolution proposal accepted by counterpart); MVP simplest: resolve by approved reversal or both confirm dismiss. Rejecting or dismissing reversal leaves share APPROVED with dispute status unchanged except explicitly resolved. No automatic reimbursement even if a reversed share had been partly settled: ledger may flip sign; dashboard displays true balance. Never mutate existing ledger entry amount/parties.

## Ledger model

Each row stores positive amount, creditor and debtor, type and reference; negative amounts are not stored. Entry types:
- EXPENSE: debtor = approved share user; creditor = payer; amount = share.
- SHARE_REVERSAL: debtor = original creditor; creditor = original debtor; amount = original share; references original entry and approved correction.
- SETTLEMENT: sender is current debtor, receiver current creditor; ledger posts debtor = receiver, creditor = sender (opposite direction), amount confirmed.

For canonical pair L/H, signed balance from L's perspective:
```text
bL = SUM(amount where creditor=L) - SUM(amount where debtor=L)
bH = -bL
```
Positive = other owes me (receivable); negative = I owe other (payable); 0 = settled. Aggregate confirmed pair balances for user U:
```text
receivable = sum(max(pairBalance, 0))
payable    = sum(max(-pairBalance, 0))
net        = receivable - payable
```
Pending shares, pending settlements, and disputes shown separately. A dispute doesn't remove already-posted debt. Dashboard and pair views use source ledger entries, not mutable balance columns or duplicate records. Financial history persists even when net zero. Every entry has exactly one unique typed reference; reversals link original and cannot repeat.

### Worked example

| Event | Creditor | Debtor | Posted paise | Daksh vs A |
|---|---|---|---:|---:|
| Daksh's lunch share approved | Daksh | A | 10000 | +10000 |
| A's dinner share approved | A | Daksh | 15000 | -5000 |
| Daksh declares payment (pending) | — | — | 0 | -5000 |
| A confirms payment | Daksh | A | 5000 | 0 |

Total group balance across all participants equals zero. Sum of receivables equals sum of payables globally for the same set of ledger rows.

## Settlements

Only current debtor can create a pending declaration to current creditor in an accepted pair; method CASH, UPI, BANK_TRANSFER, OTHER, optional note without sensitive references, never an actual payment. Amount > 0 and <= owed at create time. Outstanding pending amounts for same direction count toward reservation at create; reject overlapping requests exceeding debt. Only receiver may confirm/reject; sender may cancel before confirmation. At confirm, lock pair and recompute balance. If amount exceeds current debt or direction changed, return 409 SETTLEMENT_BALANCE_CHANGED, leave pending for cancellation/rejection; do not silently partially confirm or create opposite debt. All posted settlements are immutable in MVP; if mistaken, support a mutually approved reversal later; never delete a confirmed payment. A genuine overpayment/refund would require separately approved feature. Confirmation date/time stored UTC.

## Concurrency and idempotency

All per-pair balance-changing workflows acquire canonical connection row lock before share/settlement/correction rows. For multi-pair expense creation lock pairs in canonical order. Consistently lock parent connection first; membership locks when needed must follow documented order. Use READ COMMITTED with explicit row locks and unique constraints; a competing write waits and re-checks authorization/status. Update state, ledger, audit and durable notifications in same transaction.
- Every retriable money command requires Idempotency-Key UUID. Store (actor, method, normalized path, key) unique + normalized request hash, response status/body, creation timestamp in same transaction as mutation. Same key + same payload returns original result; different payload -> 409 IDEMPOTENCY_CONFLICT. Retain money-command keys with history; no short TTL that permits duplicate financial outcomes. Failed requests do not cache successful result. Unique ledger constraints and state guards independently prevent duplicate approvals.
- Make notification recipient/event key unique. In-app notifications committed with write; external delivery via outbox (later).
- Use bounded retries on serialization/deadlock, never replay with a new key automatically; clients retry same key after timeout. Read consistent dashboard in one statement/transaction snapshot; UI refresh on changes.

## Optional debt simplification (later)

For consenting group, compute net per participant for specifically scoped ledger only. Match debtors/creditors greedily by magnitude (heaps, O(n log n)); record suggestions, not ledger changes. This approach reduces transactions but does not promise mathematically minimum number. Never suggest payment to non-consenting stranger, reassign private pair obligations silently, or erase original debts.

## MP-W01 — personal cash

Every account starts at zero. One positive opening entry is separate from income. Available paise equal opening plus gross income (cash in and settlement receipts) less gross expenditure (cash out, personal expenses, full wallet-funded bills and settlement payments). Debits require sufficient funds. Shared net equals posted receivables less posted payables and never includes personal cash.

With ₹5,000 opening and a ₹600 wallet-funded lunch, cash immediately becomes ₹4,400. An unpaid friend owes nothing until approval. A ₹300 approval changes only shared debt. An actual ₹300 receipt recorded once brings cash to ₹4,700. Personal expenses never post debt.

Recording a tracked payment debits the sender immediately. Only a confirmed settlement may credit its recipient. Either party may record their own side later after confirmation. Tracking defaults on for settlements. Each participant can explicitly exclude money outside their tracked wallet. Rejection, cancellation, share decisions, debt corrections and reversals create no cash. Record an actual refund separately. Never record the same payment again as manual cash.
