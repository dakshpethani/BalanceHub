import * as React from "react";
import { ArrowRight, Wallet, UsersRound, HandCoins } from "lucide-react";

export const projectTitle =
  "BalanceHub: Collaborative Expense Management System";
export const policies = {
  "/privacy": "Privacy Policy",
  "/terms": "Terms of Service",
};
export type PublicPath = "/" | keyof typeof policies;
export function publicTitle(path: PublicPath) {
  return path === "/" ? projectTitle : policies[path] + " · BalanceHub";
}

function Support() {
  return (
    <a href="mailto:cloudops.system@gmail.com">
      BalanceHub Support <span>cloudops.system@gmail.com</span>
    </a>
  );
}

function Landing() {
  return (
    <>
      <section className="intro">
        <div>
          <h1>{projectTitle}</h1>
          <p className="headline">
            Track your spending.
            <br />
            <em>Split the shared costs.</em>
          </p>
          <p>
            Plan your month, share a bill with friends and see who owes whom.
            Keep personal expenses and shared balances in one place.
          </p>
          <div className="public-actions">
            <a className="action" href="/register">
              Register <ArrowRight size={18} />
            </a>
            <a href="/guide">How it works</a>
          </div>
        </div>
        <img src="/wallet.svg" alt="" width="400" height="340" />
      </section>
      <section className="public-features" aria-label="What you can do">
        <article>
          <Wallet />
          <h2>Plan your month</h2>
          <p>
            Record your monthly allowance, cash-in and personal expenses in
            rupees. Set a budget and track how much you have left.
          </p>
        </article>
        <article>
          <UsersRound />
          <h2>
            <a href="/expenses/new">Split an expense</a>
          </h2>
          <p>
            Once a friend accepts your invitation, either of you can share a
            bill. Split costs one-to-one or with a group. Each person approves
            their own share.
          </p>
        </article>
        <article>
          <HandCoins />
          <h2>Settle up together</h2>
          <p>
            See what you owe and what others owe you. Record a payment manually
            after paying elsewhere. The receiver must confirm it before the
            balance changes.
          </p>
        </article>
      </section>
      <section className="public-info">
        <h2>Records and reminders</h2>
        <p>
          BalanceHub records financial activity. It never holds, processes or
          transfers money. Notifications and payment reminders help you follow
          up on pending records.
        </p>
        <p>
          Only the authorized BalanceHub sender uses the Gmail API to deliver
          transactional email, including account security messages and optional
          activity updates. You do not give us access to your inbox.
        </p>
        <a href="/privacy">Read the Privacy Policy</a>
      </section>
    </>
  );
}

