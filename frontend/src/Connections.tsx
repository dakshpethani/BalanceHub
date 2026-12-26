import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import {
  useInfiniteQuery,
  useMutation,
  useQueryClient,
  useQuery,
} from "@tanstack/react-query";
import { UserPlus, UsersRound, ChevronRight } from "lucide-react";
import { authorized } from "./api/session";
import { ApiError } from "./api/client";
import "./connections.css";
import { PairBalance } from "./Ledger";

const states = {
  ALL: "All",
  PENDING: "Pending",
  ACCEPTED: "Accepted",
  REJECTED: "Rejected",
  CANCELLED: "Cancelled",
  REMOVED: "Removed",
};
type Filter = keyof typeof states;
type Pair = {
  id: string;
  status: Exclude<Filter, "ALL">;
  requestedByMe: boolean;
  otherUser: { id: string; displayName: string };
  updatedAt: string;
};
type Page = { items: Pair[]; nextCursor: string | null };
type Change =
  | { action: "invite"; email: string }
  | { action: "accept" | "reject" | "cancel" | "remove"; pair: Pair };

function message(error: Error) {
  if (error instanceof ApiError) {
    if (error.code === "CONNECTION_EXISTS") return "You’re already connected.";
    if (error.code === "CONNECTION_HAS_OPEN_ITEMS")
      return "This connection can’t be removed while items are outstanding.";
    if (error.status === 404)
      return "No available match. Check the email or request.";
    if (error.status === 400)
      return "Enter another person’s full email address.";
  }
  return error.message;
}

function description(pair: Pair) {
  if (pair.status === "PENDING")
    return pair.requestedByMe ? "Request sent" : "Incoming request";
  return states[pair.status];
}

