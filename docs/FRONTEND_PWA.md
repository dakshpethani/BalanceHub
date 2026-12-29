# Frontend and PWA specification

## 2026-12-29 - Gmail and registered account recovery

Normal Windows development uses the local Gmail API. The frontend launcher checks email mode and pins the loopback proxy. In email mode an existing recovery code opens the reset form without sending an address or requesting new mail. The request and verification screens distinguish the two message subjects. The isolated test inbox keeps the synthetic domain restriction.


## 2026-12-27 · Login and password recovery

Login and registration omit dashboard navigation. The Forgot password link opens /login/recovery. The request, reset and success screens are mutually exclusive. Enter a registered email, then a single-use code and matching new passwords. An in-memory 60-second resend cooldown supplements server rate limits. Cancel and return to sign-in clear the recovery view. The UI never stores passwords or codes in browser storage or URLs.

Recovery and verification read POST /api/v1/auth/recovery/mode at runtime. In email mode the recovery form accepts valid addresses and gives the same conditional inbox instructions for every accepted request. Test mode explains the @example.test restriction before entry. At the default loopback sandbox origin on 5196, the link opens registered recovery on 5173 without transferring form data. Recovery checks the mode again before sending. A change clears the form. Disabled, unavailable or unknown modes prevent sending and offer a retry. See [local configuration](LOCAL_DEV_DOCKER.md#registered-email-recovery-on-windows).


## 2026-12-27 · Registered email delivery

Notifications has one activity email checkbox scoped to the current account. Read the server preference after sign-in and store only the returned boolean in the user-scoped query cache. Disable the checkbox while saving and report errors. Signing in after registration in email mode lets the user enter the code already sent or request a replacement. Security messages are independent of this checkbox.

**BalanceHub: Collaborative Expense Management System**

## 2026-12-26 · Account recovery development branch

The recovery link is visible on login. The backend requires an enabled delivery profile. An unverified session with verificationRequired sees the account page in place of financial routes, including on direct navigation. Users enter the latest code manually. Verification refreshes the profile. Reset returns to sign-in without granting a session. Keep codes out of URLs and web storage.

The v4 service worker includes /budget in the public offline shell route list. No personal report or API response is cached. Disputed rejections display as Disputed in the history list and detail view.

The authenticated Budget route presents tracked spend, projected daily budget, allowance and pending payments. It includes category limits, low-funds settings, scheduled review, group invitations and month/date/category reporting. CSV exports only filtered rows. The expense picker supports group selection and percentage previews. The dashboard retains compact receipt actions. Dispute reasons and optional references belong on payment detail and entry screens.

Use the official title for document and install metadata and BalanceHub for compact branding. Label manually tracked amounts and distinguish projections. Prioritize funds, monthly spending, daily budget, bilateral obligations, approvals and activity. Add budget navigation only with working data. Preserve accessible responsive layouts and avoid extra decorative cards.

## Implemented through MP-009

The signed-out overview and /guide explain the workflows. The signed-in notification inbox supports persistent read state and links to related records. The in-memory Query client has automatic retries off. The JSON helper handles status errors and cancellation. MP-005 implements registration, separate sign-in, /profile editing and logout. Session restoration and one retry after a 401 use an in-memory refresh promise. Web Locks serialize cookie operations across supporting tabs. Query data clears on identity change and sign-out. No credentials are persisted by the app. MP-006 provides the signed-in connections list, filters, pagination, exact email invitations, direction-specific actions and pair detail. It refetches every 20 seconds while visible. Removal requires confirmation. Pair detail displays the signed-in balance, pending amounts and shared activity. MP-012 adds installation and offline safeguards. The route table below describes the target product.

MP-007 adds /expenses, /expenses/new and /expenses/:id. Select accepted friends, include yourself optionally, check an exact or equal split and review before sending. Dates default to Asia/Kolkata. A reviewed intent has a fresh UUID, retained in memory across token refresh or retry after an ambiguous response. Retry on the same page. Leaving or reloading discards the draft, so check history before starting again. Payers see the full split and recipients see their own amount. MP-008 adds confirmed recipient approval and rejection and payer cancellation in expense detail. Rejection reasons are optional and private to the payer notification. The interface keeps an uncertain decision key for retry on the same screen and refreshes affected queries after success or conflict. Dashboard, recent pairs, pending shares, unread count and /activity use signed-in data. Share events link to pair history. Full notification management remains MP-011.

MP-009 adds /settlements with status filtering, pair-specific history and decision links from activity. Open an indebted connection to record an already completed external payment. The form subtracts pending same-direction reservations, shows the limit and asks for review. The backend rechecks eligibility. Only the receiver can confirm or reject. Only the sender can cancel. A balance conflict leaves the record pending. Retry uncertain requests on the same page. After a reload check payment history before resubmitting. Never enter bank credentials, PINs or private payment details.

## Product design

Simple professional interface for everyday use, not an imitation of another app. Neutral charcoal/slate on off-white, a restrained deep teal primary accent, accessible green/red accompanied by words (never color only), readable typography and consistent spacing. Light theme first; optional dark theme after MVP. Default INR and display dates in Asia/Kolkata, render timestamps according to user locale. Do not use decorative text or fabricated metrics. Target 320px and up, desktop uses sidebar with responsive content and mobile uses bottom navigation.

Routes:
| Route | Screen | Essential behavior |
|---|---|---|
| /register, /login | Auth | email/name/password, field errors, submit state, no credentials persisted. |
| / | Dashboard | Total receivable, payable, net, pending amounts separately, recent connections, recent activity, notification badge, add expense CTA. |
| /connections | Connections | accepted/pending/rejected/removed tabs, exact email invite, direction and decisions. Show settled, owes you, you owe. |
| /connections/:id | Pair detail | Identity, current net, both-direction timeline, pending approvals, settle button only when I owe. |
| /expenses/new | Add expense | description/category/date/total; select accepted friends; toggle self; equal/custom exact; live preview; confirm summary. |
| /expenses/:id | Expense details | Payer sees all shares; other participant sees own share only; approve/reject/withdraw/dispute/reversal controls by status and actor. |
| /settlements/new?connectionId=... | Record settlement | External payment declaration, method, limit, note, confirm review; clear that app moves no money. |
| /settlements/:id | Settlement details | Receiver confirm/reject, sender cancel; conflict handling if current balance changed. |
| /activity | History | Filter, pagination, empty/error/retry, accessible timestamps, status and amounts. |
| /notifications | Notifications | New/read distinction, mark single/all, navigate authorized resource. |
| /profile | Profile | display name, logout and install help. |
| /groups, /groups/:id | Later | Groups/relevant expenses and invites, no visibility leakage. |

## Example dashboard

Daksh: receivable Rs 400, payable Rs 50, net +Rs 350, Friend A: You owe Rs 50; Friend B-E: Owes you Rs 100 each. Only approved data contributes. If new user with zero data: "Add a connection to start tracking shared expenses" and action; no fake mock debts. Show pending shares/settlements separately and accessible action labels.
 
## Client architecture

```text
frontend/src/
  app/             # router, provider, global styles
  api/             # typed client, error parser, refresh queue, money serialization
  components/      # Button, Input, Modal, CurrencyAmount, StatusBadge, EmptyState
  features/
    auth/
    dashboard/
    connections/
    expenses/
    settlements/
    disputes/
    notifications/
    activity/
    profile/
  hooks/
  lib/             # exact money util, date util, validation
  types/
  test/
frontend/public/   # manifest/icons generated as original generic visuals
frontend/e2e/
```
Use Query keys per feature and user; reset QueryClient/session on logout/identity switch; in-memory access token and single-flight refresh via cookie. Do not store tokens or financial data in localStorage, IndexDB, or service worker cache. Handle 401 one refresh attempt, 403/404 resource access message, 409 show updated state, 429 retry later, 5xx/timeout show retry. Preserve Idempotency-Key across retry of same money intent; do not start new key after ambiguous network result. Form validation server authoritative. Prevent double-click but backend must still be idempotent. No optimistic balance updates. After mutation invalidate expenses, pair, dashboard, settlements, activity and notifications; revalidate on focus and poll the change revision every three seconds while signed in and visible. Existing twenty-second view refreshes remain a fallback.

Currency text input accept non-negative rupee decimal with at most 2 digits after decimal; parse string to bigint paise (no Number multiply), validate range, serialize .toString(). Signed display exact (Intl parts or validated bigint formatting + 2-digit fractional paise); split preview mirrors server sort and rounding. Use accessible +/− and status words, not color only.

## PWA

- Web app manifest name BalanceHub, short_name BalanceHub, display standalone, start_url /, icons 192x192 and 512x512 plus maskable icon, appropriate theme/background. Original icon; no third-party proprietary branding.
- Service worker only caches versioned static app shell/icon assets. Explicit network-only API/auth paths including refresh; no private HTTP cache. Show offline screen/banner; disable financial writes when offline; do not queue automatic debt changes; online reload fetches actual state.
- HTTPS production, localhost dev, responsive design. Provide install education only where supported; do not promise identical support across Android, iOS and desktop. Test installed navigation, offline, service-worker update and logout.
- In-app notifications MVP, no FCM required; push later with explicit opt-in, minimal lock-screen message and user preferences. In-app polling remains fallback.

## UX quality

Labels for each field, keyboard navigation, focus trap/restoration in modal, aria-live for errors/submission, semantic landmarks, visible focus, sufficient contrast and readable 16px body; touch targets ~44px. Confirmation review for financial writes; buttons disable in progress but show states. Loading skeletons, empty states, pagination, no untrusted raw HTML. Test 320/375/768/1440 widths and keyboard navigation. Keep design original and simple.

## Wallet and shared balances

The authenticated overview shows private available cash, income and expenditure with Cash In, Cash Out, Personal expense and a one-time initial balance link. /wallet shows newest entries first with Older entries and links to source records. /wallet/:kind uses the manual API kind, validates rupees as bigint paise and reviews before saving. Preserve the same key and body for uncertain retries while the form remains open.

Shared bill wallet tracking starts unchecked. Settlement debits and receipt credits start checked. Review the full debit or receipt before submitting. A confirmed settlement offers a private recording action until recorded. Show Net shared balance including zero with shared receivables and payables in a separate section. Refresh the overview and history after writes.

## MP-010 approved share controls

Expense details show pair-specific dispute and correction history, with the reason and author. Report a problem starts a dispute or full reversal request. Review before sending. The proposer cannot accept their own dismissal or reversal. Reversed shares retain read-only history. Preserve the command key for ambiguous retries and refresh affected views after decisions.

## MP-011 inbox and settlement review

The navigation badge checks for incoming changes every three seconds while visible. Notifications supports unread filtering, read-one, read-all and older pages. Open a message to navigate to the connection, expense or payment. The existing pending section includes five incoming payments per page, with sender, amount, date, wallet choice and Approve or Reject. Review the decision before saving. Only the receiver gets these actions.

## MP-012 implementation

The root manifest specifies standalone display and original 192 and 512 pixel icons, with a separate maskable icon and Apple touch icon. Pwa.tsx consumes a browser-provided install prompt once, gives platform-specific profile help and registers /sw.js in secure contexts. Mobile layouts respect safe areas. Skip to content, visible keyboard focus and large tap targets support keyboard and touch use.

The worker caches only the eight named public files in balancehub-shell-v4. Navigation requests for known app paths go to the network first. Network failure opens a static recovery screen with no session data. Try again and the online event probe HEAD / without credentials before reloading the original URL. Existing tabs keep in-memory drafts mounted under an inert, disabled fieldset and show a warning. Going online invalidates queries or restores the session. Offline writes are never queued.
