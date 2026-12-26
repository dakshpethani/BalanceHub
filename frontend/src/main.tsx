import {
  StrictMode,
  useEffect,
  useRef,
  useState,
  useSyncExternalStore,
} from "react";
import { Account } from "./Account";
import { InstallButton, useOnline } from "./Pwa";
import { Connections } from "./Connections";
import { SyncBadge, Notifications } from "./Notifications";
import { Budget } from "./Planning";
import { Calculator } from "lucide-react";
import { Wallet } from "./Wallet";
import { Dashboard, Activity } from "./Ledger";
import { Expenses } from "./expenses/Expenses";
import { Settlements } from "./settlements/Settlements";
import { client, currentUser, subscribe, refresh } from "./api/session";
import { createRoot } from "react-dom/client";
import {
  BrowserRouter,
  Link,
  NavLink,
  Route,
  Routes,
  useLocation,
} from "react-router-dom";
import { QueryClientProvider } from "@tanstack/react-query";
import {
  ArrowRight,
  ArrowLeft,
  ArrowUpRight,
  ArrowLeftRight,
  LayoutDashboard,
  UsersRound,
  History,
  Bell,
  CircleUserRound,
  ReceiptText,
  HandCoins,
  ShieldCheck,
} from "lucide-react";
import "@fontsource-variable/manrope/index.css";
import "./style.css";

