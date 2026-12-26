import { useState } from "react";
import {
  Link,
  useNavigate,
  useParams,
  useSearchParams,
} from "react-router-dom";
import {
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { SettlementWallet } from "../Wallet";
import { Reminder } from "../Planning";
import { authorized } from "../api/session";
import { ApiError } from "../api/client";
import { paise, rupees } from "../expenses/money";
import "../expenses/expenses.css";

const methods = {
  UPI: "UPI",
  CASH: "Cash",
  BANK_TRANSFER: "Bank transfer",
  OTHER: "Other",
};
const states = {
  PENDING: "Pending confirmation",
  CONFIRMED: "Confirmed",
  CANCELLED: "Cancelled",
  REJECTED: "Rejected",
};
type Person = { id: string; displayName: string };
type Payment = {
  id: string;
  connectionId: string;
  sender: Person;
  receiver: Person;
  amountPaise: string;
  method: keyof typeof methods;
  note?: string;
  reference?: string;
  decisionReason?: string;
  disputed?: boolean;
  createdAt: string;
  decidedAt?: string;
  status: keyof typeof states;
};
type Page = { items: Payment[]; nextCursor: string | null };
type Intent = {
  key: string;
  path: `/settlements${string}`;
  body?: object;
  action: "record" | "confirm" | "reject" | "dispute" | "cancel";
};
const date = (iso: string) =>
  new Date(iso).toLocaleString("en-IN", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Asia/Kolkata",
  });

function usePayment(userId: string, stay = false) {
  const cache = useQueryClient();
  const navigate = useNavigate();
  const [intent, setIntent] = useState<Intent>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [uncertain, setUncertain] = useState(false);
  function review(next?: Omit<Intent, "key">) {
    setIntent(next ? { ...next, key: crypto.randomUUID() } : undefined);
    setError("");
  }
  async function submit() {
    if (!intent || busy) return;
    if (!navigator.onLine) {
      setError("Reconnect to continue.");
      return;
    }
    setBusy(true);
    setError("");
    const invalidate = () =>
      Promise.all(
        [
          "settlements",
          "balance",
          "dashboard",
          "wallet",
          "activity",
          "notifications",
          "connections",
        ].map((key) => cache.invalidateQueries({ queryKey: [key, userId] })),
      );
    try {
      const saved = await authorized<Payment>(
        intent.path,
        "POST",
        intent.body,
        intent.key,
      );
      cache.setQueryData(["settlements", userId, "detail", saved.id], saved);
      await invalidate();
      if (!stay) navigate("/settlements/" + saved.id, { replace: true });
    } catch (e) {
      const unknown =
        !(e instanceof ApiError) || e.status < 400 || e.status >= 500;
      setUncertain(unknown);
      setError(
        unknown
          ? "Result unknown. Retry with the same request."
          : e.code === "INSUFFICIENT_WALLET_BALANCE"
            ? "Insufficient wallet balance. Add funds or edit the payment."
            : e.code === "SETTLEMENT_BALANCE_CHANGED"
              ? "The debt changed. This payment is still pending. Reject it or ask the sender to cancel it."
              : e.code === "INSUFFICIENT_BALANCE"
                ? "The amount exceeds the remaining debt. Review the current limit."
                : e.message,
      );
      if (!unknown && e.status === 409) {
        setIntent(undefined);
        await invalidate();
      }
    } finally {
      setBusy(false);
    }
  }
  return { review, intent, busy, error, uncertain, submit };
}

function ApprovalRow({
  payment,
  userId,
}: {
  payment: Payment;
  userId: string;
}) {
  const flow = usePayment(userId, true);
  const [useWallet, setWallet] = useState(true);
  const choose = (action: "confirm" | "reject") =>
    flow.review({
      action,
      path: `/settlements/${payment.id}/${action}`,
      body: action === "confirm" ? { useWallet } : undefined,
    });
  return (
    <li className="entry">
      <div>
        <Link to={"/settlements/" + payment.id}>
          {payment.sender.displayName} · {rupees(BigInt(payment.amountPaise))}
        </Link>
        <time dateTime={payment.createdAt}>{date(payment.createdAt)}</time>
      </div>
      {flow.intent ? (
        <div>
          <p>
            {flow.intent.action === "confirm"
              ? "Confirm you received this payment outside BalanceHub." +
                (useWallet ? " Your wallet will be credited." : "")
              : "Reject this record? Debt and cash stay unchanged."}
          </p>
          <Confirm flow={flow} />
        </div>
      ) : (
        <div>
          {flow.error && <p role="alert">{flow.error}</p>}
          <div className="flex gap-4">
            <button onClick={() => choose("confirm")}>Approve</button>
            <button onClick={() => choose("reject")}>Reject</button>
          </div>
          <label className="text-sm">
            <input
              type="checkbox"
              checked={useWallet}
              onChange={(e) => setWallet(e.target.checked)}
            />{" "}
            Add receipt to wallet
          </label>
        </div>
      )}
    </li>
  );
}

