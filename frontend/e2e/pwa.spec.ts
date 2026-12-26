import { test, expect } from "@playwright/test";

test("install assets, worker upgrade, public-only offline navigation and recovery", async ({
  page,
  context,
}) => {
  test.setTimeout(90000);
  await page.setViewportSize({ width: 320, height: 640 });
  await page.goto("/offline.html");
  const projectTitle = "BalanceHub: Collaborative Expense Management System";
  await expect(page).toHaveTitle("Offline · " + projectTitle);
  await page.evaluate(async () => {
    await caches.open("balancehub-shell-v0");
    await caches.open("unrelated");
  });
  await page.goto("/");
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });
  await page.waitForFunction(() => !!navigator.serviceWorker.controller);
  const metadata = await page.evaluate(async () => {
    const link = document.querySelector<HTMLLinkElement>(
      'link[rel="manifest"]',
    )!;
    const manifest = await (await fetch(link.href)).json();
    const icons = await Promise.all(
      manifest.icons.map(async (icon: { src: string; purpose?: string }) => {
        const image = new Image();
        image.src = icon.src;
        await image.decode();
        return [image.naturalWidth, image.naturalHeight, icon.purpose ?? "any"];
      }),
    );
    return {
      name: manifest.name,
      brand: manifest.short_name,
      display: manifest.display,
      url: manifest.start_url,
      icons,
    };
  });
  expect(metadata).toEqual({
    name: projectTitle,
    brand: "BalanceHub",
    display: "standalone",
    url: "/",
    icons: [
      [192, 192, "any"],
      [512, 512, "any"],
      [512, 512, "maskable"],
    ],
  });
  const cdp = await context.newCDPSession(page);
  await cdp.send("Page.enable");
  const parsed = await cdp.send("Page.getAppManifest");
  expect(parsed.errors).toEqual([]);
  await cdp.detach();
  // Headless Edge cannot accept an OS install. Exercise the event handoff
  // with a synthetic prompt and verify that the prompt is consumed once.
  await page.evaluate(() => {
    const event = Object.assign(
      new Event("beforeinstallprompt", { cancelable: true }),
      {
        prompt: async () => {
          document.body.dataset.prompted = "yes";
        },
      },
    );
    window.dispatchEvent(event);
  });
  const install = page.getByRole("button", { name: "Install app" });
  await install.click();
  await expect(page.locator("body")).toHaveAttribute("data-prompted", "yes");
  await expect(install).toHaveCount(0);
  await page.locator(".brand").focus();
  await page.keyboard.press("Shift+Tab");
  await expect(page.getByText("Skip to content")).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page.locator("#content")).toBeFocused();
  const boxes = await page
    .getByRole("navigation")
    .getByRole("link")
    .evaluateAll((nodes) => nodes.map((n) => [n.clientWidth, n.clientHeight]));
  for (const dims of boxes)
    expect(Math.min(...dims)).toBeGreaterThanOrEqual(44);
  await page.goto("/guide");
  await context.setOffline(true);
  await page.goto("/budget");
  await expect(page.getByRole("heading", { name: /offline/ })).toBeVisible();
  await page.goto("/settlements/private?from=notification");
  await expect(page.getByRole("heading", { name: /offline/ })).toBeVisible();
  await expect(page.locator("img")).toHaveJSProperty("naturalWidth", 192);
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("status")).toContainText("Still offline");
  expect(
    await page.evaluate(async () => {
      const failures = await Promise.all(
        [
          "/api/v1/dashboard",
          "/api/v1/auth/refresh",
          "/api/v1/wallet/transactions",
        ].map(async (path, i) => {
          try {
            await fetch(path, {
              method: i ? "POST" : "GET",
              cache: "no-store",
            });
            return false;
          } catch {
            return true;
          }
        }),
      );
      return failures;
    }),
  ).toEqual([true, true, true]);
  const cache = await page.evaluate(async () => {
    const names = await caches.keys();
    const keys = await (
      await caches.open(
        names.find((name) => name.startsWith("balancehub-shell-"))!,
      )
    ).keys();
    return { names, paths: keys.map((r) => new URL(r.url).pathname).sort() };
  });
  expect(cache.names).toContain("unrelated");
  expect(cache.names).not.toContain("balancehub-shell-v0");
  expect(cache.paths).toEqual([
    "/apple-touch-icon.png",
    "/icon-192.png",
    "/icon-512.png",
    "/manifest.webmanifest",
    "/maskable-512.png",
    "/offline.css",
    "/offline.html",
    "/offline.js",
  ]);
  await context.setOffline(false);
  await expect(
    page.getByRole("heading", { name: "Payment details" }),
  ).toBeVisible({ timeout: 10000 });
});
