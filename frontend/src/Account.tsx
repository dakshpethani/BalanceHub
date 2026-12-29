import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate, useLocation } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { ApiError, getJson } from "./api/client";
import { AccountActions } from "./AccountActions";
import { InstallHelp } from "./Pwa";
import { login, logout, profile, type User } from "./api/session";

export function Account({ user }: { user: User | null }) {
  const { pathname, state } = useLocation();
  const navigate = useNavigate();
  const register = pathname === "/register";
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [saved, setSaved] = useState(false);
  const me = useQuery({
    queryKey: ["profile", user?.id],
    enabled: !!user && pathname === "/profile",
    queryFn: () => profile(),
  });
  if (user && pathname !== "/profile")
    return <Navigate to="/profile" replace />;
  if (!user && pathname === "/profile") return <Navigate to="/login" replace />;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const fields = new FormData(event.currentTarget);
    const displayName = String(fields.get("displayName") ?? "").trim();
    const email = String(fields.get("email") ?? "").trim();
    const password = String(fields.get("password") ?? "");
    setError("");
    setSaved(false);
    if ((user || register) && !displayName) {
      setError("Enter a display name.");
      return;
    }
    if (
      !user &&
      ([...password].length < 12 ||
        new TextEncoder().encode(password).length > 72)
    ) {
      setError("Use at least 12 characters and at most 72 UTF-8 bytes.");
      return;
    }
    setBusy(true);
    try {
      if (user) {
        const updated = await profile(displayName);
        setSaved(updated.displayName === displayName);
      } else if (register) {
        await getJson("/auth/register", undefined, "POST", {
          email,
          password,
          displayName,
        });
        navigate("/login", { replace: true, state: { registered: true } });
      } else {
        await login(email, password);
        navigate("/profile", { replace: true });
      }
    } catch (e) {
      setError(
        e instanceof ApiError
          ? e.code === "INVALID_CREDENTIALS"
            ? "Incorrect email or password."
            : e.code === "EMAIL_IN_USE"
              ? "This email is already registered."
              : e.status === 400
                ? "Check the details and try again."
                : e.message
          : "Try again later.",
      );
    } finally {
      setBusy(false);
    }
  }
  const Heading = user ? "h2" : "h1";
  return (
    <section className="panel account">
      <Heading>
        {user
          ? "Your account"
          : register
            ? "Create your BalanceHub account"
            : "Welcome back"}
      </Heading>
      {!user && !register && state?.registered && (
        <p role="status">
          Account created. Sign in to continue. If verification is required, use
          the code sent to your registered address.
        </p>
      )}
      {user && <p>{user.email}</p>}
      {me.isError && (
        <button onClick={() => me.refetch()}>
          Couldn’t load profile. Retry
        </button>
      )}
      <form onSubmit={submit}>
        {(register || user) && (
          <label>
            Display name
            <input
              name="displayName"
              autoComplete="nickname"
              required
              maxLength={80}
              defaultValue={user?.displayName}
            />
          </label>
        )}
        {!user && (
          <>
            <label>
              Email address
              <input
                name="email"
                type="email"
                maxLength={254}
                autoComplete="username"
                required
              />
            </label>
            <label>
              Password
              <input
                name="password"
                type="password"
                autoComplete={register ? "new-password" : "current-password"}
                required
                aria-describedby={register ? "password-note" : undefined}
              />
            </label>
            {register ? (
              <p id="password-note">
                At least 12 characters, up to 72 UTF-8 bytes.
              </p>
            ) : (
              <Link className="forgot-link" to="/login/recovery">
                Forgot password?
              </Link>
            )}
          </>
        )}
        {error && <p role="alert">{error}</p>}
        {saved && <p role="status">Profile saved.</p>}
        <button className="action" disabled={busy}>
          {busy
            ? "Please wait…"
            : user
              ? "Save changes"
              : register
                ? "Create account"
                : "Sign in"}
        </button>
      </form>
      {user ? (
        <button
          disabled={busy}
          onClick={async () => {
            setBusy(true);
            try {
              await logout();
              navigate("/login", { replace: true });
            } catch {
              setError("Sign out failed. Check your connection and retry.");
            } finally {
              setBusy(false);
            }
          }}
        >
          Sign out
        </button>
      ) : (
        <Link className="auth-alternate" to={register ? "/login" : "/register"}>
          {register ? "Already registered? Sign in" : "Create an account"}
        </Link>
      )}
      {user && !register && (
        <AccountActions
          key={user?.id ?? "guest"}
          verified={!!me.data?.emailVerified}
          refresh={() => void me.refetch()}
        />
      )}
      {user && <InstallHelp />}
    </section>
  );
}
