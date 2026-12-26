import { afterEach, expect, it, vi } from "vitest";
import {
  authorized,
  client,
  currentUser,
  login,
  logout,
  refresh,
} from "./session";

afterEach(async () => {
  vi.stubGlobal("fetch", async () => new Response(null, { status: 204 }));
  if (currentUser()) await logout();
  client.clear();
  vi.unstubAllGlobals();
});

const grant = (id: string, accessToken: string) =>
  Response.json({
    user: { id, displayName: "Pilot", email: id + "@example.test" },
    accessToken,
  });

it("restores a single session for simultaneous refresh calls", async () => {
  const request = vi.fn(async () => grant("one", "fresh"));
  vi.stubGlobal("fetch", request);
  await Promise.all([refresh(), refresh(), refresh()]);
  expect(request).toHaveBeenCalledTimes(1);
  expect(currentUser()?.id).toBe("one");
});

it("retains the key and exact body on the single retry after token expiry", async () => {
  const request = vi
    .fn()
    .mockResolvedValueOnce(grant("one", "old"))
    .mockResolvedValueOnce(Response.json({}, { status: 401 }))
    .mockResolvedValueOnce(grant("one", "new"))
    .mockResolvedValueOnce(Response.json({}, { status: 401 }));
  vi.stubGlobal("fetch", request);
  await refresh();
  const body = { amountPaise: "12345", currency: "INR" };
  await expect(
    authorized("/settlements", "POST", body, "pilot-key"),
  ).rejects.toMatchObject({ status: 401 });
  expect(request).toHaveBeenCalledTimes(4);
  for (const [index, token] of [
    [1, "old"],
    [3, "new"],
  ] as const) {
    const options = request.mock.calls[index]![1] as RequestInit;
    const headers = new Headers(options.headers);
    expect(headers.get("Authorization")).toBe("Bearer " + token);
    expect(headers.get("Idempotency-Key")).toBe("pilot-key");
    expect(options.body).toBe(JSON.stringify(body));
  }
});

it("never forwards a payment after refresh changes accounts", async () => {
  const request = vi
    .fn()
    .mockResolvedValueOnce(grant("one", "old"))
    .mockResolvedValueOnce(Response.json({}, { status: 401 }))
    .mockResolvedValueOnce(grant("two", "other"));
  vi.stubGlobal("fetch", request);
  await refresh();
  client.setQueryData(["wallet", "one"], { balancePaise: "100" });
  await expect(
    authorized("/settlements", "POST", {}, "pilot-key"),
  ).rejects.toMatchObject({ status: 401 });
  expect(currentUser()?.id).toBe("two");
  expect(client.getQueryCache().getAll()).toHaveLength(0);
  expect(request).toHaveBeenCalledTimes(3);
});

it("clears the previous session when its refresh is revoked", async () => {
  const request = vi
    .fn()
    .mockResolvedValueOnce(grant("one", "old"))
    .mockResolvedValueOnce(Response.json({}, { status: 401 }));
  vi.stubGlobal("fetch", request);
  await refresh();
  client.setQueryData(["expenses", "one"], ["private"]);
  await expect(refresh()).rejects.toMatchObject({ status: 401 });
  expect(currentUser()).toBeNull();
  expect(client.getQueryCache().getAll()).toHaveLength(0);
});

it("shares a refresh across concurrent reads and clears private queries on logout", async () => {
  const user = { id: "one", displayName: "Pilot", email: "one@example.test" };
  let rotations = 0;
  const request = vi.fn(async (url: string, options: RequestInit) => {
    if (url.endsWith("/auth/login"))
      return Response.json({ user, accessToken: "first" });
    if (url.endsWith("/auth/refresh")) {
      rotations++;
      return Response.json({ user, accessToken: "second" });
    }
    if (url.endsWith("/auth/logout"))
      return new Response(null, { status: 204 });
    if (new Headers(options.headers).get("Authorization") !== "Bearer second")
      return Response.json({ code: "UNAUTHENTICATED" }, { status: 401 });
    return Response.json({ balancePaise: "12345" });
  });
  vi.stubGlobal("fetch", request);
  vi.stubGlobal("navigator", { onLine: true });
  await login(user.email, "synthetic-test-password");
  const results = await Promise.all([
    authorized("/wallet"),
    authorized("/dashboard"),
    authorized("/connections"),
  ]);
  expect(rotations).toBe(1);
  expect(results).toEqual(Array(3).fill({ balancePaise: "12345" }));
  client.setQueryData(["wallet", user.id], results[0]);
  client.setQueryData(["notifications", user.id], { count: 1 });
  await logout();
  expect(currentUser()).toBeNull();
  expect(client.getQueryCache().getAll()).toHaveLength(0);
  await expect(authorized("/wallet")).rejects.toMatchObject({ status: 401 });
});
