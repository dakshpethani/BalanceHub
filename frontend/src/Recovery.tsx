import { useEffect, useRef, useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { ApiError, getJson } from "./api/client";
import { useDeliveryMode } from "./api/delivery";

const titles = {
  request: "Forgot password?",
  reset: "Reset password",
  done: "Password reset",
};

export function Recovery() {
  const delivery = useDeliveryMode();
  const navigate = useNavigate();
  const back = () => navigate("/login", { replace: true });
  if (delivery.data === "test" || delivery.data === "email")
    return (
      <RecoveryForm
        key={delivery.data}
        sandbox={delivery.data === "test"}
        back={back}
        checkMode={async () => {
          const current = await delivery.refetch();
          return current.isSuccess && current.data === delivery.data;
        }}
      />
    );

  return (
    <section className="panel account">
      <h1>Forgot password?</h1>
      <p role="status">
        {delivery.isPending
          ? "Checking recovery options…"
          : delivery.isError
            ? "We couldn’t check recovery options. Check your connection and try again."
            : "Password recovery is unavailable on this server."}
      </p>
      <div className="auth-actions">
        {!delivery.isPending && (
          <button
            className="action"
            disabled={delivery.isFetching}
            onClick={() => void delivery.refetch()}
          >
            Try again
          </button>
        )}
        <button className="auth-back" onClick={back}>
          Back to sign in
        </button>
      </div>
    </section>
  );
}

function RecoveryForm({
  sandbox,
  back,
  checkMode,
}: {
  sandbox: boolean;
  back: () => void;
  checkMode: () => Promise<boolean>;
}) {
  const [step, setStep] = useState<keyof typeof titles>("request");
  const [email, setEmail] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [pending, setPending] = useState<"send" | "reset" | null>(null);
  const [until, setUntil] = useState(0);
  const [seconds, setSeconds] = useState(0);
  const heading = useRef<HTMLHeadingElement>(null);
  const code = useRef<HTMLInputElement>(null);
  const locked = useRef(false);
  const busy = pending !== null;

  useEffect(() => {
    heading.current?.focus();
    window.scrollTo(0, 0);
  }, [step]);
  useEffect(() => {
    if (!until) return;
    const timer = window.setInterval(() => {
      const left = Math.max(0, Math.ceil((until - Date.now()) / 1000));
      setSeconds(left);
      if (!left) window.clearInterval(timer);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [until]);

  async function send() {
    if (locked.current || Date.now() < until) return;
    const address = email.trim();
    locked.current = true;
    setPending("send");
    setError("");
    try {
      // A long-open tab may now point at a different API. Never carry an
      // address from one delivery mode into a request in another.
      if (!(await checkMode())) {
        setError("We couldn’t confirm the recovery options. Please try again.");
        return;
      }
      if (
        sandbox &&
        !/^[a-z0-9][a-z0-9._+-]{0,63}@example[.]test$/i.test(address)
      ) {
        setError("Use an @example.test address for this test inbox.");
        return;
      }
      await getJson("/auth/recovery/request", undefined, "POST", {
        email: address,
      });
      if (code.current) code.current.value = "";
      setMessage(
        sandbox
          ? "If eligible, check the test inbox for the latest code. It expires in 15 minutes."
          : "If this address is registered, check your inbox and spam folder. The latest code expires in 15 minutes.",
      );
      setUntil(Date.now() + 60000);
      setSeconds(60);
      setStep("reset");
      code.current?.focus();
    } catch (e) {
      setError(
        e instanceof ApiError && e.status === 429
          ? "Too many attempts. Try again in 15 minutes."
          : "We couldn’t request a code. Check your connection and try again.",
      );
    } finally {
      locked.current = false;
      setPending(null);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (locked.current) return;
    if (step === "request") return send();
    const data = new FormData(event.currentTarget);
    const password = String(data.get("password") ?? "");
    const recovery = String(data.get("code") ?? "").trim();
    if (!/^[A-Za-z0-9_-]{43}$/.test(recovery))
      return setError("Enter the complete recovery code from your email.");
    if (
      !password.trim() ||
      [...password].length < 12 ||
      new TextEncoder().encode(password).length > 72
    )
      return setError("Use at least 12 characters and at most 72 UTF-8 bytes.");
    if (password !== data.get("confirm"))
      return setError(
        "The passwords don’t match. Enter the same password in both fields.",
      );
    locked.current = true;
    setPending("reset");
    setError("");
    try {
      await getJson("/auth/recovery/confirm", undefined, "POST", {
        code: recovery,
        password,
      });
      setEmail("");
      setUntil(0);
      setStep("done");
    } catch (e) {
      setError(
        e instanceof ApiError && e.status === 429
          ? "Too many attempts. Try again in 15 minutes."
          : e instanceof ApiError && e.status === 400
            ? "This code is invalid or expired. Check the latest code or request another."
            : "We couldn’t confirm the reset. Check your connection and try signing in.",
      );
    } finally {
      locked.current = false;
      setPending(null);
    }
  }

  return (
    <section className="panel account">
      <h1 tabIndex={-1} ref={heading}>
        {titles[step]}
      </h1>
      {step === "done" ? (
        <>
          <p role="status">
            Your password has been changed. Your previous sessions are signed
            out. Sign in with your new password.
          </p>
          <button className="action" onClick={back}>
            Return to sign in
          </button>
        </>
      ) : (
        <form key={step} onSubmit={submit} aria-busy={busy}>
          {step === "request" ? (
            <>
              {sandbox ? (
                <p>
                  This test inbox only accepts @example.test addresses. It
                  cannot send email.
                  {window.location.origin === "http://127.0.0.1:5196" && (
                    <>
                      {" "}
                      <a
                        className="forgot-link"
                        href="http://127.0.0.1:5173/login/recovery"
                        referrerPolicy="no-referrer"
                      >
                        Open recovery for registered email
                      </a>
                    </>
                  )}
                </p>
              ) : (
                <p>
                  Enter the email address you used to create your BalanceHub
                  account.
                </p>
              )}
              <label>
                Registered email address
                <input
                  type="email"
                  autoComplete="email"
                  required
                  maxLength={254}
                  value={email}
                  readOnly={busy}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </label>
            </>
          ) : (
            <>
              <p role="status">{message}</p>
              <label>
                Recovery code
                <input
                  ref={code}
                  name="code"
                  type="password"
                  autoComplete="one-time-code"
                  autoCapitalize="none"
                  spellCheck={false}
                  readOnly={busy}
                  required
                />
              </label>
              <label>
                New password
                <input
                  type="password"
                  name="password"
                  autoComplete="new-password"
                  aria-describedby="new-password-note"
                  readOnly={busy}
                  required
                />
              </label>
              <p id="new-password-note">
                At least 12 characters, up to 72 UTF-8 bytes.
              </p>
              <label>
                Confirm new password
                <input
                  type="password"
                  name="confirm"
                  autoComplete="new-password"
                  readOnly={busy}
                  required
                />
              </label>
            </>
          )}
          {error && <p role="alert">{error}</p>}
          <div className="auth-actions">
            <button className="action" disabled={busy}>
              {step === "request"
                ? busy
                  ? "Sending…"
                  : "Send recovery code"
                : pending === "reset"
                  ? "Resetting…"
                  : "Reset password"}
            </button>
            {step === "request" && !sandbox && (
              <button
                type="button"
                className="auth-secondary"
                disabled={busy}
                onClick={() => {
                  setEmail("");
                  setError("");
                  setMessage(
                    "Use the latest code from “Reset your BalanceHub password” within 15 minutes. Email verification codes won’t work here.",
                  );
                  setStep("reset");
                }}
              >
                I already have a recovery code
              </button>
            )}
            {step === "reset" && email && (
              <button
                className="auth-secondary"
                type="button"
                onClick={send}
                disabled={busy || seconds > 0}
              >
                {pending === "send" ? "Sending…" : "Request another code"}
                {seconds > 0 && " (" + seconds + "s)"}
              </button>
            )}
            <button
              type="button"
              className="auth-back"
              onClick={back}
              disabled={busy}
            >
              {step === "request" ? "Back to sign in" : "Cancel"}
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
