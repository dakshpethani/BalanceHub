import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { authorized } from "./api/session";
import { ApiError } from "./api/client";
import { paise, rupees } from "./expenses/money";
import { categories } from "./Planning";
import "./expenses/expenses.css";

export type WalletSummary = {
  openingPaise: string;
  balancePaise: string;
  incomePaise: string;
  expenditurePaise: string;
};
const actions = {
  OPENING: "Initial balance",
  CASH_IN: "Cash In",
  CASH_OUT: "Cash Out",
  PERSONAL_EXPENSE: "Personal expense",
};
const titles = {
  ...actions,
  SHARED_EXPENSE: "Shared bill",
  SETTLEMENT_SENT: "Settlement paid",
  SETTLEMENT_RECEIVED: "Settlement received",
};
type Entry = {
  id: string;
  kind: keyof typeof titles;
  category?: string;
  fundSource?: string;
  description: string;
  amountPaise: string;
  createdAt: string;
  expenseId?: string;
  settlementId?: string;
};
type Page = { items: Entry[]; nextCursor: string | null };
const path = "/wallet/transactions";
const cash = (value: string) => rupees(BigInt(value));

export function WalletCard({ wallet }: { wallet: WalletSummary }) {
  return (
    <section className="panel personal" aria-label="Private wallet">
      <div className="flex justify-between items-center flex-wrap gap-3">
        <div>
          <p>Available wallet balance</p>
          <strong>{cash(wallet.balancePaise)}</strong>
        </div>
        <div className="flex gap-2 flex-wrap">
          <Link className="wallet-action" to="/wallet/CASH_IN">
            Cash In
          </Link>
          <Link className="wallet-action" to="/wallet/CASH_OUT">
            Cash Out
          </Link>
        </div>
      </div>
      <div className="totals">
        <div>
          <span>Total income</span>
          <b>{cash(wallet.incomePaise)}</b>
        </div>
        <div>
          <span>Total expenditure</span>
          <b>{cash(wallet.expenditurePaise)}</b>
        </div>
      </div>
      <div className="flex gap-x-5 flex-wrap mt-2">
        {wallet.openingPaise === "0" && (
          <Link to="/wallet/OPENING">Add initial balance</Link>
        )}
        <Link to="/wallet/PERSONAL_EXPENSE">Personal expense</Link>
        <Link to="/wallet">Wallet history</Link>
      </div>
      <small>
        Private • Tracks cash only. Opening funds are separate from income.
      </small>
    </section>
  );
}

function Record({
  userId,
  kind,
  settlement,
}: {
  userId: string;
  kind?: keyof typeof actions;
  settlement?: { id: string; sent: boolean; amount: string };
}) {
  const cache = useQueryClient(),
    navigate = useNavigate();
  const [input, setInput] = useState(""),
    [note, setNote] = useState("");
  const [category, setCategory] = useState("OTHER"),
    [fundSource, setSource] = useState("CASH");
  const [draft, setDraft] = useState<{ key: string; body: object }>();
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(""),
    [unknown, setUnknown] = useState(false);
  const amount = paise(input);
  const title = kind
    ? actions[kind]
    : settlement?.sent
      ? "Record wallet debit"
      : "Record wallet receipt";
  async function save() {
    if (!draft || busy) return;
    if (!navigator.onLine) {
      setError("Reconnect before saving.");
      return;
    }
    setBusy(true);
    try {
      await authorized<Entry>(path, "POST", draft.body, draft.key);
      await Promise.all(
        ["wallet", "dashboard", "planning"].map((key) =>
          cache.invalidateQueries({ queryKey: [key, userId] }),
        ),
      );
      if (kind) navigate("/wallet", { replace: true });
    } catch (e) {
      const uncertain =
        !(e instanceof ApiError) || e.status < 400 || e.status >= 500;
      setUnknown(uncertain);
      setError(
        uncertain
          ? "Result unknown. Retry this same entry."
          : e.code === "INSUFFICIENT_WALLET_BALANCE"
            ? "Insufficient wallet balance."
            : e.code === "OPENING_ALREADY_SET"
              ? "Initial balance already recorded."
              : e.code === "ALREADY_RECORDED"
                ? "Payment already recorded."
                : e.message,
      );
      if (!uncertain)
        void cache.invalidateQueries({ queryKey: ["wallet", userId] });
    } finally {
      setBusy(false);
    }
  }
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        if (draft) {
          void save();
          return;
        }
        if (!settlement && !amount) return;
        setError("");
        setDraft({
          key: crypto.randomUUID(),
          body: settlement
            ? { settlementId: settlement.id }
            : {
                kind,
                currency: "INR",
                amountPaise: String(amount),
                category,
                fundSource,
                ...(note.trim() ? { description: note.trim() } : {}),
              },
        });
      }}
    >
      {kind && (
        <>
          <h2>{title}</h2>
          <p>
            Private record only. For a shared bill or settlement, use its own
            wallet option to avoid counting it twice.
          </p>
          {!draft && (
            <>
              <label>
                Amount in rupees
                <input
                  required
                  inputMode="decimal"
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                />
              </label>
              {!amount && input && (
                <p role="alert">
                  Enter ₹0.01 to ₹10,00,000 with up to two decimal places.
                </p>
              )}
              <label>
                Fund source
                <select
                  value={fundSource}
                  onChange={(e) => setSource(e.target.value)}
                >
                  <option value="CASH">Cash</option>
                  <option value="BANK">Bank · tracked manually</option>
                </select>
              </label>
              {(kind === "CASH_OUT" || kind === "PERSONAL_EXPENSE") && (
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
              )}
              <label>
                Description (optional)
                <input
                  maxLength={200}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                />
              </label>
            </>
          )}
        </>
      )}
      {draft && (
        <p>
          {title} · {settlement?.amount ?? rupees(amount!)} {note}
        </p>
      )}
      {error && <p role="alert">{error}</p>}
      <div className="flex gap-4">
        <button
          type="submit"
          className="action"
          disabled={busy || (!settlement && !amount)}
        >
          {busy
            ? "Saving…"
            : unknown
              ? "Retry entry"
              : draft
                ? "Save entry"
                : settlement
                  ? title
                  : "Review entry"}
        </button>
        {draft && !unknown && (
          <button
            type="button"
            disabled={busy}
            onClick={() => {
              setDraft(undefined);
              setError("");
            }}
          >
            Back
          </button>
        )}
      </div>
    </form>
  );
}

