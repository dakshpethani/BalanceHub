import { useState, Fragment } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { authorized, type User } from "../api/session";
import { ApiError } from "../api/client";
import { equalSplit, paise, rupees } from "./money";
import "./expenses.css";
import { percentageSplit } from "./percent";
import { usePlanning, GroupEditor } from "../Planning";
import { ShareIssues } from "./ShareIssues";

type Person = Pick<User, "displayName" | "id">;
type Page<T> = { items: T[]; nextCursor: string | null };
type Expense = {
  id: string;
  description: string;
  category: string;
  expenseDate: string;
  paidBy: Person;
  totalPaise?: string;
  shares: { id: string; user: Person; amountPaise: string; status: string }[];
};
type Draft = { body: object; key: string };
const categories = [
  "Food",
  "Groceries",
  "Rent",
  "Utilities",
  "Travel",
  "Entertainment",
  "Other",
];
const today = () =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Kolkata" }).format(
    new Date(),
  );

function Create({ user }: { user: User }) {
  const cache = useQueryClient();
  const navigate = useNavigate();
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState("Food");
  const [date, setDate] = useState(today);
  const [input, setInput] = useState("");
  const [modeName, setMode] = useState("Equal");
  const exact = modeName !== "Equal",
    percent = modeName === "Percent";
  const plans = usePlanning(user.id);
  const [groupId, setGroupId] = useState("");
  const group = plans.data?.groups.find((g) => g.id === groupId && g.owner);
  const [selected, setSelected] = useState<Person[]>([user]);
  const [amounts, setAmounts] = useState<Record<string, string>>({});
  const [draft, setDraft] = useState<Draft>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [uncertain, setUncertain] = useState(false);
  const peers = useInfiniteQuery({
    queryKey: ["connections", user.id, "expense-picker"],
    initialPageParam: "",
    queryFn: ({ pageParam }) =>
      authorized<Page<{ otherUser: Person }>>(
        `/connections?status=ACCEPTED&limit=100${pageParam ? "&cursor=" + encodeURIComponent(pageParam) : ""}`,
      ),
    getNextPageParam: (p) => p.nextCursor,
  });
  const friends =
    peers.data?.pages.flatMap((p) => p.items.map((item) => item.otherUser)) ??
    [];
  const people = [{ id: user.id, displayName: user.displayName }, ...friends];
  const [useWallet, setWallet] = useState(false);
  const total = paise(input);
  const equal = total
    ? equalSplit(
        total,
        selected.map((p) => p.id),
      )
    : null;
  const weights = new Map(
    selected.map((p) => [p.id, paise(amounts[p.id] ?? "") ?? 0n]),
  );
  const percentage = percent && total ? percentageSplit(total, weights) : null;
  const preview = selected.map((p) => ({
    ...p,
    value: percent
      ? percentage?.get(p.id)
      : exact
        ? paise(amounts[p.id] ?? "")
        : equal?.get(p.id),
  }));
  const sum = preview.reduce((s, p) => s + (p.value ?? 0n), 0n);
  const count = selected.filter((p) => p.id !== user.id).length;
  const issue = !total
    ? "Enter a total between ₹0.01 and ₹10,00,000."
    : count === 0
      ? "Select at least one friend."
      : count > 50
        ? "Choose up to 50 friends."
        : preview.some((p) => !p.value)
          ? exact
            ? percent
              ? "Percentages must total 100% and give everyone at least one paisa."
              : "Enter a positive amount for each person."
            : "Each person needs at least one paisa."
          : sum !== total
            ? "Shares must add up to the total."
            : !description.trim()
              ? "Add a description."
              : !date || date > today()
                ? "Choose today or an earlier date."
                : "";
  function review() {
    if (issue || !total) return;
    const split = exact
      ? {
          splitType: percent ? "PERCENT" : "EXACT",
          shares: preview.map((p) => ({
            userId: p.id,
            ...(percent
              ? { basisPoints: String(weights.get(p.id)) }
              : { amountPaise: String(p.value) }),
          })),
        }
      : { splitType: "EQUAL", participantIds: selected.map((p) => p.id) };
    setDraft({
      key: crypto.randomUUID(),
      body: {
        description: description.trim(),
        expenseDate: date,
        category: category.toUpperCase(),
        totalPaise: String(total),
        useWallet,
        currency: "INR",
        ...split,
        ...(groupId ? { groupId } : {}),
      },
    });
    setError("");
  }
  async function submit() {
    if (!draft || busy) return;
    if (!navigator.onLine) {
      setError("Reconnect to submit.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const saved = await authorized<Expense>(
        "/expenses",
        "POST",
        draft.body,
        draft.key,
      );
      void updateViews(cache, user.id);
      navigate("/expenses/" + saved.id, { replace: true });
    } catch (e) {
      const unknown =
        !(e instanceof ApiError) ||
        e.status === 0 ||
        e.status >= 500 ||
        e.status < 400;
      setUncertain(unknown);
      setError(
        unknown
          ? "Submission unconfirmed. Retry here with the same request."
          : e.code === "INSUFFICIENT_WALLET_BALANCE"
            ? "Insufficient wallet balance. Edit the expense or add funds."
            : e.status === 403
              ? "Check that everyone is still connected."
              : e.status === 400
                ? "Check the expense details."
                : e.message,
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        if (!draft) review();
      }}
    >
      {!draft ? (
        <section className="panel">
          <h2>What did you pay for?</h2>
          <label>
            <input
              type="checkbox"
              checked={useWallet}
              onChange={(e) => setWallet(e.target.checked)}
            />{" "}
            Deduct the full bill from my wallet now
          </label>
          <label>
            Description
            <input
              placeholder="Dinner, groceries, rent…"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              maxLength={200}
              required
            />
          </label>
          <div className="grid gap-x-4 sm:grid-cols-2">
            <label>
              Category
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value)}
              >
                {categories.map((c) => (
                  <option key={c}>{c}</option>
                ))}
              </select>
            </label>
            <label>
              Date
              <input
                type="date"
                max={today()}
                min="0001-01-01"
                value={date}
                onChange={(e) => setDate(e.target.value)}
                required
              />
            </label>
          </div>
          <label>
            Total paid (₹)
            <input
              inputMode="decimal"
              placeholder="0.00"
              maxLength={10}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              required
            />
          </label>
          <fieldset>
            <legend>Split with</legend>
            <GroupEditor userId={user.id} friends={friends} />
            {plans.data?.groups.some((g) => g.owner) && (
              <label>
                Expense group
                <select
                  value={groupId}
                  onChange={(e) => {
                    const id = e.target.value;
                    setGroupId(id);
                    const g = plans.data?.groups.find((g) => g.id === id);
                    setSelected([
                      user,
                      ...friends.filter((p) => g?.members.includes(p.id)),
                    ]);
                  }}
                >
                  <option value="">Select individually</option>
                  {plans.data.groups
                    .filter((g) => g.owner)
                    .map((g) => (
                      <option key={g.id} value={g.id}>
                        {g.name}
                      </option>
                    ))}
                </select>
              </label>
            )}
            <div className="split-mode">
              {["Equal", "Exact", "Percent"].map((mode) => (
                <button
                  key={mode}
                  type="button"
                  aria-pressed={modeName === mode}
                  onClick={() => {
                    setMode(mode);
                    setAmounts({});
                  }}
                >
                  {mode}
                </button>
              ))}
            </div>
            {people
              .filter(
                (p) =>
                  !groupId || p.id === user.id || group?.members.includes(p.id),
              )
              .map((p) => {
                const checked = selected.some((s) => s.id === p.id);
                const name =
                  p.id === user.id ? "Include myself" : p.displayName;
                return (
                  <div key={p.id} className="share-line">
                    <label>
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() =>
                          setSelected(
                            checked
                              ? selected.filter((s) => s.id !== p.id)
                              : [...selected, p],
                          )
                        }
                      />
                      {name}
                    </label>
                    {checked &&
                      (exact ? (
                        <input
                          aria-label={
                            (percent ? "Percent for " : "Amount for ") + name
                          }
                          inputMode="decimal"
                          maxLength={10}
                          placeholder={percent ? "0.00%" : "₹0.00"}
                          value={amounts[p.id] ?? ""}
                          onChange={(e) =>
                            setAmounts({ ...amounts, [p.id]: e.target.value })
                          }
                        />
                      ) : (
                        equal && <strong>{rupees(equal.get(p.id)!)}</strong>
                      ))}
                  </div>
                );
              })}
            {peers.isLoading && <p>Loading connections…</p>}
            {peers.isError ? (
              <button type="button" onClick={() => peers.refetch()}>
                Retry connections
              </button>
            ) : (
              peers.data &&
              !friends.length && (
                <Link to="/connections">
                  Add a connection to split expenses
                </Link>
              )
            )}
            {peers.hasNextPage && (
              <button type="button" onClick={() => peers.fetchNextPage()}>
                Show more friends
              </button>
            )}
          </fieldset>
        </section>
      ) : (
        <section className="panel">
          <h2>Review your expense</h2>
          {useWallet && (
            <p>
              Your wallet will be debited immediately, even if shares are
              rejected.
            </p>
          )}
          <p>
            {description} · {category} · {date}
          </p>
          <div className="share-line">
            <strong>Total paid</strong>
            <strong>{rupees(total!)}</strong>
          </div>
          {preview.map((p) => (
            <div key={p.id} className="share-line">
              <span>{p.id === user.id ? "Your share" : p.displayName}</span>
              <strong>{rupees(p.value!)}</strong>
            </div>
          ))}
        </section>
      )}
      <section className="panel summary">
        <h2>{draft ? "Before you send" : "Split summary"}</h2>
        <p aria-live="polite">
          {total && exact && !draft && rupees(sum) + " allocated. "}
          {issue ||
            "Your friends will review their shares. Pending shares don’t change shared balances."}
        </p>
        {error && <p role="alert">{error}</p>}
        {!draft ? (
          <button disabled={!!issue} className="action">
            Review expense
          </button>
        ) : (
          <>
            <button
              className="action"
              type="button"
              disabled={busy}
              onClick={submit}
            >
              {busy
                ? "Sending…"
                : uncertain
                  ? "Retry submission"
                  : "Send for approval"}
            </button>
            <button
              type="button"
              disabled={busy || uncertain}
              onClick={() => {
                setDraft(undefined);
                setError("");
              }}
            >
              Edit expense
            </button>
          </>
        )}
      </section>
    </form>
  );
}

