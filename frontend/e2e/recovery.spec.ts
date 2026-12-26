import { test, expect } from "@playwright/test";
import { readFile } from "node:fs/promises";
import { join } from "node:path";
const inbox = process.env.BALANCEHUB_TEST_INBOX;
test.skip(
  process.env.BALANCEHUB_ISOLATED_TEST !== "true" || !inbox,
  "Requires isolated backend inbox",
);
test("verify email and recover access", async ({ page }) => {
  const email = "recover-browser@example.test";
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true }).click();
  const signIn = async (password: string) => {
    await page.getByLabel("Email", { exact: true }).fill(email);
    await page.getByLabel("Password", { exact: true }).fill(password);
    await button("Sign in");
    await expect(page.getByText(email)).toBeVisible();
  };
  async function enterCode(purpose: string) {
    await button("Request code");
    await expect(page.getByText(/your code is in/)).toBeVisible();
    await page
      .getByLabel("Confirmation code")
      .fill(await readFile(join(inbox!, purpose + "-" + email), "utf8"));
  }
  // Simulate the SMTP policy flag in the local browser fixture. API enforcement
  // is tested independently against PostgreSQL and the private stack.
  await page.route(/\/api\/v1\/(auth\/login|users\/me)$/, async (route) => {
    const response = await route.fetch();
    if (!response.ok()) return route.fulfill({ response });
    const data = await response.json();
    (data.user ?? data).verificationRequired = true;
    await route.fulfill({ response, json: data });
  });
  await page.goto("/register");
  await page.getByLabel("Display name").fill("Recovery");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill("initial-test-password");
  await button("Create account");
  await expect(page.getByRole("status")).toContainText("Account created");
  await signIn("initial-test-password");
  await expect(
    page.getByRole("heading", { name: "Verify your email" }),
  ).toBeVisible();
  await button("Verify email");
  await enterCode("verify");
  await button("Confirm email");
  await expect(page.getByText("Email verified")).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Verify your email" }),
  ).toHaveCount(0);
  await button("Sign out");
  await button("Forgot password?");
  await page.getByLabel("Recovery address").fill(email);
  await enterCode("reset");
  await page.getByLabel("New password").fill("updated-test-password");
  await button("Reset password");
  await expect(page.getByText(/Password changed/)).toBeVisible();
  await signIn("updated-test-password");
  await expect(page.getByText("Email verified")).toBeVisible();
});
