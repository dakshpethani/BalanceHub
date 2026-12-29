import { test, expect } from "@playwright/test";
test.skip(
  process.env.BALANCEHUB_ISOLATED_TEST !== "true" ||
    !process.env.BALANCEHUB_API_TARGET,
  "Run from the isolated backend browser suite",
);
test("account lifecycle against isolated PostgreSQL", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  const password = "synthetic-browser-password";
  const email = "browser@example.test";
  await page.goto("/register");
  await page.getByLabel("Display name").fill("Browser");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toContainText("Account created");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText(email)).toBeVisible();
  await page.getByLabel("Display name").fill("New name");
  await page.getByRole("button", { name: "Save changes" }).click();
  await expect(page.getByRole("status")).toHaveText("Profile saved.");
  await page.reload();
  await expect(page.getByLabel("Display name")).toHaveValue("New name");
  await page.goto("/notifications");
  const activityEmail = page.getByLabel("Email me activity updates");
  await expect(activityEmail).toBeEnabled();
  await expect(activityEmail).not.toBeChecked();
  await activityEmail.click();
  await expect(activityEmail).toBeChecked();
  await page.reload();
  await expect(activityEmail).toBeChecked();
  await activityEmail.click();
  await expect(activityEmail).not.toBeChecked();
  await page.goto("/profile");
  // Let the reload finish rotating its HttpOnly refresh cookie before navigating again.
  await expect(page.getByLabel("Display name")).toHaveValue("New name");
  expect(
    await page.evaluate(() => [
      localStorage.length,
      sessionStorage.length,
      document.cookie,
    ]),
  ).toEqual([0, 0, ""]);
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });
  await page.goto("/wallet/CASH_IN");
  await page.getByLabel("Amount in rupees").fill("123.45");
  await page.getByText("Review entry").click();
  const save = page.getByText("Save entry");
  await expect(save).toBeEnabled();
  let writes = 0;
  page.on("request", (request) => {
    if (
      request.url().endsWith("/wallet/transactions") &&
      request.method() === "POST"
    )
      writes++;
  });
  await page.context().setOffline(true);
  await expect(page.getByRole("alert")).toContainText("offline");
  await expect(save).toBeDisabled();
  await page.context().setOffline(false);
  await expect(save).toBeEnabled();
  await expect(page.getByText(/123\.45/)).toBeVisible();
  await page.goto("/");
  await expect(
    page.getByRole("region", { name: "Private wallet" }).locator("strong"),
  ).toHaveText("₹0.00");
  expect(writes).toBe(0);
  await page.goto("/profile");
  await page.getByRole("button", { name: "Sign out" }).click();
  await expect(page).toHaveURL(/login$/);
  await page.context().setOffline(true);
  await page.goto("/profile");
  await expect(page.getByRole("heading", { name: /offline/ })).toBeVisible();
  await expect(page.locator("body")).not.toContainText(email);
  await expect(page.locator("body")).not.toContainText("New name");
  await page.context().setOffline(false);
  await expect(page).toHaveURL(/login$/);
});
