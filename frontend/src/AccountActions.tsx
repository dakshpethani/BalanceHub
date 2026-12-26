import { useState, type FormEvent } from "react";
import { authorized } from "./api/session";
import { ApiError, getJson } from "./api/client";

export function AccountActions({
  signedIn,
  verified,
  refresh,
}: {
  signedIn: boolean;
  verified: boolean;
  refresh: () => void;
}) {
  const local = import.meta.env.VITE_LOCAL_INBOX === "true";
  const [open, setOpen] = useState(false);
  const [sent, setSent] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  if (verified) return <p>Email verified</p>;
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = new FormData(form);
    setBusy(true);
    setMessage("");
    try {
      if (!sent) {
        if (signedIn) await authorized("/users/me/verification", "POST");
        else
          await getJson("/auth/recovery/request", undefined, "POST", {
            email: fields.get("address"),
          });
        setSent(true);
        setMessage(
          local
            ? "If eligible, your code is in the local test inbox. It expires in 15 minutes."
            : "If eligible, check your email for a code. It expires in 15 minutes. Use only the latest code.",
        );
      } else {
        const code = fields.get("code");
        if (signedIn) {
          await authorized("/users/me/verification/confirm", "POST", { code });
          refresh();
        } else {
          const password = String(fields.get("replacement"));
          if (new TextEncoder().encode(password).length > 72) {
            setMessage("Choose a password of at most 72 bytes.");
            return;
          }
          await getJson("/auth/recovery/confirm", undefined, "POST", {
            code,
            password,
          });
        }
        form.reset();
        setSent(false);
        setOpen(false);
        setMessage(
          signedIn
            ? "Email verified"
            : "Password changed. Sign in with your new password.",
        );
      }
    } catch (error) {
      setMessage(
        error instanceof ApiError && error.status === 429
          ? "Too many attempts. Try again later."
          : sent
            ? "Check your details or request a fresh code."
            : "Could not request a code. Try again later.",
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <>
      <button
        type="button"
        disabled={busy}
        aria-expanded={open}
        onClick={() => {
          setOpen(!open);
          setSent(false);
          setMessage("");
        }}
      >
        {open ? "Cancel" : signedIn ? "Verify email" : "Forgot password?"}
      </button>
      {open && (
        <form onSubmit={submit}>
          {local && <p>Local sandbox only. Use an @example.test account.</p>}
          {!sent && !signedIn && (
            <label>
              Recovery address
              <input
                name="address"
                type="email"
                required
                autoComplete="email"
              />
            </label>
          )}
          {sent && (
            <>
              <label>
                Confirmation code
                <input
                  type="password"
                  name="code"
                  required
                  autoComplete="off"
                  minLength={43}
                  maxLength={43}
                />
              </label>
              {!signedIn && (
                <label>
                  New password
                  <input
                    type="password"
                    name="replacement"
                    required
                    autoComplete="new-password"
                    minLength={12}
                    maxLength={72}
                  />
                </label>
              )}
            </>
          )}
          <button disabled={busy}>
            {!sent
              ? "Request code"
              : signedIn
                ? "Confirm email"
                : "Reset password"}
          </button>
          {sent && (
            <button
              type="button"
              disabled={busy}
              onClick={() => {
                setSent(false);
                setMessage("");
              }}
            >
              Request another code
            </button>
          )}
        </form>
      )}
      {message && <p role="status">{message}</p>}
    </>
  );
}