export function PendingPayments({ userId }: { userId: string }) {
  const list = useInfiniteQuery({
    queryKey: ["settlements", userId, "approvals"],
    initialPageParam: "",
    queryFn: ({ pageParam }) =>
      authorized<Page>(
        `/settlements?status=PENDING&incomingOnly=true&limit=5${pageParam ? "&cursor=" + encodeURIComponent(pageParam) : ""}`,
      ),
    getNextPageParam: (last) => last.nextCursor,
  });
  if (list.isError)
    return (
      <button onClick={() => list.refetch()}>Retry incoming payments</button>
    );
  if (!list.data) return <p>Checking incoming payments…</p>;
  const items = list.data.pages.flatMap((p) => p.items);
  if (!items.length) return null;
  return (
    <>
      <ul aria-label="Incoming payments">
        {items.map((payment) => (
          <ApprovalRow payment={payment} userId={userId} key={payment.id} />
        ))}
      </ul>
      {list.hasNextPage && (
        <button disabled={list.isFetching} onClick={() => list.fetchNextPage()}>
          More payments
        </button>
      )}
    </>
  );
}

function Confirm({ flow }: { flow: ReturnType<typeof usePayment> }) {
  if (!flow.intent) return null;
  const labels = {
    record: "Record payment",
    confirm: "Confirm receipt",
    cancel: "Cancel record",
    reject: "Reject record",
    dispute: "Dispute payment",
  };
  return (
    <div className="decision">
      {flow.error && <p role="alert">{flow.error}</p>}
      <div className="flex flex-wrap gap-2 mt-4">
        <button
          type="button"
          className="action"
          disabled={flow.busy}
          onClick={flow.submit}
        >
          {flow.busy
            ? "Saving…"
            : flow.uncertain
              ? "Retry request"
              : labels[flow.intent.action]}
        </button>
        <button
          type="button"
          disabled={flow.busy || flow.uncertain}
          onClick={() => flow.review()}
        >
          Go back
        </button>
      </div>
    </div>
  );
}

async function paymentLimit(pair: string, userId: string) {
  const connection = await authorized<{ otherUser: Person; status: string }>(
    `/connections/${pair}`,
  );
  const balance = await authorized<{ payablePaise: string }>(
    `/connections/${pair}/balance`,
  );
  let reserved = 0n;
  let cursor: string | null = null;
  do {
    const params = new URLSearchParams({
      status: "PENDING",
      connectionId: pair,
      limit: "100",
    });
    if (cursor) params.set("cursor", cursor);
    const page: Page = await authorized<Page>(`/settlements?${params}`);
    for (const p of page.items)
      if (p.sender.id === userId) reserved += BigInt(p.amountPaise);
    cursor = page.nextCursor;
  } while (cursor);
  const remaining = BigInt(balance.payablePaise) - reserved;
  return {
    peer: connection.otherUser.displayName,
    reserved,
    limit: connection.status === "ACCEPTED" && remaining > 0n ? remaining : 0n,
  };
}

