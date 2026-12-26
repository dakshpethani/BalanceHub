import { Link } from "react-router-dom";
import { useQuery, useInfiniteQuery } from "@tanstack/react-query";
import { ArrowDownLeft, ArrowUpRight, Plus, Clock3 } from "lucide-react";
import { authorized } from "./api/session";
import { rupees } from "./expenses/money";
import "./ledger.css";
import { PendingPayments } from "./settlements/Settlements";
import { BudgetLine } from "./Planning";
import { WalletCard, type WalletSummary } from "./Wallet";

type Person = { id: string; displayName: string };
type Summary = {
  receivablePaise: string;
  payablePaise: string;
  pendingIncomingPaise: string;
  pendingOutgoingPaise: string;
  pendingSettlementCount: number;
};
type DashboardData = Summary & {
  wallet: WalletSummary;
  netPaise: string;
  unreadNotifications: number;
  connections: {
    connectionId: string;
    otherUser: Person;
    balancePaise: string;
  }[];
};
type Event = {
  id: string;
  resourceId: string;
  type: string;
  occurredAt: string;
  connectionId: string;
  actor: Person;
  description: string;
  amountPaise: string;
  status: string;
};
const issueText: Record<string, string> = {
  DISPUTE_OPENED: "opened a dispute",
  DISPUTE_DISMISSAL_REQUESTED: "proposed dismissal",
  DISPUTE_DISMISSAL_REJECTED: "rejected dismissal",
  DISPUTE_RESOLVED: "accepted dismissal",
  CORRECTION_REQUESTED: "requested a reversal",
  CORRECTION_APPROVED: "approved a reversal",
  CORRECTION_REJECTED: "rejected a reversal",
  CORRECTION_CANCELLED: "cancelled a reversal",
};
type Page = { items: Event[]; nextCursor: string | null };
const cash = (paise: string) => rupees(BigInt(paise));
function direction(value: string) {
  const n = BigInt(value);
  return n > 0n
    ? "Owes you " + rupees(n)
    : n < 0n
      ? "You owe " + rupees(-n)
      : "Settled";
}

function Pending({ data, userId }: { data: Summary; userId?: string }) {
  return (
    <section className="panel awaiting">
      <h2 className="flex items-center gap-2">
        <Clock3 size={18} /> Pending approval
      </h2>
      <p>Separate from posted balances</p>
      {userId && data.pendingSettlementCount > 0 && (
        <PendingPayments userId={userId} />
      )}
      <div className="flex flex-wrap gap-5 mt-3">
        <span>
          From others <b>{cash(data.pendingIncomingPaise)}</b>
        </span>
        <span>
          Your shares <b>{cash(data.pendingOutgoingPaise)}</b>
        </span>
        {data.pendingSettlementCount > 0 && (
          <span>Payments pending: {data.pendingSettlementCount}</span>
        )}
      </div>
      <Link to="/expenses">Review expenses →</Link>
    </section>
  );
}

export function Activity({
  userId,
  pair,
  preview = false,
}: {
  userId: string;
  pair?: string;
  preview?: boolean;
}) {
  const events = useInfiniteQuery({
    queryKey: ["activity", userId, pair, preview],
    initialPageParam: "",
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams({ limit: preview ? "4" : "20" });
      if (pageParam) params.set("cursor", pageParam);
      return authorized<Page>(
        pair
          ? `/connections/${pair}/activity?${params}`
          : `/activity?${params}`,
      );
    },
    getNextPageParam: (last) => last.nextCursor,
    refetchInterval: 20000,
  });
  return (
    <section className="panel ledger">
      <h2>
        {preview
          ? "Recent activity"
          : pair
            ? "Shared history"
            : "Expenses and payments"}
      </h2>
      {events.isLoading && <p>Loading activity…</p>}
      {events.isError && (
        <button onClick={() => events.refetch()}>
          Couldn’t load activity. Retry
        </button>
      )}
      {events.data && !events.data.pages[0]?.items.length && (
        <p>No shared activity yet.</p>
      )}
      {events.data?.pages
        .flatMap((p) => p.items)
        .map((event) => (
          <div className="entry" key={event.id}>
            <div>
              <Link
                to={
                  event.type.startsWith("SETTLEMENT_")
                    ? "/settlements/" + event.resourceId
                    : "/connections/" + event.connectionId
                }
              >
                {event.description}
              </Link>
              <small>
                {event.actor.id === userId ? "You" : event.actor.displayName}{" "}
                {event.type.startsWith("SETTLEMENT_")
                  ? event.type === "SETTLEMENT_REQUESTED"
                    ? "recorded a payment"
                    : event.type.slice(11).toLowerCase() + " a payment"
                  : event.type.startsWith("SHARE_")
                    ? event.type.slice(6).toLowerCase() + " a share"
                    : (issueText[event.type] ?? event.type)}
              </small>
              <time dateTime={event.occurredAt}>
                {new Date(event.occurredAt).toLocaleString("en-IN", {
                  timeZone: "Asia/Kolkata",
                  dateStyle: "medium",
                  timeStyle: "short",
                })}
              </time>
            </div>
            <strong>{cash(event.amountPaise)}</strong>
          </div>
        ))}
      {preview ? (
        <Link to="/activity">All activity →</Link>
      ) : (
        events.hasNextPage && (
          <button
            disabled={events.isFetching}
            onClick={() => events.fetchNextPage()}
          >
            Load more
          </button>
        )
      )}
    </section>
  );
}