function History({ user }: { user: User }) {
  const [role, setRole] = useState("");
  const list = useInfiniteQuery({
    queryKey: ["expenses", user.id, "history", role],
    initialPageParam: "",
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams();
      if (role) params.set("role", role);
      if (pageParam) params.set("cursor", pageParam);
      return authorized<Page<Expense>>(`/expenses?${params}`);
    },
    getNextPageParam: (p) => p.nextCursor,
    refetchInterval: 20000,
  });
  return (
    <>
      <label>
        Show
        <select value={role} onChange={(e) => setRole(e.target.value)}>
          <option value="">All expenses</option>
          <option value="PAID">Paid by me</option>
          <option value="SHARED">Shared with me</option>
        </select>
      </label>
      {list.isLoading && <p>Loading…</p>}
      {list.isError && (
        <button onClick={() => list.refetch()}>
          Couldn’t load expenses. Retry
        </button>
      )}
      {list.data && !list.data.pages[0]?.items.length && (
        <section className="panel">No expenses here yet.</section>
      )}
      {list.data?.pages
        .flatMap((p) => p.items)
        .map((e) => (
          <Link
            className="panel share-line"
            key={e.id}
            to={"/expenses/" + e.id}
          >
            <span>
              {e.description}
              <small>
                {e.expenseDate} ·{" "}
                {e.totalPaise ? "You paid" : e.paidBy.displayName + " paid"}
              </small>
              {e.shares.some((s) => s.status === "PENDING") && (
                <small>
                  {e.totalPaise ? "Awaiting approval" : "Needs your review"}
                </small>
              )}
            </span>
            <strong>
              {rupees(BigInt(e.totalPaise ?? e.shares[0]!.amountPaise))}
              <small>{e.totalPaise ? "Total" : "Your share"}</small>
            </strong>
          </Link>
        ))}
      {list.hasNextPage && (
        <button onClick={() => list.fetchNextPage()}>Load more</button>
      )}
    </>
  );
}