function Privacy() {
  return (
    <>
      <p>
        This policy explains how BalanceHub handles information when you track
        personal spending and share expenses.
      </p>
      <h2>Information we collect and why</h2>
      <p>
        We use your display name, email address, account status and email
        verification status to identify your account, manage invitations and
        deliver messages. We store a password hash, session records, hashed
        refresh tokens and hashed verification and recovery codes. We use
        network addresses and account identifiers to limit abusive requests.
        Security and audit records help us investigate account changes.
      </p>
      <p>
        We store the information you enter about allowances, cash-in, expenses,
        budgets, connections, group splits, notes, amounts, dates, payment
        method labels and settlement decisions. We use it to calculate balances,
        keep a shared history and provide notifications and reminders. Do not
        enter banking passwords, card details or payment PINs.
      </p>
      <h2>Who can see your records</h2>
      <p>
        Your personal wallet and budget are private to your account. People
        involved in an invitation or shared transaction see relevant names,
        expense details, shares and decisions according to their role. A
        connection does not give someone access to your entire account. Service
        operators and hosting providers may process information needed to run
        and support BalanceHub.
      </p>
      <h2>Google Gmail API and OAuth</h2>
      <p>
        Only the authorized system sender grants Google OAuth permission.
        BalanceHub uses the <code>gmail.send</code> scope to send verification
        codes, password recovery messages, password-change notices and optional
        activity emails. We send Google the sender, recipient address, subject
        and message content, including a one-time code when required. Google
        processes this information to deliver the message.
      </p>
      <p>
        Registered users do not authorize their own Gmail accounts. BalanceHub
        does not read your inbox, contacts or mail history. The sender’s
        authorization is used only for these transactional messages. You can
        turn off activity email in Notifications. Account security messages are
        separate.
      </p>
      <p>
        BalanceHub’s use and transfer of information received from Google APIs
        will adhere to the{" "}
        <a href="https://developers.google.com/terms/api-services-user-data-policy">
          Google API Services User Data Policy
        </a>
        , including the Limited Use requirements where applicable. We do not use
        Google API data for advertising or sell it.
      </p>
      <h2>Storage and security</h2>
      <p>
        BalanceHub stores application records in PostgreSQL. Passwords are
        hashed with bcrypt. The server checks authentication and access to
        individual records. A browser cookie marked HttpOnly supports session
        renewal. The installed app caches public offline assets. Its service
        worker does not cache financial API responses.
      </p>
      <h2>Retention and privacy requests</h2>
      <p>
        Account codes expire after 15 minutes and are single-use. Background
        cleanup removes expired authentication records and account delivery jobs
        older than a day. Expiration does not erase messages already in your
        mailbox. Account, financial and audit records have no automatic
        account-wide deletion deadline. Posted entries are preserved, with
        corrections recorded separately.
      </p>
      <p>
        To request access, correction or deletion, email <Support /> from your
        registered address. Describe the request without sending a password or
        code. We may need to verify your identity. There is no self-service
        account deletion tool. We review requests individually because shared
        history, audit records and backups can limit what can be removed.
      </p>
    </>
  );
}

function Terms() {
  return (
    <>
      <p>
        BalanceHub helps people record personal spending, divide shared expenses
        and track repayments. Use the service only for records you are
        authorized to create or review.
      </p>
      <h2>Your account</h2>
      <p>
        Use an email address you control. Keep passwords and one-time codes
        private. Check the identity of people you connect with and tell
        BalanceHub Support if you suspect unauthorized access.
      </p>
      <h2>Sharing expenses</h2>
      <p>
        Enter accurate amounts and review a share before approving it. An
        invitation or pending expense does not create an approved balance.
        Discuss disputed amounts with the other participants. Posted records
        remain in the history.
      </p>
      <h2>Payments happen outside BalanceHub</h2>
      <p>
        BalanceHub does not hold, process, verify or transfer money. A
        settlement records a payment made independently. The receiver should
        confirm only after receiving it. A reminder does not initiate payment.
      </p>
      <h2>Acceptable use</h2>
      <p>
        Do not access another person’s account, impersonate others, submit
        fraudulent records, send unwanted requests, bypass security controls or
        interfere with the service.
      </p>
      <h2>Limits and support</h2>
      <p>
        Balances depend on the information participants provide. Messages may be
        delayed and access may be interrupted. Check records with the people
        involved before relying on them. For questions or to report misuse,
        contact <Support />.
      </p>
    </>
  );
}

export function PublicPage({
  path,
  install,
}: {
  path: PublicPath;
  install?: React.ReactNode;
}) {
  return (
    <div className="public-site">
      <a href="#content" className="skip-link">
        Skip to content
      </a>
      <div className="public-bar" role="banner">
        <a href="/" className="brand">
          <img src="/icon-192.png" alt="" width="38" height="38" />
          BalanceHub
        </a>
        <div
          className="public-links"
          role="navigation"
          aria-label="Public pages"
        >
          <a href="/privacy">Privacy Policy</a>
          <a href="/terms">Terms of Service</a>
          <a className="login-link" href="/login">
            Sign in
          </a>
        </div>
      </div>
      <main id="content" tabIndex={-1}>
        {path === "/" ? (
          <Landing />
        ) : (
          <article className="policy">
            <a href="/">← BalanceHub home</a>
            <h1>{policies[path]}</h1>
            {path === "/privacy" ? <Privacy /> : <Terms />}
          </article>
        )}
      </main>
      <footer>
        <Support />
        <div>
          <a href="/privacy">Privacy Policy</a>
          <a href="/terms">Terms of Service</a>
          {install}
        </div>
      </footer>
    </div>
  );
}
