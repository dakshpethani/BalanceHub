# MP-013 · Six-person pilot checklist

**BalanceHub: Collaborative Expense Management System**

**2026-12-26 · Synthetic testing only.** The owner chose a rehearsal and checklist. No real invitations, private financial data, deployment or external transfers are authorized. The test uses six authenticated accounts through HTTP, plus a seventh account for isolation. Separate Edge scenarios use two browser contexts.

## Repeat the automated rehearsal

- [ ] Start Docker Desktop. Use Java 21, Node 24 and Edge. Run npm.cmd ci from frontend on a fresh checkout.
- [ ] From frontend run npm.cmd run format:check, npm.cmd run typecheck and npm.cmd run verify. Stop on any nonzero exit.
- [ ] From backend run .\mvnw.cmd -B -ntp "-Dbrowser=true" verify. Let the test launcher select its disposable PostgreSQL database, random API port and preview on 5194. Never supply a live API or database target.
- [ ] Confirm zero failures, errors and skips. Check target/browser-test.log, target/surefire-reports and the MP-013 latency and restore lines. Compare each route's p95 to 500 ms. A reported MISS requires investigation even if the build succeeds.
- [ ] Verify V6 → V7 migration and repeat migration, restore comparison and database constraints. The test keeps its full synthetic dump and restored copy inside the disposable container.
- [ ] Record the date, scope, build identifier if available, tool versions, totals, p95 values and any limitations. Keep identities, credentials and private amounts out of diagnostics.

## Reconcile the six accounts

Use synthetic labels P, A, B, C, D and E. Each row assumes the previous row passed. A positive shared net means money owed to that participant. Each of B–E has the same expected result.

| Step | P shared net | A shared net | Each B–E | P wallet | A wallet |
|---|---:|---:|---:|---:|---:|
| Establish 15 accepted pairs and record opening funds | ₹0 | ₹0 | ₹0 | ₹5,000 | ₹1,000 |
| P records a wallet-funded ₹600 lunch split six ways | ₹0 | ₹0 | ₹0 | ₹4,400 | ₹1,000 |
| Five participants approve their own ₹100 shares | +₹500 | −₹100 | −₹100 | ₹4,400 | ₹1,000 |
| A records a ₹300 wallet-funded dinner with P. P approves ₹150 | +₹350 | +₹50 | −₹100 | ₹4,400 | ₹700 |
| P records ₹50 sent to A, awaiting receipt | +₹350 | +₹50 | −₹100 | ₹4,350 | ₹700 |
| A confirms the receipt, then retries the same decision | +₹400 | ₹0 | −₹100 | ₹4,350 | ₹750 |

- [ ] Confirm five neighbors per person. Each pair appears twice with opposite values. All six net balances sum to zero.
- [ ] Check P has ₹400 receivable and ₹50 payable after dinner. Only P and A see the dinner and settlement. B–E have empty wallets. The seventh account has no access.
- [ ] Confirm P and A retain both bills and one confirmed payment. The settlement changes the direction-specific pair balance to zero. Total tracked cash remains ₹5,100 after dinner and confirmation.
- [ ] Run the separate ₹500 debt and ₹200 partial payment scenario. Verify one posting for a retried key, rejection preserves debt, and no refund appears automatically.
- [ ] Check dismissal, reversal after settlement, concurrent decisions and rollback after a failed notification. Review history from both sides.

## Before any future live trial

These are **unrun** checks requiring a separate decision. Never assume synthetic success grants release approval.

- [ ] Obtain owner authorization for participants, environment, support contact and data retention. Obtain participant consent before collecting data. Use test amounts without moving actual money.
- [ ] Verify HTTPS, restricted database access, secret handling, sign-out, session expiry and separate user contexts. Confirm no private pages or API responses appear in the offline cache.
- [ ] Check installation and standalone launch on target Android and iOS devices. Test screen readers, keyboard focus, long names, text zoom, safe areas, reconnect and an actual service-worker upgrade.
- [ ] Agree recovery objectives. Protect a full backup in restricted encrypted storage. Rehearse recovery on a separate isolated target and verify amounts, permissions, Flyway history and account/session handling before considering cutover. See [local backup instructions](LOCAL_DEV_DOCKER.md).
- [ ] Measure ordinary reads again on representative hardware and data. Record participant feedback and owner go/no-go separately.

## Stop conditions

Pause new entries if balances disagree, cash changes twice, unrelated details are visible, an unauthorized decision succeeds, a backup cannot be verified or a write outcome is uncertain. Check the original record before retrying. Preserve history and use the same key for an uncertain command. Avoid manual ledger or wallet edits. Escalate unresolved issues to the owner before continuing.