function RecordPayment({ pair, userId }: { pair: string; userId: string }) {
  const [input, setInput] = useState("");
  const [method, setMethod] = useState<keyof typeof methods>("UPI");
  const [note, setNote] = useState("");
  const [reference, setReference] = useState("");
  const flow = usePayment(userId);
  const [useWallet, setWallet] = useState(true);
  const query = useQuery({
    queryKey: ["settlements", userId, "limit", pair],
    queryFn: () => paymentLimit(pair, userId),
    refetchInterval: 20000,
  });
  if (!query.data)
    return query.error ? (
      <button onClick={() => query.refetch()}>
        Connection unavailable. Retry
      </button>
    ) : (
      <p>Checking balance…</p>
    );
  const { peer, limit, reserved } = query.data;
  const amount = paise(input);
  const valid = amount !== null && amount <= limit && !query.isError;
  return (
    <section className="panel">
      <h2>{flow.intent ? "Review payment" : "Record a payment to " + peer}</h2>
      <p>
        Only record money you already paid outside BalanceHub. No money is
        transferred here.
      </p>
      {flow.intent ? (
        <>
          <h3>
            {rupees(amount!)} paid to {peer} by {methods[method]}
          </h3>
          {note.trim() && <p>{note.trim()}</p>}
          {reference && <p>Reference: {reference}</p>}
          {useWallet && (
            <p>
              Your wallet will be debited now. Rejection or cancellation will
              not restore cash.
            </p>
          )}
          <p>
            Your shared balance will change only after {peer} confirms receipt.
            BalanceHub cannot verify bank transactions.
          </p>
          <Confirm flow={flow} />
        </>
      ) : (
        <>
          <p>
            Available to record: <strong>{rupees(limit)}</strong>
          </p>
          {reserved > 0n && (
            <p>{rupees(reserved)} already pending confirmation.</p>
          )}
          {flow.error && <p role="alert">{flow.error}</p>}
          {limit === 0n ? (
            <Link to={"/connections/" + pair}>
              No unreserved debt. Back to connection
            </Link>
          ) : (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (valid)
                  flow.review({
                    action: "record",
                    path: "/settlements",
                    body: {
                      connectionId: pair,
                      useWallet,
                      amountPaise: String(amount),
                      currency: "INR",
                      method,
                      ...(note.trim() ? { note: note.trim() } : {}),
                      ...(reference ? { reference } : {}),
                    },
                  });
              }}
            >
              <div>
                <label>
                  Amount paid (₹)
                  <input
                    required
                    inputMode="decimal"
                    maxLength={10}
                    placeholder="0.00"
                    value={input}
                    onChange={(e) => setInput(e.target.value)}
                  />
                </label>
                {input && !valid && (
                  <p role="alert">
                    Enter a positive amount within the limit, up to ₹10,00,000
                    with at most two decimal places.
                  </p>
                )}
                <label>
                  Payment method
                  <select
                    value={method}
                    onChange={(e) =>
                      setMethod(e.target.value as keyof typeof methods)
                    }
                  >
                    {Object.entries(methods).map(([code, label]) => (
                      <option key={code} value={code}>
                        {label}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Payment reference (optional)
                  <input
                    maxLength={64}
                    pattern="[A-Za-z0-9._\/\-]+"
                    value={reference}
                    onChange={(e) => setReference(e.target.value)}
                  />
                </label>
                <label>
                  Note shared with recipient (optional)
                  <input
                    maxLength={250}
                    value={note}
                    onChange={(e) => setNote(e.target.value)}
                  />
                </label>
                <p>
                  Leave out PINs, account numbers and private payment details.
                </p>
                <label>
                  <input
                    type="checkbox"
                    checked={useWallet}
                    onChange={(e) => setWallet(e.target.checked)}
                  />{" "}
                  Deduct this payment from my wallet now
                </label>
                <button className="action" disabled={!valid}>
                  Review payment
                </button>
              </div>
            </form>
          )}
        </>
      )}
    </section>
  );
}

function Detail({ id, userId }: { id: string; userId: string }) {
  const flow = usePayment(userId);
  const [useWallet, setWallet] = useState(true);
  const [reason, setReason] = useState("");
  const query = useQuery({
    queryKey: ["settlements", userId, "detail", id],
    queryFn: () =>
      authorized<Payment>(`/settlements/${encodeURIComponent(id)}`),
    refetchInterval: 20000,
  });
  if (query.error)
    return (
      <button onClick={() => query.refetch()}>
        {query.error.message} Retry
      </button>
    );
  if (!query.data) return <p>Loading payment…</p>;
  const p = query.data;
  const sent = p.sender.id === userId;
  const amount = rupees(BigInt(p.amountPaise));
  const choose = (action: "cancel" | "reject" | "dispute" | "confirm") =>
    flow.review({
      action,
      path: `/settlements/${p.id}/${action}`,
      body:
        action === "confirm"
          ? { useWallet }
          : (action === "reject" || action === "dispute") && reason.trim()
            ? { reason: reason.trim() }
            : undefined,
    });
  return (
    <section className="panel">
      <h2>
        {amount} · {p.disputed ? "Disputed" : states[p.status]}
      </h2>
      <p>
        {sent
          ? "You recorded a payment to " + p.receiver.displayName
          : p.sender.displayName + " recorded a payment to you"}
      </p>
      <p>
        {methods[p.method]} · {date(p.createdAt)}
      </p>
      {p.status === "CONFIRMED" && (
        <SettlementWallet
          userId={userId}
          id={p.id}
          amount={amount}
          sent={sent}
        />
      )}
      {p.note && <p>Note: {p.note}</p>}
      {p.reference && <p>Reference: {p.reference}</p>}
      {p.decisionReason && (
        <p>
          {p.disputed ? "Disputed" : "Rejected"}: {p.decisionReason}
        </p>
      )}
      {p.decidedAt && <p>Decision recorded {date(p.decidedAt)}</p>}
      {p.status === "PENDING" && (
        <>
          <p>
            No money moves through BalanceHub. Only confirmed payments change
            shared balances.
          </p>
          {flow.intent ? (
            <>
              <h3>
                {flow.intent.action === "confirm"
                  ? "Did you receive " +
                    amount +
                    " outside BalanceHub?" +
                    (useWallet ? " This will credit your wallet." : "")
                  : flow.intent.action === "cancel"
                    ? "Cancel this pending payment record?"
                    : flow.intent.action === "dispute"
                      ? "Dispute and reject this record? The debt stays open."
                      : "Reject this payment record?"}
              </h3>
              {(flow.intent.action === "reject" ||
                flow.intent.action === "dispute") &&
                reason.trim() && <p>{reason.trim()}</p>}
              <Confirm flow={flow} />
            </>
          ) : (
            <>
              {flow.error && <p role="alert">{flow.error}</p>}
              {!sent && (
                <label>
                  <input
                    type="checkbox"
                    checked={useWallet}
                    onChange={(e) => setWallet(e.target.checked)}
                  />{" "}
                  Add receipt to my wallet on confirmation
                </label>
              )}
              <div className="decision flex flex-wrap gap-3">
                {sent ? (
                  <>
                    <Reminder id={p.id} userId={userId} />
                    <button onClick={() => choose("cancel")}>
                      Cancel payment
                    </button>
                  </>
                ) : (
                  <>
                    <button
                      className="action"
                      onClick={() => choose("confirm")}
                    >
                      I received this payment
                    </button>
                    <button
                      disabled={!reason.trim()}
                      onClick={() => choose("dispute")}
                    >
                      Dispute with reason
                    </button>
                    <button onClick={() => choose("reject")}>
                      Reject payment
                    </button>
                    <label>
                      Reason for rejection (optional, shared with sender)
                      <input
                        maxLength={200}
                        value={reason}
                        onChange={(e) => setReason(e.target.value)}
                      />
                    </label>
                  </>
                )}
              </div>
            </>
          )}
        </>
      )}
      <Link to={"/connections/" + p.connectionId}>View shared balance →</Link>
    </section>
  );
}

function History({ userId, pair }: { userId: string; pair: string }) {
  const [status, setStatus] = useState("");
  const list = useInfiniteQuery({
    queryKey: ["settlements", userId, "history", pair, status],
    initialPageParam: "",
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams();
      if (status) params.set("status", status);
      if (pair) params.set("connectionId", pair);
      if (pageParam) params.set("cursor", pageParam);
      return authorized<Page>(`/settlements?${params}`);
    },
    getNextPageParam: (p) => p.nextCursor,
    refetchInterval: 20000,
  });
  return (
    <>
      <label>
        Show
        <select value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="">All payments</option>
          {Object.entries(states).map(([code, label]) => (
            <option key={code} value={code}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {list.isLoading && <p>Loading payments…</p>}
      {list.isError && (
        <button onClick={() => list.refetch()}>
          Unable to load payments. Retry
        </button>
      )}
      {list.data && !list.data.pages[0]?.items.length && (
        <section className="panel">
          No matching payments. Open a connection where you owe money to record
          a payment.
        </section>
      )}
      {list.data?.pages
        .flatMap((p) => p.items)
        .map((p) => (
          <Link
            className="panel share-line"
            key={p.id}
            to={"/settlements/" + p.id}
          >
            <span>
              {p.sender.id === userId
                ? "To " + p.receiver.displayName
                : "From " + p.sender.displayName}
              <small>
                {p.disputed ? "Disputed" : states[p.status]} ·{" "}
                {date(p.createdAt)}
              </small>
            </span>
            <strong>{rupees(BigInt(p.amountPaise))}</strong>
          </Link>
        ))}
      {list.hasNextPage && (
        <button disabled={list.isFetching} onClick={() => list.fetchNextPage()}>
          Load more
        </button>
      )}
      <Link to="/connections">Open connections →</Link>
    </>
  );
}

export function Settlements({ userId }: { userId: string }) {
  const { id } = useParams();
  const [params] = useSearchParams();
  const pair = params.get("connectionId") ?? "";
  return (
    <div className="expenses">
      {id && <Link to="/settlements">Payment history</Link>}
      {id === "new" ? (
        /^[0-9a-f-]{36}$/i.test(pair) ? (
          <RecordPayment key={pair} pair={pair} userId={userId} />
        ) : (
          <section className="panel">
            <p>Open a connection where you owe money to record a payment.</p>
            <Link to="/connections">Choose a connection →</Link>
          </section>
        )
      ) : id ? (
        <Detail id={id} userId={userId} />
      ) : (
        <History userId={userId} pair={pair} />
      )}
    </div>
  );
}
