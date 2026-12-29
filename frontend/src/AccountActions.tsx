import { useEffect, useRef, useState, type FormEvent } from "react";
import { authorized } from "./api/session";
import { ApiError } from "./api/client";
import { useDeliveryMode } from "./api/delivery";

export function AccountActions({
  verified,
  refresh,
}: {
  verified: boolean;
  refresh: () => void;
}) {
  const delivery = useDeliveryMode();
  if (delivery.data === "disabled") return null;
  if (delivery.isPending) return <p>Checking verification options…</p>;
  if (!delivery.data)
    return (
      <button type="button" onClick={() => void delivery.refetch()}>
        Retry verification options
      </button>
    );
  if (verified) return <p>Email verified</p>;
  return (
    <VerificationForm
      key={delivery.data}
      local={delivery.data === "test"}
      refresh={refresh}
    />
  );
}

function VerificationForm({
  local,
  refresh,
}: {
  local: boolean;
  refresh: () => void;
}) {
  const [busy, setBusy] = useState<"send" | "confirm" | null>(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [remaining, setRemaining] = useState(0);
  const input = useRef<HTMLInputElement>(null);
  const locked = useRef(false);
  const deadline = useRef(0);

  useEffect(() => {
    if (!remaining) return;
    const timer = window.setTimeout(
      () =>
        setRemaining(
          Math.max(0, Math.ceil((deadline.current - Date.now()) / 1000)),
        ),
      1000,
    );
    return () => window.clearTimeout(timer);
  }, [remaining]);

  function cooldown(seconds: number) {
    deadline.current = Date.now() + seconds * 1000;
    setRemaining(seconds);
  }

  async function perform(action: "send" | "confirm") {
    if (locked.current || (action === "send" && Date.now() < deadline.current))
      return;
    const code = input.current?.value.trim() ?? "";
    if (action === "confirm" && !/^[A-Za-z0-9_-]{43}$/.test(code)) {
      setError("Enter the complete verification code.");
      return;
    }
    locked.current = true;
    setBusy(action);
    setError("");
    setMessage("");
    try {
      if (action === "send") {
        await authorized("/users/me/verification", "POST");
        cooldown(60);
        if (input.current) {
          input.current.value = "";
          input.current.focus();
        }
        setMessage(
          local
            ? "If eligible, your code is in the local test inbox. It expires in 15 minutes."
            : "Check your inbox and spam folder. Use the latest code within 15 minutes. Requests within a minute use the same code.",
        );
      } else {
        await authorized("/users/me/verification/confirm", "POST", { code });
        if (input.current) input.current.value = "";
        setMessage("Email verified");
        refresh();
      }
    } catch (e) {
      if (e instanceof ApiError && e.status === 429) cooldown(900);
      setError(
        e instanceof ApiError && e.status === 429
          ? "Too many attempts. Try again in 15 minutes."
          : e instanceof ApiError && e.status === 401
            ? "Your session expired. Sign in again."
            : e instanceof ApiError && e.status === 400 && action === "confirm"
              ? "This verification code is invalid or expired. Use the latest code or request a new one."
              : action === "send"
                ? "We couldn’t request a verification code. Please try again."
                : "We couldn’t verify your email. Check your connection and try again.",
      );
    } finally {
      locked.current = false;
      setBusy(null);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void perform("confirm");
  }
  return (
    <form onSubmit={submit} aria-busy={!!busy}>
      <p id="verification-help">
        {local
          ? "Use the local test inbox."
          : "Use the latest code from “Welcome to BalanceHub | Verify your email”. Password reset codes won’t work here. If you need a code, select Send verification code."}
      </p>
      <label>
        Verification code
        <input
          ref={input}
          type="password"
          required
          autoComplete="one-time-code"
          aria-describedby="verification-help"
          autoCapitalize="none"
          spellCheck={false}
          readOnly={!!busy}
        />
      </label>
      {error && <p role="alert">{error}</p>}
      {message && <p role="status">{message}</p>}
      <div className="auth-actions">
        <button className="action" disabled={!!busy}>
          {busy === "confirm" ? "Verifying…" : "Confirm email"}
        </button>
        <button
          className="auth-secondary"
          type="button"
          disabled={!!busy || remaining > 0}
          onClick={() => void perform("send")}
        >
          {busy === "send"
            ? "Requesting…"
            : remaining
              ? "Resend code (" + remaining + "s)"
              : "Send verification code"}
        </button>
      </div>
    </form>
  );
}
