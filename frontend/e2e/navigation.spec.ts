import { expect, test } from "@playwright/test";

for (const width of [320, 375, 768, 1440]) {
  test("preview navigation at " + width, async ({ page }) => {
    await page.route("**/api/v1/auth/refresh", (route) =>
      route.fulfill({ status: 401, json: { code: "UNAUTHENTICATED" } }),
    );
    await page.setViewportSize({ width, height: 800 });
    await page.goto("/");
    await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible();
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
