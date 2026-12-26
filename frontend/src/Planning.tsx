import { useState, useRef } from "react";
import { Link } from "react-router-dom";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { authorized } from "./api/session";
import { ApiError } from "./api/client";
import { paise, rupees } from "./expenses/money";
import "./planning.css";

export const categories = [
  "FOOD",
  "GROCERIES",
  "RENT",
  "UTILITIES",
  "TRAVEL",
  "ENTERTAINMENT",
  "OTHER",
];
type Row = {
  id: string;
  kind: string;
  day: string;
  description: string;
  category: string;
  source: string;
  amount: string;
};
type Item = {
  id: string;
  label: string;
  category: string;
  amount: string;
  cadence: string;
  due: string;
  recorded: boolean;
};
type Report = {
  month: string;
  limits: Record<string, string>;
  daily: string | null;
  remaining: string | null;
  reserved: string;
  income: string;
  spent: string;
  categories: Record<string, string>;
  kinds: Record<string, string>;
  rows: Row[];
  items: Item[];
  pending: { incoming: string; outgoing: string };
  groups: {
    id: string;
    name: string;
    ownerName: string;
    owner: boolean;
    members: string[];
    status: string;
  }[];
};
const today = () =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Kolkata" }).format(
    new Date(),
  );
const current = () => today().slice(0, 7);
const money = (n?: string | null) =>
  n == null
    ? "—"
    : n.startsWith("-")
      ? "−" + rupees(-BigInt(n))
      : rupees(BigInt(n));