export function SettlementWallet(props: {
  userId: string;
  id: string;
  sent: boolean;
  amount: string;
}) {
  const query = useQuery({
    queryKey: ["wallet", props.userId, props.id],
    queryFn: () => authorized<Page>(`${path}?settlementId=${props.id}`),
  });
  if (query.error)
    return <button onClick={() => query.refetch()}>Retry wallet check</button>;
  if (!query.data) return <p>Checking wallet…</p>;
  return query.data.items.length ? (
    <Link to="/wallet">Recorded in your wallet</Link>
  ) : (
    <Record userId={props.userId} settlement={props} />
  );
}

function History({ userId }: { userId: string }) {
  const query = useInfiniteQuery({
    queryKey: ["wallet", userId, "history"],
    initialPageParam: "",
    queryFn: ({ pageParam }) =>
      authorized<Page>(
        pageParam ? `${path}?cursor=${encodeURIComponent(pageParam)}` : path,
      ),
    getNextPageParam: (last) => last.nextCursor,
  });
  const items = query.data?.pages.flatMap((p) => p.items);
  return (
    <section className="ledger">
      <h2>Wallet history</h2>
      {query.isPending && <p>Loading history…</p>}
      {items?.length === 0 && <p>No entries yet.</p>}
      {items?.map((item) => {
        const credit = ["OPENING", "CASH_IN", "SETTLEMENT_RECEIVED"].includes(
          item.kind,
        );
        const source = item.expenseId
          ? "/expenses/" + item.expenseId
          : item.settlementId
            ? "/settlements/" + item.settlementId
            : null;
        return (
          <article className="entry" key={item.id}>
            <div>
              <b>{titles[item.kind]}</b>{" "}
              <small>
                {item.category}{" "}
                {item.fundSource !== "UNSPECIFIED" && item.fundSource}
              </small>
              {source ? (
                <Link className="ml-2" to={source}>
                  {item.description}
                </Link>
              ) : (
                item.description !== item.kind.replaceAll("_", " ") && (
                  <p>{item.description}</p>
                )
              )}
              <time dateTime={item.createdAt}>
                {new Date(item.createdAt).toLocaleString("en-IN")}
              </time>
            </div>
            <strong>
              {credit ? "+" : "−"}
              {cash(item.amountPaise)}
            </strong>
          </article>
        );
      })}
      {query.isError ? (
        <button onClick={() => query.refetch()}>Retry wallet history</button>
      ) : (
        query.hasNextPage && (
          <button
            disabled={query.isFetching}
            onClick={() => query.fetchNextPage()}
          >
            Older entries
          </button>
        )
      )}
    </section>
  );
}
export function Wallet({ userId }: { userId: string }) {
  const { kind } = useParams();
  return (
    <div className="expenses">
      <section className="panel">
        {kind && Object.hasOwn(actions, kind) ? (
          <Record userId={userId} kind={kind as keyof typeof actions} />
        ) : (
          <History userId={userId} />
        )}
      </section>
    </div>
  );
}