function updateViews(cache: ReturnType<typeof useQueryClient>, userId: string) {
  return Promise.all(
    [
      "expenses",
      "balance",
      "activity",
      "dashboard",
      "wallet",
      "connections",
      "notifications",
    ].map((name) => cache.invalidateQueries({ queryKey: [name, userId] })),
  );
}

function Decision({
  expense,
  share,
  user,
}: {
  expense: Expense;
  share: Expense["shares"][number];
  user: User;
}) {
  const cache = useQueryClient();
  const [intent, setIntent] = useState<{
    action: "approve" | "reject" | "cancel";
    key: string;
  }>();
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [uncertain, setUncertain] = useState(false);
  const [error, setError] = useState("");
  const payer = user.id === expense.paidBy.id;
  const amount = rupees(BigInt(share.amountPaise));
  const other = payer ? share.user.displayName : expense.paidBy.displayName;
  async function confirm() {
    if (!intent || busy) return;
    if (!navigator.onLine) {
      setError("Reconnect before confirming.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await authorized(
        `/expenses/${expense.id}/shares/${share.id}/${intent.action}`,
        "POST",
        intent.action === "reject" && reason.trim()
          ? { reason: reason.trim() }
          : undefined,
        intent.key,
      );
      await updateViews(cache, user.id);
    } catch (e) {
      const unknown =
        !(e instanceof ApiError) ||
        e.status === 0 ||
        e.status >= 500 ||
        e.status < 400;
      setUncertain(unknown);
      setError(
        unknown ? "Result unknown. Retry this same decision." : e.message,
      );
      if (e instanceof ApiError && e.status === 409)
        await updateViews(cache, user.id);
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="decision flex gap-2 flex-wrap">
      {intent ? (
        <div className="w-full">
          <p>
            {intent.action === "approve"
              ? "Approve " +
                amount +
                " owed to " +
                other +
                "? This changes your balance."
              : (payer ? "Cancel" : "Reject") +
                " the " +
                amount +
                " share with " +
                other +
                "? No balance will be posted."}
          </p>
          {intent.action === "reject" && (
            <label>
              Reason (optional, shared with payer)
              <input
                value={reason}
                maxLength={200}
                disabled={busy || uncertain}
                onChange={(e) => setReason(e.target.value)}
              />
            </label>
          )}
          {error && <p role="alert">{error}</p>}
          <div className="flex flex-wrap gap-2 mt-3">
            <button className="action" disabled={busy} onClick={confirm}>
              {busy
                ? "Saving…"
                : uncertain
                  ? "Retry decision"
                  : {
                      approve: "Confirm approval",
                      reject: "Confirm rejection",
                      cancel: "Confirm cancellation",
                    }[intent.action]}
            </button>
            <button
              disabled={busy || uncertain}
              onClick={() => {
                setIntent(undefined);
                setError("");
                setReason("");
              }}
            >
              Go back
            </button>
          </div>
        </div>
      ) : payer ? (
        <button
          onClick={() =>
            setIntent({ action: "cancel", key: crypto.randomUUID() })
          }
        >
          Cancel share
        </button>
      ) : (
        share.user.id === user.id && (
          <>
            <button
              className="action"
              onClick={() =>
                setIntent({ action: "approve", key: crypto.randomUUID() })
              }
            >
              Approve
            </button>
            <button
              onClick={() =>
                setIntent({ action: "reject", key: crypto.randomUUID() })
              }
            >
              Reject
            </button>
          </>
        )
      )}
    </div>
  );
}

function Detail({ id, user }: { id: string; user: User }) {
  const query = useQuery({
    queryKey: ["expenses", user.id, id],
    refetchInterval: 20000,
    queryFn: () => authorized<Expense>(`/expenses/${encodeURIComponent(id)}`),
  });
  if (query.isError)
    return (
      <button onClick={() => query.refetch()}>
        {query.error.message} Retry
      </button>
    );
  if (!query.data) return <p>Loading…</p>;
  const e = query.data;
  return (
    <section className="panel">
      <h2>{e.description}</h2>
      <p>
        {e.category} · {e.expenseDate}
      </p>
      <p>
        {e.totalPaise
          ? "You paid " + rupees(BigInt(e.totalPaise))
          : "Paid by " + e.paidBy.displayName}
      </p>
      {e.shares.map((s) => (
        <Fragment key={s.id}>
          <div className="share-line">
            <span>
              {s.user.id === user.id ? "Your share" : s.user.displayName}
              <small>
                {s.status === "SELF"
                  ? "Self share"
                  : s.status === "PENDING"
                    ? "Pending approval"
                    : s.status}
              </small>
            </span>
            <strong>{rupees(BigInt(s.amountPaise))}</strong>
          </div>
          {s.status === "PENDING" && (
            <Decision expense={e} share={s} user={user} />
          )}
          {["APPROVED", "REVERSED"].includes(s.status) && (
            <ShareIssues
              share={s}
              userId={user.id}
              peer={
                s.user.id === user.id
                  ? e.paidBy.displayName
                  : s.user.displayName
              }
            />
          )}
        </Fragment>
      ))}
      <p>Pending shares don’t affect balances.</p>
    </section>
  );
}

export function Expenses({ user }: { user: User }) {
  const { id } = useParams();
  return (
    <div className="expenses">
      <div className="flex justify-between gap-4">
        {id && <Link to="/expenses">All expenses</Link>}
        {id !== "new" && <Link to="/expenses/new">Add expense</Link>}
      </div>
      {id === "new" ? (
        <Create user={user} />
      ) : id ? (
        <Detail id={id} user={user} />
      ) : (
        <History user={user} />
      )}
    </div>
  );
}