export function usePlanning(userId: string, month = current()) {
  return useQuery({
    queryKey: ["planning", userId, month],
    queryFn: () => authorized<Report>(`/planning?month=${month}`),
    staleTime: 15000,
  });
}
function useSave(userId: string) {
  const cache = useQueryClient();
  const [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  const pending = useRef<{ key: string; body: object } | null>(null);
  async function save(body: object) {
    if (busy) return false;
    if (!navigator.onLine) {
      setError("Reconnect before saving.");
      return false;
    }
    if (
      pending.current &&
      JSON.stringify(body) !== JSON.stringify(pending.current.body)
    ) {
      setError("Retry the previous change before starting another.");
      return false;
    }
    pending.current ??= { body, key: crypto.randomUUID() };
    setBusy(true);
    setError("");
    try {
      await authorized("/planning", "POST", body, pending.current.key);
      pending.current = null;
      await Promise.all(
        ["planning", "dashboard", "wallet", "notifications"].map((name) =>
          cache.invalidateQueries({ queryKey: [name, userId] }),
        ),
      );
      return true;
    } catch (e) {
      if (e instanceof ApiError && e.status >= 400 && e.status < 500) {
        pending.current = null;
        setError(
          e.code === "INSUFFICIENT_WALLET_BALANCE"
            ? "Insufficient tracked funds."
            : e.message,
        );
      } else setError("Result uncertain. Retry with the same details.");
      return false;
    } finally {
      setBusy(false);
    }
  }
  return { save, busy, error };
}

export function Reminder({ userId, id }: { userId: string; id: string }) {
  const { save, busy, error } = useSave(userId);
  const [done, setDone] = useState(false);
  return (
    <>
      <button
        disabled={busy || done}
        onClick={async () => setDone(await save({ action: "REMIND", id }))}
      >
        {done ? "Reminder sent today" : "Remind receiver"}
      </button>
      {error && <p role="alert">{error}</p>}
    </>
  );
}

export function BudgetLine({ userId }: { userId: string }) {
  const { data } = usePlanning(userId);
  return (
    <Link className="budget-line" to="/budget">
      {data ? (
        <>
          <span>
            Spent this month <b>{money(data.spent)}</b>
          </span>
          <span>
            Daily budget <b>{money(data.daily)}</b>
          </span>
        </>
      ) : null}
      <span>Budget & reports →</span>
    </Link>
  );
}

export function GroupEditor({
  userId,
  friends,
}: {
  userId: string;
  friends: { id: string; displayName: string }[];
}) {
  const { save, error, busy } = useSave(userId);
  const { data } = usePlanning(userId);
  const [name, setName] = useState(""),
    [members, setMembers] = useState<string[]>([]);
  const [sent, setSent] = useState(false);
  return (
    <details className="plan">
      <summary>Manage expense groups</summary>
      <p>
        Only accepted invitations appear in a group split. Each share still
        needs approval.
      </p>
      <label>
        New group name
        <input
          maxLength={60}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
      </label>
      {friends.map((f) => (
        <label key={f.id}>
          <input
            type="checkbox"
            checked={members.includes(f.id)}
            onChange={(e) =>
              setMembers(
                e.target.checked
                  ? [...members, f.id]
                  : members.filter((id) => id !== f.id),
              )
            }
          />{" "}
          Invite {f.displayName}
        </label>
      ))}
      <button
        type="button"
        disabled={busy || !members.length || !name.trim()}
        onClick={async () => {
          if (await save({ action: "GROUP", members, name })) {
            setName("");
            setMembers([]);
            setSent(true);
          }
        }}
      >
        Send invitations
      </button>
      {sent && <p role="status">Invitations sent</p>}
      {data?.groups
        .filter((g) => g.owner)
        .map((g) => (
          <div key={g.id}>
            <b>{g.name}</b>
            {g.members.map((member) => (
              <button
                type="button"
                key={member}
                disabled={busy}
                onClick={() =>
                  void save({ action: "REMOVE", id: g.id, member })
                }
              >
                Remove{" "}
                {friends.find((f) => f.id === member)?.displayName ??
                  "former connection"}
              </button>
            ))}
          </div>
        ))}
      {error && <p role="alert">{error}</p>}
    </details>
  );
}

function exportRows(rows: Row[], month: string) {
  const csv = [
    ["Date", "Type", "Category", "Source", "Description", "Amount (paise)"],
    ...rows.map((r) => [
      r.day,
      r.kind,
      r.category,
      r.source,
      r.description,
      r.amount,
    ]),
  ]
    .map((row) =>
      row
        .map(
          (v) =>
            '"' +
            (/^\s*[=+@-]/.test(v) ? "'" : "") +
            v.replaceAll('"', '""') +
            '"',
        )
        .join(","),
    )
    .join("\r\n");
  const link = document.createElement("a");
  link.href = URL.createObjectURL(
    new Blob([csv], { type: "text/csv;charset=utf-8" }),
  );
  link.download = "balancehub-" + month + ".csv";
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}
function ReportRows({ data }: { data: Report }) {
  const [day, setDay] = useState(""),
    [category, setCategory] = useState("");
  const rows = data.rows.filter(
    (r) => (!day || r.day === day) && (!category || r.category === category),
  );
  const [limit, setLimit] = useState(25);
  return (
    <section className="panel">
      <h2>Monthly activity</h2>
      <p>
        Spending includes personal expenses, cash out and your own share of
        shared bills. Shares paid by others count once you approve them. Opening
        funds and settlements stay in wallet history and do not affect budget
        totals.
      </p>
      <div className="plan-grid">
        {Object.entries(data.kinds).map(([name, n]) => (
          <span key={name}>
            {name === "SHARED_EXPENSE"
              ? "YOUR SHARES"
              : name.replaceAll("_", " ")}{" "}
            <b>{money(n)}</b>
          </span>
        ))}
      </div>
      <div className="plan-grid">
        <label>
          Filter by date
          <input
            type="date"
            value={day}
            onChange={(e) => setDay(e.target.value)}
          />
        </label>
        <label>
          Filter by category
          <select
            value={category}
            onChange={(e) => setCategory(e.target.value)}
          >
            <option value="">All categories</option>
            {categories.map((c) => (
              <option key={c}>{c}</option>
            ))}
          </select>
        </label>
      </div>
      <button
        disabled={!rows.length}
        onClick={() => exportRows(rows, data.month)}
      >
        Export filtered CSV
      </button>
      {!rows.length && <p>No matching entries.</p>}
      {rows.slice(0, limit).map((row) => (
        <div className="plan-row" key={row.id}>
          <span>
            {row.description}
            <small>
              {row.day} · {row.category} ·{" "}
              {row.kind === "SHARED_EXPENSE"
                ? "YOUR SHARE"
                : row.kind.replaceAll("_", " ")}{" "}
              {row.source === "UNSPECIFIED" || row.source === "ALLOCATION"
                ? ""
                : row.source}
            </small>
          </span>
          <b>{money(row.amount)}</b>
        </div>
      ))}
      {rows.length > limit && (
        <button onClick={() => setLimit(limit + 25)}>Show more</button>
      )}
    </section>
  );
}

export function Budget({ userId }: { userId: string }) {
  const [month, setMonth] = useState(current);
  const { data, isError, refetch } = usePlanning(userId, month);
  const { save, busy, error } = useSave(userId);
  const [review, setReview] = useState<Item>();
  const [amount, setAmount] = useState(""),
    [cost, setCost] = useState("");
  const [source, setSource] = useState("CASH");
  const active = month === current();
  if (isError)
    return <button onClick={() => void refetch()}>Retry budget</button>;
  if (!data) return <p>Loading monthly report…</p>;
  const cap = BigInt(data.limits.TOTAL ?? "0");
  const used = cap ? (BigInt(data.spent) * 100n) / cap : 0n;
  return (
    <div className="expenses plan">
      <section className="panel">
        <h2>Monthly budget</h2>
        <label>
          Report month
          <input
            type="month"
            required
            value={month}
            onChange={(e) => {
              if (e.target.value) {
                setMonth(e.target.value);
                setReview(undefined);
              }
            }}
          />
        </label>
        <div className="plan-grid">
          {[
            ["Income", data.income],
            ["Spent", data.spent],
            ["Allowance plan", data.limits.ALLOWANCE],
            ["Remaining budget", data.remaining],
            ["Reserved", data.reserved],
            ["Daily budget", data.daily],
          ].map(([key, value]) => (
            <span key={key}>
              {key}
              <b>{money(value)}</b>
            </span>
          ))}
        </div>
        {cap > 0n && (
          <>
            <progress
              aria-label="Budget used"
              max={100}
              value={Number(used > 100n ? 100n : used)}
            />
            <p>
              {String(used)}% of {money(data.limits.TOTAL)} used
            </p>
          </>
        )}
        {active && (
          <>
            <p>
              Daily budget reserves upcoming costs and divides the smaller of
              remaining budget and tracked funds across the days left, including
              today. An allowance only adds funds when recorded as Cash In.
            </p>
            <p>
              Pending now · sent {money(data.pending.outgoing)} · awaiting your
              confirmation {money(data.pending.incoming)}
            </p>
          </>
        )}
        {categories
          .filter((c) => data.categories[c] || data.limits[c])
          .map((c) => (
            <div key={c} className="plan-row">
              <span>{c}</span>
              <b>
                {money(data.categories[c] ?? "0")}
                {data.limits[c] ? " / " + money(data.limits[c]) : ""}
              </b>
            </div>
          ))}
        {active && (
          <details>
            <summary>Set limits and allowance</summary>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                const fields = new FormData(e.currentTarget);
                if (
                  await save({
                    action: "LIMIT",
                    month,
                    category: fields.get("category"),
                    amount: String(paise(amount)),
                  })
                )
                  setAmount("");
              }}
            >
              <label>
                Limit type
                <select name="category">
                  <option value="TOTAL">Monthly budget</option>
                  <option value="ALLOWANCE">Monthly allowance</option>
                  <option value="LOW">Low funds alert</option>
                  {categories.map((c) => (
                    <option key={c}>{c}</option>
                  ))}
                </select>
              </label>
              <label>
                Limit in rupees
                <input
                  required
                  inputMode="decimal"
                  value={amount}
                  onChange={(e) => setAmount(e.target.value)}
                />
              </label>
              <button disabled={busy || !paise(amount)}>Save limit</button>
            </form>
            <p>Low funds threshold: {money(data.limits.LOW)}</p>
          </details>
        )}
        {error && <p role="alert">{error}</p>}
      </section>
      <section className="panel">
        <h2>Plans & templates</h2>
        <p>
          Plans never move funds automatically. Review each expense after you
          pay it.
        </p>
        {active && (
          <details>
            <summary>Add planned expense or template</summary>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                const form = e.currentTarget;
                const fields = Object.fromEntries(new FormData(form));
                if (
                  await save({
                    action: "PLAN",
                    ...fields,
                    amount: String(paise(cost)),
                  })
                ) {
                  form.reset();
                  setCost("");
                }
              }}
            >
              <label>
                Description
                <input
                  required
                  maxLength={100}
                  name="label"
                  placeholder="Rent, groceries or internet"
                />
              </label>
              <label>
                Cost in rupees
                <input
                  required
                  value={cost}
                  inputMode="decimal"
                  onChange={(e) => setCost(e.target.value)}
                />
              </label>
              <label>
                Category
                <select name="category">
                  {categories.map((c) => (
                    <option key={c}>{c}</option>
                  ))}
                </select>
              </label>
              <label>
                Schedule
                <select name="cadence">
                  <option value="ONCE">Once</option>
                  <option value="MONTHLY">Monthly</option>
                  <option value="TEMPLATE">Quick template</option>
                </select>
              </label>
              <label>
                First date
                <input
                  type="date"
                  name="starts"
                  required
                  min={today()}
                  defaultValue={today()}
                />
              </label>
              <button disabled={busy || !paise(cost)}>Save plan</button>
            </form>
          </details>
        )}
        {data.items.map((item) => (
          <div className="plan-row" key={item.id}>
            <span>
              {item.label}
              <small>
                {item.cadence === "TEMPLATE"
                  ? "Quick template"
                  : item.due + " · " + item.cadence}{" "}
                {item.recorded && " · Recorded"}
              </small>
            </span>
            <b>{money(item.amount)}</b>
            {active && (
              <div>
                {!item.recorded && (
                  <button onClick={() => setReview(item)}>Review</button>
                )}
                <button
                  disabled={busy}
                  onClick={() => {
                    if (
                      window.confirm(
                        "Stop this plan? Existing cash history will stay unchanged.",
                      )
                    ) {
                      setReview(undefined);
                      void save({ action: "STOP", id: item.id });
                    }
                  }}
                >
                  Stop
                </button>
              </div>
            )}
            {active && review?.id === item.id && !item.recorded && (
              <div>
                <p>
                  Record {money(item.amount)} as paid today? This reduces your
                  tracked funds.
                </p>
                <label>
                  Source
                  <select
                    value={source}
                    onChange={(e) => setSource(e.target.value)}
                  >
                    <option value="CASH">Cash</option>
                    <option value="BANK">Manually tracked bank funds</option>
                  </select>
                </label>
                <button
                  disabled={busy}
                  onClick={async () => {
                    if (
                      await save({
                        action: "RECORD",
                        month,
                        id: item.id,
                        fundSource: source,
                      })
                    )
                      setReview(undefined);
                  }}
                >
                  Record expense
                </button>
                <button onClick={() => setReview(undefined)}>Cancel</button>
              </div>
            )}
          </div>
        ))}
        {error && <p role="alert">{error}</p>}
      </section>
      {data.groups.some((g) => !g.owner) && (
        <section className="panel">
          <h2>Expense groups</h2>
          {data.groups
            .filter((g) => !g.owner)
            .map((g) => (
              <div className="plan-row" key={g.id}>
                {g.name} · {g.ownerName}
                {(g.status === "INVITED"
                  ? ["ACCEPT", "DECLINE"]
                  : ["LEAVE"]
                ).map((action) => (
                  <button
                    key={action}
                    disabled={busy}
                    onClick={() => void save({ action, id: g.id })}
                  >
                    {action}
                  </button>
                ))}
              </div>
            ))}
        </section>
      )}
      <ReportRows key={month} data={data} />
    </div>
  );
}
