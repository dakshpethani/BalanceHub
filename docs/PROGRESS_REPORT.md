# BalanceHub progress report

**28 December 2026 · Local development · feature/account-recovery**

BalanceHub is running locally. [Sign in](http://127.0.0.1:5173/login) with the registered email address and password. Email verification and outbound mail, including password recovery, are temporarily paused on the host at the owner's request. The project has reached the local, synthetic testing milestone for phases 1–6. Public deployment and the real six-person pilot remain pending.

## Service checks on 28 December

| Component | Result |
| --- | --- |
| React and Vite on 5173 | Started the missing frontend. Home, login, recovery and the app entry module returned HTTP 200. |
| Spring Boot on 8080 | Restarted the verified host API with the loopback dev profile. Health returned UP. |
| Account recovery | Both 5173 and 8080 now report disabled. The separate sandbox on 5196 retains test mode. See [restoring SMTP](LOCAL_DEV_DOCKER.md#temporary-local-sign-in-without-email-verification). |
| Access control | Anonymous wallet reads returned 401 on all three paths. |
| PostgreSQL | Existing balancehub-db healthy on 127.0.0.1:5435 with balancehub_data. No changes to the database or network. |

## What works locally

| Area | Verified scope |
| --- | --- |
| Accounts | Registration, sign-in, verification, single-use password recovery, throttling and session revocation. The owner confirmed the controlled Gmail reset arrived on 27 December. |
| Shared expenses | Accepted connections, groups, equal, exact and percentage splits, share approvals, disputes and corrections. Both participants see the same ledger activity. |
| Settlements | Receiver approval for manual payment records, partial payments, rejection and duplicate protection. Recording cash remains separate from shared balances. |
| Personal finances | Private wallets, cash history, monthly budgets, category warnings, recurring drafts and CSV exports. A ₹1,000 shared bill with a ₹400 personal share consumes ₹400 of the payer’s budget. |
| Notifications and PWA | Activity polling, pending decisions, unread counts, opt-in activity email, responsive screens and a public offline shell. |
| Data protection | Flyway V14, separate runtime and migration roles, startup permission checks, encrypted backup and isolated restore. Private Docker networking passed on disposable infrastructure. |

## Evidence and limitations

The 27 December verification recorded **40 Maven tests passed**, including a runner for **11 Edge scenarios**, and **21 frontend tests passed**. Lint, type checking, build, six local latency checks and a 23-table restore passed. The separate Gmail test passed in Surefire and the owner confirmed delivery. Its PowerShell wrapper exited 1 after treating native warning output as an error. The warning behavior was reproduced with mocked delivery.

The 28 December checks covered service availability and routing. Full suites were not rerun. The existing trailing space in Expenses.tsx line 118 still fails the whitespace check. Changes after local commit `fecf4c5` remain uncommitted. The public branch was last recorded at `b9d849f`.

## Next work

1. Review [lost-inbox recovery](RECOVERY_CODES_PROPOSAL.md) and the outstanding privacy controls. Check provider failure behavior, activity email receipt, proxy handling and throughput under an approved test plan.
2. Review the local changes and resolve the formatting issue before publication. Phase 7 covers GitHub Actions, Trivy and GitHub Container Registry. Publication requires approval.
3. Plan a separate maintenance window and fresh restore rehearsal before moving the preserved database to private networking. Retain port 5435 until then.
4. Complete accessibility and physical-device testing. Further application work includes group administration, reporting, large histories and opt-in push notifications.

See the [roadmap](ROADMAP.md#pending-work) for later deployment, monitoring and pilot stages, the [local startup guide](LOCAL_DEV_DOCKER.md#registered-email-recovery-on-windows) for commands and the [development log](DEVELOPMENT_LOG.md) for test evidence.
