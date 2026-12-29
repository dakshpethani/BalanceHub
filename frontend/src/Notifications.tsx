import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { authorized } from "./api/session";

type Snapshot = { count: number; revision: string };
type Notice = {
  id: string;
  eventType: string;
  resourceType: string;
  resourceId: string;
  expenseId?: string;
  message: string;
  createdAt: string;
  readAt: string | null;
};
type Page = { items: Notice[]; nextCursor: string | null };

export function SyncBadge({ userId }: { userId: string }) {
  const cache = useQueryClient();
  const { data, error } = useQuery({
    queryKey: ["notifications", userId, "snapshot"],
    queryFn: () => authorized<Snapshot>("/notifications/unread-count"),
    refetchInterval: (q) => (q.state.error ? 10000 : 3000),
    refetchOnReconnect: "always",
    refetchOnWindowFocus: "always",
  });
  const revision = data?.revision;
  useEffect(() => {
    if (revision === undefined) return;
    // Also revalidate on first snapshot so a write during session restoration cannot be missed.
    for (const name of [
      "dashboard",
      "planning",
      "balance",
      "connections",
      "expenses",
      "settlements",
      "activity",
      "issues",
      "wallet",
    ])
      void cache.invalidateQueries({ queryKey: [name, userId] });
  }, [cache, userId, revision]);
  useEffect(() => {
    if (revision !== undefined)
      void cache.invalidateQueries({
        queryKey: ["notifications", userId, "list"],
      });
  }, [cache, userId, revision, data?.count]);
  return (
    <span aria-live="polite" className="sync-badge">
      {error
        ? "!"
        : data?.count
          ? data.count > 99
            ? "99+"
            : data.count
          : null}
      {error ? (
        <span className="sr-only">Updates delayed. Retrying.</span>
      ) : (
        !!data?.count && <span className="sr-only"> unread</span>
      )}
    </span>
  );
}

function destination(item: Notice) {
  if (item.resourceType === "BUDGET" || item.resourceType === "GROUP")
    return "/budget";
  if (item.resourceType === "SETTLEMENT")
    return "/settlements/" + item.resourceId;
  if (item.resourceType === "CONNECTION")
    return "/connections/" + item.resourceId;
  return "/expenses/" + (item.expenseId ?? item.resourceId);
}

function ActivityEmailSetting({ userId }: { userId: string }) {
  const cache = useQueryClient();
  const key = ["notifications", userId, "email-preferences"];
  const endpoint = "/notifications/email-preferences";
  const [saving, setSaving] = useState(false);
  const [failed, setFailed] = useState(false);
  const preference = useQuery({
    queryKey: key,
    queryFn: () => authorized<{ enabled: boolean }>(endpoint),
  });

  async function change(enabled: boolean) {
    setSaving(true);
    setFailed(false);
    try {
      const result = await authorized<{ enabled: boolean }>(endpoint, "PATCH", {
        enabled,
      });
      cache.setQueryData(key, result);
    } catch {
      setFailed(true);
      void preference.refetch();
    } finally {
      setSaving(false);
    }
  }
  return (
    <div>
      <label className="flex items-center gap-2">
        <input
          type="checkbox"
          checked={preference.data?.enabled ?? false}
          disabled={saving || !preference.data}
          onChange={(event) => void change(event.target.checked)}
        />
        Email me activity updates
      </label>
      <p>
        For verified addresses when email delivery is available. Account
        security emails are separate.
      </p>
      {preference.isError && (
        <button onClick={() => void preference.refetch()}>
          Retry loading email preference
        </button>
      )}
      {failed && (
        <p role="alert">Could not save your email preference. Please retry.</p>
      )}
    </div>
  );
}

export function Notifications({ userId }: { userId: string }) {
  const [unread, setUnread] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const cache = useQueryClient();
  const list = useInfiniteQuery({
    queryKey: ["notifications", userId, "list", unread],
    initialPageParam: "",
    queryFn: ({ pageParam }) =>
      authorized<Page>(
        `/notifications?unreadOnly=${unread}${pageParam ? "&cursor=" + encodeURIComponent(pageParam) : ""}`,
      ),
    getNextPageParam: (last) => last.nextCursor,
  });
  async function mark(id?: string) {
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      if (id) await authorized(`/notifications/${id}/read`, "PATCH");
      else await authorized("/notifications/read-all", "POST");
      await Promise.all(
        ["notifications", "dashboard"].map((name) =>
          cache.invalidateQueries({ queryKey: [name, userId] }),
        ),
      );
    } catch {
      setError("Unable to update notifications. Please retry.");
    } finally {
      setBusy(false);
    }
  }
  const items = list.data?.pages.flatMap((p) => p.items);
  return (
    <section className="panel ledger">
      <ActivityEmailSetting userId={userId} />
      <div className="flex flex-wrap justify-between gap-2">
        <label className="flex items-center gap-2">
          <input
            type="checkbox"
            checked={unread}
            onChange={(e) => setUnread(e.target.checked)}
          />
          Unread only
        </label>
        <button disabled={busy || !items?.length} onClick={() => mark()}>
          Mark all as read
        </button>
      </div>
      {error && <p role="alert">{error}</p>}
      {list.isPending && <p>Loading notifications…</p>}
      {items?.length === 0 && (
        <p>{unread ? "No unread notifications." : "No notifications yet."}</p>
      )}
      {items?.map((n) => (
        <article className="entry" key={n.id}>
          <div>
            <Link
              to={destination(n)}
              onClick={() => {
                if (!n.readAt) void mark(n.id);
              }}
            >
              {n.message}
            </Link>
            <time dateTime={n.createdAt}>
              {new Date(n.createdAt).toLocaleString("en-IN")}
            </time>
          </div>
          {!n.readAt && (
            <button disabled={busy} onClick={() => mark(n.id)}>
              Mark as read
            </button>
          )}
        </article>
      ))}
      {list.isError ? (
        <button onClick={() => list.refetch()}>Retry notifications</button>
      ) : (
        list.hasNextPage && (
          <button
            disabled={list.isFetching}
            onClick={() => list.fetchNextPage()}
          >
            Older notifications
          </button>
        )
      )}
    </section>
  );
}
