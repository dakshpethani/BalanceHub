import { afterEach, expect, it, vi } from "vitest";
import { getJson } from "./client";

afterEach(() => {
  vi.unstubAllGlobals();
});

it("uses the same-origin API without caching or converting paise", async () => {
  const body = { amount: "9007199254740993" };
  const fetch = vi.fn().mockResolvedValue(Response.json(body));
  vi.stubGlobal("fetch", fetch);
  expect(await getJson("/item")).toEqual(body);
  expect(fetch).toHaveBeenCalledWith(
    "/api/v1/item",
    expect.objectContaining({ cache: "no-store" }),
  );
});

it.each([401, 403, 404, 409, 429, 500])(
  "handles %i without exposing raw detail",
  async (status) => {
    vi.stubGlobal("fetch", async () =>
      Response.json(
        { code: "ERROR", requestId: "abc", detail: "private" },
        { status },
      ),
    );
    await expect(getJson("/item")).rejects.toMatchObject({
      status,
      code: "ERROR",
      requestId: "abc",
      message: expect.not.stringContaining("private"),
    });
  },
);

it.each(["POST", "PATCH"] as const)(
  "blocks offline %s before fetch",
  async (method) => {
    const request = vi.fn();
    vi.stubGlobal("fetch", request);
    vi.stubGlobal("navigator", { onLine: false });
    await expect(
      getJson("/wallet/transactions", undefined, method, {}),
    ).rejects.toMatchObject({ code: "OFFLINE" });
    expect(request).not.toHaveBeenCalled();
  },
);

it("handles offline requests", async () => {
  vi.stubGlobal("fetch", vi.fn().mockRejectedValue(new TypeError()));
  await expect(getJson("/item")).rejects.toMatchObject({ status: 0 });
});

it("rejects HTML returned as a successful response", async () => {
  vi.stubGlobal("fetch", async () => new Response("<html>"));
  await expect(getJson("/item")).rejects.toThrow("Unexpected response");
});
