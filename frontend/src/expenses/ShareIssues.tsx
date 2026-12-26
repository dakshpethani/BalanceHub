import { useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { authorized } from "../api/session";
import { ApiError } from "../api/client";
import { rupees } from "./money";

type Issue = {
  id: string;
  reason: string;
  status: string;
  createdAt: string;
  openedById?: string;
  requestedById?: string;
  dismissalRequestedById?: string;
};
type Intent = {
  path: `/${string}`;
  label: string;
  key: string;
  reason?: string;
};
type Props = {
  userId: string;
  share: { id: string; amountPaise: string; status: string };
  peer: string;
};

export function ShareIssues({ share, userId, peer }: Props) {
  const cache = useQueryClient();
  const [reason, setReason] = useState("");
  const [intent, setIntent] = useState<Intent>();
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [uncertain, setUncertain] = useState(false);
  const base = `/shares/${share.id}` as const;
  const query = useQuery({
    queryKey: ["issues", userId, share.id],
    queryFn: async () =>
      Promise.all([
        authorized<Issue[]>(`${base}/disputes`),
        authorized<Issue[]>(`${base}/corrections`),
      ]),
    refetchInterval: 20000,
  });
  const refresh = () =>
    Promise.all(
      [
        "issues",
        "expenses",
        "dashboard",
        "activity",
        "connections",
        "balance",
        "notifications",
        "settlements",
      ].map((name) => cache.invalidateQueries({ queryKey: [name, userId] })),
    );
  async function save() {
    if (!intent || busy) return;
    if (!navigator.onLine) {
      setError("Reconnect to confirm.");
      return;
    }
    setBusy(true);
    try {
      await authorized(
        intent.path,
        "POST",
        intent.reason ? { reason: intent.reason } : undefined,
        intent.key,
      );
      setIntent(undefined);
      setReason("");
      setUncertain(false);
      setError("");
      await refresh();
    } catch (e) {
      const unknown =
        !(e instanceof ApiError) || e.status < 400 || e.status >= 500;
      setUncertain(unknown);
      setError(
        unknown
          ? "Result unknown. Retry this same decision."
          : e.status === 409
            ? "This share or request has changed. Check its current status."
            : e.message,
      );
      if (!unknown) {
        setIntent(undefined);
        await refresh();
      }
    } finally {
      setBusy(false);
    }
  }
  function action(label: string, path: Intent["path"], create = false) {
    return (
      <button
        type="button"
        disabled={busy || (create && !reason.trim())}
        onClick={() => {
          setError("");
          setIntent({
            label,
            path,
            key: crypto.randomUUID(),
            reason: create ? reason.trim() : undefined,
          });
        }}
      >
        {label}
      </button>
    );
  }
  if (!query.data)
    return query.isError ? (
      <button onClick={() => query.refetch()}>Retry dispute history</button>
    ) : (
      <p>Checking share history…</p>
    );
  const [disputes, corrections] = query.data;
  const dispute = disputes.find((d) =>
    ["OPEN", "DISMISS_PENDING"].includes(d.status),
  );
  const pending = corrections.find((c) => c.status === "PENDING");
  const approved = share.status === "APPROVED";
  const history = [...disputes, ...corrections].sort((a, b) =>
    b.createdAt.localeCompare(a.createdAt),
  );
  return (
    <section className="decision" aria-label={"Share with " + peer}>
      <h3>
        Share with {peer} · {rupees(BigInt(share.amountPaise))}
      </h3>
      {history.map((item) => (
        <article key={item.id} className="my-3 border-l-2 border-teal-600 pl-3">
          <strong>
            {item.openedById ? "Dispute" : "Correction"} ·{" "}
            {item.status.replaceAll("_", " ")}
          </strong>
          <p>{item.reason}</p>
          <small>
            {(item.openedById ?? item.requestedById) === userId ? "You" : peer}{" "}
            · {new Date(item.createdAt).toLocaleString("en-IN")}
          </small>
        </article>
      ))}
      {error && <p role="alert">{error}</p>}
      {intent ? (
        <div>
          <p>
            {intent.label} with {peer}?
          </p>
          {intent.reason && <p>{intent.reason}</p>}
          <p>
            {intent.path.endsWith("/approve")
              ? "This reverses the entire posted share, even after settlement. Your balance may change direction. No wallet cash moves."
              : "Only an approved reversal changes shared debt. Your wallet stays unchanged."}
          </p>
          <div className="flex flex-wrap gap-3">
            <button className="action" disabled={busy} onClick={save}>
              {busy
                ? "Saving…"
                : uncertain
                  ? "Retry decision"
                  : "Confirm decision"}
            </button>
            {!uncertain && (
              <button disabled={busy} onClick={() => setIntent(undefined)}>
                Back
              </button>
            )}
          </div>
        </div>
      ) : (
        approved && (
          <>
            <div className="flex flex-wrap gap-3">
              {dispute?.status === "OPEN" &&
                action(
                  "Propose dismissal",
                  `/disputes/${dispute.id}/request-dismissal`,
                )}
              {dispute?.status === "DISMISS_PENDING" &&
                (dispute.dismissalRequestedById === userId ? (
                  <p>Waiting for {peer} to review dismissal.</p>
                ) : (
                  <>
                    {action(
                      "Accept dismissal",
                      `/disputes/${dispute.id}/accept-dismissal`,
                    )}
                    {action(
                      "Reject dismissal",
                      `/disputes/${dispute.id}/reject-dismissal`,
                    )}
                  </>
                ))}
              {pending &&
                (pending.requestedById === userId ? (
                  action("Cancel reversal", `/corrections/${pending.id}/cancel`)
                ) : (
                  <>
                    {action(
                      "Approve reversal",
                      `/corrections/${pending.id}/approve`,
                    )}
                    {action(
                      "Reject reversal",
                      `/corrections/${pending.id}/reject`,
                    )}
                  </>
                ))}
            </div>
            {(!pending || !dispute) && (
              <details>
                <summary className="cursor-pointer py-3 font-bold">
                  Report a problem
                </summary>
                <p>
                  A dispute flags the share. A reversal requires both people to
                  agree.
                </p>
                <label>
                  Reason shared with {peer}
                  <input
                    maxLength={300}
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                  />
                </label>
                <div className="flex flex-wrap gap-4">
                  {!dispute && action("Open dispute", `${base}/disputes`, true)}
                  {!pending &&
                    action("Request reversal", `${base}/corrections`, true)}
                </div>
              </details>
            )}
          </>
        )
      )}
    </section>
  );
}
