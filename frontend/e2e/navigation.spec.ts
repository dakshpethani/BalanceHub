import { expect, test } from "@playwright/test";

test("public pages include readable HTML without scripts or a session", async ({
  browser,
}) => {
  const page = await browser.newPage({
    javaScriptEnabled: false,
    viewport: { width: 320, height: 710 },
  });
  try {
    for (const [path, title] of [
      ["/", "BalanceHub: Collaborative Expense Management System"],
      ["/privacy", "Privacy Policy"],
      ["/terms", "Terms of Service"],
    ] as const) {
      const response = await page.goto(path);
      expect(response?.status()).toBe(200);
      await expect(page.getByRole("heading", { level: 1 })).toHaveText(title);
      await expect(
        page
          .getByRole("contentinfo")
          .getByRole("link", { name: /BalanceHub Support/ }),
      ).toHaveAttribute("href", "mailto:cloudops.system@gmail.com");
      expect(
        await page.evaluate(() => document.documentElement.scrollWidth),
      ).toBe(320);
    }
  } finally {
    await page.close();
  }
});

test("privacy and terms remain public when the API is unreachable", async ({
  page,
}) => {
  await page.route("**/api/**", (route) => route.abort());
  await page.goto("/");
  await expect(page).toHaveTitle(
    "BalanceHub: Collaborative Expense Management System",
  );
  await expect(page.getByRole("link", { name: "Register" })).toHaveAttribute(
    "href",
    "/register",
  );
  await expect(page.getByRole("link", { name: "Sign in" })).toHaveAttribute(
    "href",
    "/login",
  );
  await page.getByRole("navigation").getByText("Privacy Policy").click();
  await expect(page).toHaveURL(/\/privacy$/);
  await expect(page.getByText("gmail.send", { exact: true })).toBeVisible();
  await page.getByRole("navigation").getByText("Terms of Service").click();
  await expect(page).toHaveURL(/\/terms$/);
  await expect(
    page.getByText("Payments happen outside BalanceHub"),
  ).toBeVisible();
});

for (const width of [320, 375, 768, 1440]) {
  test("preview navigation at " + width, async ({ page }) => {
    await page.route("**/api/v1/auth/refresh", (route) =>
      route.fulfill({ status: 401, json: { code: "UNAUTHENTICATED" } }),
    );
    await page.setViewportSize({ width, height: 800 });
    await page.goto("/");
    await expect(
      page.getByRole("heading", {
        name: "BalanceHub: Collaborative Expense Management System",
      }),
    ).toBeVisible();
    await page.evaluate(() => document.fonts.ready);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(width);
    await page.getByText("How it works").focus();
    await page.keyboard.press("Enter");
    await expect(page.getByRole("listitem")).toHaveCount(3);
    await page.getByText("Back to overview").click();
    await page.getByText("Split an expense").click();
    await expect(page.getByText("Sign in to share expenses")).toBeVisible();
    await page.getByRole("navigation").getByText("Connections").click();
    await expect(
      page.getByRole("heading", { name: "Connections" }),
    ).toBeFocused();
    await page.goto("/missing");
    await expect(page.getByText("Page not found")).toBeVisible();
  });
}
