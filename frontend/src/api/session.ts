import { QueryClient } from "@tanstack/react-query";
import { ApiError, getJson } from "./client";

export const client = new QueryClient({
  // Never pause a write for automatic replay on reconnect. The HTTP client
  // rejects offline writes immediately, even if a click races the banner.
  defaultOptions: {
    queries: { retry: false },
    mutations: { networkMode: "always", retry: false },
  },
});
export type User = {
  id: string;
  email: string;
  displayName: string;
  emailVerified?: boolean;
  verificationRequired?: boolean;
};
type Grant = { accessToken: string; user: User };
let session: Grant | null = null;
let pending: Promise<void> | undefined;
const listeners = new Set<() => void>();
export const currentUser = () => session?.user ?? null;
export function subscribe(fn: () => void) {
  listeners.add(fn);
  return () => {
    listeners.delete(fn);
  };
}

function update(next: Grant | null) {
  if (!next || next.user.id !== session?.user.id) client.clear();
  session = next;
  listeners.forEach((fn) => fn());
}

function exclusive<T>(run: () => Promise<T>) {
  return navigator.locks
    ? navigator.locks.request("balancehub-session", run)
    : run();
}

export function refresh() {
  pending ??= exclusive(async () => {
    try {
      update((await getJson("/auth/refresh", undefined, "POST")) as Grant);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) update(null);
      throw error;
    }
  }).finally(() => {
    pending = undefined;
  });
  return pending;
}

export function login(email: string, password: string) {
  return exclusive(async () =>
    update(
      (await getJson("/auth/login", undefined, "POST", {
        email,
        password,
      })) as Grant,
    ),
  );
}

export function logout() {
  return exclusive(async () => {
    await getJson("/auth/logout", undefined, "POST");
    update(null);
  });
}

export async function authorized<T>(
  path: `/${string}`,
  method: "GET" | "POST" | "PATCH" = "GET",
  body?: unknown,
  idempotencyKey?: string,
): Promise<T> {
  const initial = session;
  if (!initial) throw new ApiError(401, "Sign in to continue.");
  const request = (token: string) =>
    getJson(path, undefined, method, body, token, idempotencyKey);
  let result: unknown;
  try {
    result = await request(initial.accessToken);
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401) throw error;
    if (initial === session) await refresh();
    if (session?.user.id !== initial.user.id) throw error;
    result = await request(session.accessToken);
  }
  if (session?.user.id !== initial.user.id)
    throw new ApiError(401, "Session changed. Reload this page.");
  return result as T;
}

export async function profile(displayName?: string) {
  const user = await authorized<User>(
    "/users/me",
    displayName === undefined ? "GET" : "PATCH",
    displayName === undefined ? undefined : { displayName },
  );
  if (session?.user.id !== user.id)
    throw new ApiError(401, "Session changed. Reload this page.");
  if (
    displayName !== undefined ||
    user.emailVerified !== session.user.emailVerified ||
    user.verificationRequired !== session.user.verificationRequired
  )
    update({ ...session, user });
  return user;
}