export function PairBalance({ userId, id }: { userId: string; id: string }) {
  const balance = useQuery({
    queryKey: ["balance", userId, id],
    queryFn: () =>
      authorized<Summary & { balancePaise: string }>(
        `/connections/${id}/balance`,
      ),
    refetchInterval: 20000,
  });
  if (balance.error)
    return (
      <button onClick={() => balance.refetch()}>
        Balance unavailable. Retry
      </button>
    );
  if (!balance.data) return <p>Loading balance…</p>;
  return (
    <div className="ledger grid gap-4">
      <section className="balance-banner">
        <p>Posted balance</p>
        <h2>{direction(balance.data.balancePaise)}</h2>
        {BigInt(balance.data.balancePaise) < 0n && (
          <Link className="new-bill" to={"/settlements/new?connectionId=" + id}>
            Record a payment
          </Link>
        )}
      </section>
      <Link to={"/settlements?connectionId=" + id}>
        Shared payment history →
      </Link>
      <Pending data={balance.data} />
      <Activity userId={userId} pair={id} />
    </div>
  );
}

export function Dashboard({ userId }: { userId: string }) {
  const query = useQuery({
    queryKey: ["dashboard", userId],
    queryFn: () => authorized<DashboardData>("/dashboard"),
    refetchInterval: 20000,
  });
  if (query.error)
    return (
      <button className="action" onClick={() => query.refetch()}>
        Balance unavailable. Retry
      </button>
    );
  const data = query.data;
  if (!data) return <p role="status">Loading balances…</p>;
  const net = BigInt(data.netPaise);
  return (
    <div className="ledger grid gap-5">
      {data.wallet && <WalletCard wallet={data.wallet} />}
      <BudgetLine userId={userId} />
      <section className="balance-banner" aria-label="Shared balances">
        <div className="flex justify-between items-center flex-wrap gap-4">
          <div>
            <p>Net shared balance</p>
            <h2>
              {net < 0n ? "−" : net > 0n ? "+" : ""}
              {rupees(net < 0n ? -net : net)}
            </h2>
          </div>
          <Link className="new-bill" to="/expenses/new">
            <Plus size={19} /> Add expense
          </Link>
        </div>
        <div className="totals">
          <div>
            <span>
              <ArrowDownLeft size={17} />
              Shared receivables
            </span>
            <b>{cash(data.receivablePaise)}</b>
          </div>
          <div>
            <span>
              <ArrowUpRight size={17} />
              Shared payables
            </span>
            <b>{cash(data.payablePaise)}</b>
          </div>
        </div>
      </section>
      <Pending data={data} userId={userId} />
      <div className="grid gap-4 lg:grid-cols-2 items-start">
        <section className="panel">
          <h2>Connections</h2>
          {!data.connections.length && (
            <p>Add a connection to start tracking shared expenses.</p>
          )}
          {data.connections.map((c) => (
            <Link
              key={c.connectionId}
              className="entry"
              to={"/connections/" + c.connectionId}
            >
              <span>{c.otherUser.displayName}</span>
              <b>{direction(c.balancePaise)}</b>
            </Link>
          ))}
          <Link to="/connections">Manage connections →</Link>
        </section>
        <Activity userId={userId} preview />
      </div>
      <div className="flex justify-between items-center flex-wrap">
        <Link to="/expenses">All expenses →</Link>
        <Link to="/settlements">Payment history →</Link>
        <span>{data.unreadNotifications} unread notifications</span>
      </div>
    </div>
  );
}
