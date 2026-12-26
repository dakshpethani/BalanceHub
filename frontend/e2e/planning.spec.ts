import { test, expect } from "@playwright/test";

test.skip(
  process.env.BALANCEHUB_ISOLATED_TEST !== "true" ||
    !process.env.BALANCEHUB_API_TARGET,
  "Disposable PostgreSQL required",
);
test("manual bank funds, monthly plan, single posting and filtered CSV", async ({
  page,
}) => {
  test.setTimeout(90000);
  await page.setViewportSize({ width: 360, height: 780 });
  await page.goto("/register");
  const email = "budget@example.test",
    password = "synthetic-planning-password";
  await page.getByLabel("Display name").fill("Budget tester");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toContainText("Account created");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText(email)).toBeVisible();
  await page.goto("/wallet/OPENING");
  await page.getByLabel("Amount in rupees").fill("5000");
  await page.getByLabel("Fund source").selectOption("BANK");
  await page.getByText("Review entry").click();
  await page.getByText("Save entry").click();
  await expect(page).toHaveURL(/\/wallet$/);
  await page.getByRole("navigation").getByText("Budget").click();
  await page.getByText("Set limits and allowance").click();
  await page.getByLabel("Limit in rupees").fill("3000");
  await page.getByRole("button", { name: "Save limit" }).click();
  await expect(page.locator("progress")).toBeVisible();
  await page.getByText("Add planned expense or template").click();
  await page.getByLabel("Description").fill("Mess fees");
  await page.getByLabel("Cost in rupees").fill("600");
  await page.getByLabel("Schedule").selectOption("MONTHLY");
  await page.getByRole("button", { name: "Save plan" }).click();
  await page.getByRole("button", { name: "Review", exact: true }).click();
  await page.getByRole("button", { name: "Record expense" }).click();
  await expect(page.getByText(/20% of/)).toBeVisible();
  await expect(
    page.getByRole("button", { name: "Review", exact: true }),
  ).toHaveCount(0);
  await page.getByLabel("Filter by category").selectOption("FOOD");
  const file = page.waitForEvent("download");
  await page.getByRole("button", { name: "Export filtered CSV" }).click();
  expect((await file).suggestedFilename()).toMatch(/^balancehub-.*\.csv$/);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBe(true);
});