const navigation = [
  { path: "/", title: "Overview", icon: LayoutDashboard },
  { path: "/budget", title: "Budget", icon: Calculator },
  {
    path: "/connections",
    title: "Connections",
    icon: UsersRound,
    description:
      "Invite someone by email. Once they accept, you can share expenses and see your history together.",
  },
  {
    path: "/activity",
    title: "Activity",
    icon: History,
    description:
      "Your expense approvals and confirmed settlements will appear here in chronological order.",
  },
  {
    path: "/notifications",
    title: "Notifications",
    icon: Bell,
    description:
      "Invitations, shares for review and requests to confirm a payment will appear here.",
  },
  {
    path: "/profile",
    title: "Profile",
    icon: CircleUserRound,
  },
];
const steps = [
  {
    path: "/connections",
    title: "Connect with friends",
    icon: UsersRound,
    summary: "Invite people you share costs with.",
  },
  {
    path: "/expenses/new",
    title: "Split an expense",
    icon: ReceiptText,
    summary: "Divide a bill equally or by amount.",
    description:
      "Choose accepted connections and assign shares. Each person reviews their own share before it counts toward their balance.",
  },
  {
    path: "/settlements/new",
    title: "Record a payment",
    icon: HandCoins,
    summary: "Track payments made outside the app.",
    description:
      "Pay the other person separately. The balance changes once they confirm receipt. BalanceHub never transfers money.",
  },
];
function Overview() {
  return (
    <>
      <section className="hero">
        <div>
          <h2>
            Shared expenses,
            <br />
            <span>clear balances.</span>
          </h2>
          <p>
            Keep track of what you owe and what’s owed to you, all in one place.
          </p>
          <Link className="action" to="/guide">
            How it works <ArrowRight size={18} />
          </Link>
        </div>
        <img src="/wallet.svg" alt="" />
      </section>
      <h2 className="mt-9 mb-4 text-xl font-extrabold">Getting started</h2>
      <div className="grid gap-4 lg:grid-cols-3">
        {steps.map(({ path, title, icon: Icon, summary }) => (
          <Link className="card" key={path} to={path}>
            <span className="tile">
              <Icon />
            </span>
            <ArrowUpRight
              className="absolute right-5 top-5 text-slate-500"
              size={19}
            />
            <div>
              <h3>{title}</h3>
              <p>{summary}</p>
            </div>
          </Link>
        ))}
      </div>
      <p className="note">
        <ShieldCheck size={20} />
        Pending shares don’t change balances. Payments happen outside
        BalanceHub.
      </p>
    </>
  );
}
function App() {
  const online = useOnline();
  const user = useSyncExternalStore(subscribe, currentUser);
  const [ready, setReady] = useState(false);
  useEffect(() => {
    if (!online) return;
    if (currentUser()) {
      void client.invalidateQueries();
      return;
    }
    refresh()
      .catch(() => {})
      .finally(() => setReady(true));
  }, [online]);
  const { pathname } = useLocation();
  const heading = useRef<HTMLHeadingElement>(null);
  const page = [...navigation, ...steps].find((item) => item.path === pathname);
  const title = pathname.startsWith("/wallet")
    ? "Personal wallet"
    : (page?.title ??
      (pathname === "/settlements"
        ? "Payments"
        : pathname.startsWith("/settlements/")
          ? "Payment details"
          : pathname === "/expenses"
            ? "Expenses"
            : pathname.startsWith("/expenses/")
              ? "Expense details"
              : pathname.startsWith("/connections/")
                ? "Connection"
                : pathname === "/register"
                  ? "Create account"
                  : pathname === "/login"
                    ? "Sign in"
                    : pathname === "/guide"
                      ? "How it works"
                      : "Page not found"));
  useEffect(() => {
    document.title =
      title + " · BalanceHub: Collaborative Expense Management System";
    heading.current?.focus();
    window.scrollTo(0, 0);
  }, [pathname, title]);
  if (user?.verificationRequired && !user.emailVerified)
    return (
      <main id="content">
        <h1>Verify your email</h1>
        <p>
          Verify your address to access balances, connections and financial
          activity.
        </p>
        {!online && <p role="alert">Reconnect to verify your email.</p>}
        <fieldset className="app-content" disabled={!online}>
          <Account key={user.id} user={user} />
        </fieldset>
      </main>
    );
  return (
    <>
      <a href="#content" className="skip-link">
        Skip to content
      </a>
      <header>
        <div className="brand-row">
          <Link className="brand" to="/">
            <span>
              <ArrowLeftRight size={23} />
            </span>
            BalanceHub
          </Link>
          {online && <InstallButton />}
        </div>
        <nav aria-label="Main">
          {navigation
            .filter((item) => user || item.path !== "/budget")
            .map(({ path, title, icon: Icon }) => (
              <NavLink key={path} to={path}>
                <span className="relative">
                  <Icon size={21} />
                  {user && path === "/notifications" && (
                    <SyncBadge key={user.id} userId={user.id} />
                  )}
                </span>
                {title}
              </NavLink>
            ))}
        </nav>
      </header>
      <main id="content" tabIndex={-1}>
        {!online && (
          <p className="offline-notice" role="alert">
            You’re offline. Balances may be out of date. Reconnect to make
            changes. Nothing will be sent automatically.
          </p>
        )}
        <div className="flex items-center justify-between mb-6">
          <h1 ref={heading} tabIndex={-1}>
            {title}
          </h1>
          <Link className="badge" to={user ? "/profile" : "/login"}>
            {user ? "My profile" : "Sign in"}
          </Link>
        </div>
        <fieldset className="app-content" disabled={!online} inert={!online}>
          <Routes>
            {user && (
              <Route
                path="/notifications"
                element={<Notifications key={user.id} userId={user.id} />}
              />
            )}
            {user && (
              <Route
                path="/wallet/:kind?"
                element={<Wallet key={user.id + pathname} userId={user.id} />}
              />
            )}
            <Route
              path="/settlements/:id?"
              element={
                !ready ? (
                  <p role="status">Checking session…</p>
                ) : user ? (
                  <Settlements key={user.id + pathname} userId={user.id} />
                ) : (
                  <section className="panel">
                    <h2>Sign in to view payments</h2>
                    <Link className="action mt-4" to="/login">
                      Sign in to continue
                    </Link>
                  </section>
                )
              }
            />
            <Route
              path="/expenses/:id?"
              element={
                !ready ? (
                  <p role="status">Checking session…</p>
                ) : user ? (
                  <Expenses key={user.id + pathname} user={user} />
                ) : (
                  <section className="panel">
                    <h2>Sign in to share expenses</h2>
                    <p>
                      Choose accepted connections and review the split before
                      sending.
                    </p>
                    <Link className="action mt-4" to="/login">
                      Sign in to continue
                    </Link>
                  </section>
                )
              }
            />
            <Route
              path="/connections/:id?"
              element={
                !ready ? (
                  <p role="status">Checking session…</p>
                ) : user ? (
                  <Connections key={user.id + pathname} userId={user.id} />
                ) : (
                  <section className="panel">
                    <h2>Connect with friends</h2>
                    <p>Sign in to invite people and respond to requests.</p>
                    <Link className="action mt-4" to="/login">
                      Sign in to continue
                    </Link>
                  </section>
                )
              }
            />
            {["/login", "/register", "/profile"].map((path) => (
              <Route
                key={path}
                path={path}
                element={
                  ready ? (
                    <Account key={path + user?.id} user={user} />
                  ) : (
                    <p role="status">Checking session…</p>
                  )
                }
              />
            ))}
            {user && (
              <Route
                path="/budget"
                element={<Budget key={user.id} userId={user.id} />}
              />
            )}
            <Route
              path="/"
              element={user ? <Dashboard userId={user.id} /> : <Overview />}
            />
            {user && (
              <Route path="/activity" element={<Activity userId={user.id} />} />
            )}
            <Route
              path="/guide"
              element={
                <ol className="grid gap-4">
                  {steps.map(({ title, path }, i) => (
                    <li key={path} className="panel">
                      <h2>
                        {i + 1}. {title}
                      </h2>
                      <p>
                        {
                          [...navigation, ...steps].find(
                            (item) => item.path === path,
                          )?.description
                        }
                      </p>
                    </li>
                  ))}
                </ol>
              }
            />
            <Route
              path="*"
              element={
                <section className="panel">
                  <h2>
                    {page ? "Feature preview" : "This page doesn’t exist."}
                  </h2>
                  <p>
                    {page?.description ??
                      "Check the address or return to the overview."}
                  </p>
                </section>
              }
            />
          </Routes>
        </fieldset>
        {pathname !== "/" && (
          <Link className="action mt-6" to="/">
            <ArrowLeft size={18} />
            Back to overview
          </Link>
        )}
      </main>
    </>
  );
}
createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={client}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);