export function Connections({ userId }: { userId: string }) {
  const { id } = useParams();
  const [filter, setFilter] = useState<Filter>("ALL");
  const [email, setEmail] = useState("");
  const [confirm, setConfirm] = useState<string>();
  const cache = useQueryClient();
  const key = ["connections", userId];
  const list = useInfiniteQuery({
    queryKey: [...key, "list", filter],
    enabled: !id,
    initialPageParam: "",
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams();
      if (filter !== "ALL") params.set("status", filter);
      if (pageParam) params.set("cursor", pageParam);
      return authorized<Page>(`/connections?${params}`);
    },
    getNextPageParam: (page) => page.nextCursor,
    refetchInterval: 20000,
  });
  const detail = useQuery({
    queryKey: [...key, "detail", id],
    enabled: !!id,
    queryFn: () => authorized<Pair>(`/connections/${encodeURIComponent(id!)}`),
    refetchInterval: 20000,
  });
  const change = useMutation({
    mutationFn: (intent: Change) =>
      intent.action === "invite"
        ? authorized<Pair>("/connections/requests", "POST", {
            email: intent.email,
          })
        : authorized<Pair>(
            `/connections/${intent.pair.id}/${intent.action}`,
            "POST",
          ),
    onSuccess: (_, intent) => {
      if (intent.action === "invite") {
        setEmail("");
        setFilter("ALL");
      }
    },
    onSettled: () => {
      setConfirm(undefined);
      void cache.invalidateQueries({ queryKey: ["notifications", userId] });
      void cache.invalidateQueries({ queryKey: ["dashboard", userId] });
      return cache.invalidateQueries({ queryKey: key });
    },
  });
  const query = id ? detail : list;
  const rows = id
    ? detail.data
      ? [detail.data]
      : []
    : (list.data?.pages.flatMap((page) => page.items) ?? []);
  const busy = change.isPending;
  function actions(pair: Pair) {
    if (pair.status === "PENDING")
      return pair.requestedByMe ? (
        <button onClick={() => change.mutate({ pair, action: "cancel" })}>
          Cancel request
        </button>
      ) : (
        <>
          <button
            className="primary"
            onClick={() => change.mutate({ pair, action: "accept" })}
          >
            Accept
          </button>
          <button onClick={() => change.mutate({ pair, action: "reject" })}>
            Reject
          </button>
        </>
      );
    if (pair.status === "ACCEPTED")
      return confirm === pair.id ? (
        <>
          <span>Remove this connection?</span>
          <button
            className="danger"
            onClick={() => change.mutate({ pair, action: "remove" })}
          >
            Confirm removal
          </button>
          <button onClick={() => setConfirm(undefined)}>Keep</button>
        </>
      ) : (
        <button onClick={() => setConfirm(pair.id)}>Remove</button>
      );
  }
  return (
    <div className="connections">
      {id ? (
        <Link to="/connections">← All connections</Link>
      ) : (
        <>
          <section className="panel">
            <h2 className="flex items-center gap-2">
              <UserPlus size={21} /> Invite a friend
            </h2>
            <p>
              Use the email address they registered with. They’ll need to accept
              your request.
            </p>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!busy)
                  change.mutate({ action: "invite", email: email.trim() });
              }}
            >
              <label>
                Friend’s email
                <input
                  type="email"
                  value={email}
                  required
                  maxLength={254}
                  autoComplete="off"
                  disabled={busy}
                  placeholder="friend@example.com"
                  onChange={(e) => setEmail(e.target.value)}
                />
              </label>
              <button className="primary" disabled={busy}>
                Send invite
              </button>
            </form>
          </section>
          <div className="filters" role="group" aria-label="Filter connections">
            {(Object.keys(states) as Filter[]).map((status) => (
              <button
                key={status}
                aria-pressed={filter === status}
                onClick={() => {
                  setFilter(status);
                  setConfirm(undefined);
                  change.reset();
                }}
                disabled={busy}
              >
                {states[status]}
              </button>
            ))}
          </div>
        </>
      )}
      {busy ? (
        <p role="status">Updating…</p>
      ) : change.error ? (
        <p role="alert">{message(change.error)}</p>
      ) : (
        change.data &&
        rows.some(
          (row) =>
            row.id === change.data.id && row.status === change.data.status,
        ) && (
          <p role="status">
            {change.data.otherUser.displayName} · {description(change.data)}
          </p>
        )
      )}
      {query.error && (
        <p role="alert">
          {message(query.error)}{" "}
          <button onClick={() => query.refetch()}>Retry</button>
        </p>
      )}
      {query.isLoading && <p role="status">Loading connections…</p>}
      {!rows.length && !query.error && !query.isLoading && (
        <div className="panel text-center">
          <UsersRound className="mx-auto mb-3 text-teal-700" />
          <h2>
            {filter === "ALL"
              ? "No connections yet"
              : "No matching connections"}
          </h2>
          <p>
            {filter === "ALL"
              ? "Send your first invitation above."
              : "Try another filter."}
          </p>
        </div>
      )}
      {rows.map((pair) => (
        <article className="panel person" key={pair.id}>
          <div className="flex items-center gap-3 min-w-0">
            <span className="initial" aria-hidden="true">
              {Array.from(pair.otherUser.displayName)[0]?.toUpperCase()}
            </span>
            <div className="min-w-0">
              <h2>
                {id ? (
                  pair.otherUser.displayName
                ) : (
                  <Link to={"/connections/" + pair.id}>
                    {pair.otherUser.displayName}
                    <ChevronRight size={16} />
                  </Link>
                )}
              </h2>
              <p>{description(pair)}</p>
              {id && (
                <p>
                  Updated{" "}
                  {new Date(pair.updatedAt).toLocaleDateString("en-IN", {
                    timeZone: "Asia/Kolkata",
                    dateStyle: "medium",
                  })}
                </p>
              )}
            </div>
          </div>
          <fieldset
            disabled={busy}
            aria-label={"Actions for " + pair.otherUser.displayName}
          >
            {actions(pair)}
          </fieldset>
        </article>
      ))}
      {id &&
        detail.data &&
        ["ACCEPTED", "REMOVED"].includes(detail.data.status) && (
          <PairBalance id={detail.data.id} userId={userId} />
        )}
      {!id && list.hasNextPage && (
        <button disabled={list.isFetching} onClick={() => list.fetchNextPage()}>
          Load more
        </button>
      )}
    </div>
  );
}
