import { test, expect } from "@playwright/test";
import { readFile } from "node:fs/promises";
import { join } from "node:path";
const inbox = process.env.BALANCEHUB_TEST_INBOX;
test.skip(
  process.env.BALANCEHUB_ISOLATED_TEST !== "true" || !inbox,
  "Requires isolated backend inbox",
);

test("the same build follows the connected API and never submits across modes", async ({
  page,
}) => {
  let mode = "disabled";
  const submitted: unknown[] = [];
  await page.route("**/api/v1/auth/recovery/mode", async (route) => {
    expect(route.request().method()).toBe("POST");
    expect(route.request().headers()["x-balancehub"]).toBe("1");
    expect(route.request().postData()).toBeNull();
    await route.fulfill({ json: { mode } });
  });
  await page.route("**/api/v1/auth/recovery/request", async (route) => {
    submitted.push(route.request().postDataJSON());
    await route.fulfill({ status: 204 });
  });
  await page.goto("/login/recovery");
  await expect(page.getByRole("status")).toContainText("unavailable");
  await expect(page.locator("input")).toHaveCount(0);
  mode = "unexpected";
  const retry = page.getByRole("button", { name: "Try again" });
  await retry.click();
  await expect(page.getByRole("status")).toContainText("couldn’t check");
  mode = "test";
  await retry.click();
  const address = page.getByLabel("Registered email address");
  const send = page.getByRole("button", { name: "Send recovery code" });
  await expect(page.getByText(/cannot send email/)).toBeVisible();
  await address.fill("only@example.test");
  mode = "email";
  await send.click();
  await expect(address).toHaveValue("");
  expect(submitted).toEqual([]);
  await expect(page.getByText(/@example.test/)).toHaveCount(0);
  await address.fill("member+tag@example.org");
  await send.click();
  await expect(page.getByRole("status")).toContainText(
    "If this address is registered",
  );
  await expect(page.getByLabel("Recovery code", { exact: true })).toBeVisible();
  await page.reload();
  await page
    .getByRole("button", { name: "I already have a recovery code" })
    .click();
  await expect(page.getByLabel("Recovery code", { exact: true })).toBeVisible();
  await expect(page.getByText(/Request another code/)).toHaveCount(0);
  expect(submitted).toEqual([{ email: "member+tag@example.org" }]);
});

test("verify email and recover access", async ({ page }) => {
  const email = "recover-browser@example.test";
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true }).click();
  const signIn = async (password: string) => {
    await page.getByLabel("Email address", { exact: true }).fill(email);
    await page.getByLabel("Password", { exact: true }).fill(password);
    await button("Sign in");
    await expect(page.getByText(email)).toBeVisible();
  };
  async function enterCode(purpose: string) {
    await button("Send verification code");
    await expect(
      page.getByRole("button", { name: /Resend code/ }),
    ).toBeDisabled();
    await expect(page.getByText(/your code is in/)).toBeVisible();
    await page
      .getByLabel("Verification code")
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
  await enterCode("verify");
  await button("Confirm email");
  await expect(page.getByText("Email verified")).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Verify your email" }),
  ).toHaveCount(0);
  await button("Sign out");
  const forgot = page.getByRole("link", { name: "Forgot password?" });
  await expect(forgot).toBeVisible();
  await expect(page.getByRole("navigation")).toHaveCount(0);
  await forgot.click();
  await expect(page.locator("form")).toHaveCount(1);
  await expect(page.getByLabel("Password", { exact: true })).toHaveCount(0);
  await button("Back to sign in");
  await forgot.click();
  await page.setViewportSize({ width: 320, height: 720 });
  await page.clock.install();
  const address = page.getByLabel("Registered email address");
  await address.fill("outside@example.com");
  await button("Send recovery code");
  await expect(page.getByRole("alert")).toContainText("@example.test");
  await address.fill(email);
  await button("Send recovery code");
  const resend = page.getByRole("button", { name: /Request another code/ });
  await expect(resend).toBeDisabled();
  await expect(page.locator("form")).toHaveCount(1);
  await expect(page.getByRole("navigation")).toHaveCount(0);
  await expect(
    page.getByText("Local sandbox only.", { exact: false }),
  ).toHaveCount(0);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  await page.clock.fastForward(61000);
  await expect(resend).toBeEnabled();
  await resend.click();
  await expect(resend).toContainText("s)");
  await page
    .getByLabel("Recovery code")
    .fill(await readFile(join(inbox!, "reset-" + email), "utf8"));
  await page
    .getByLabel("New password", { exact: true })
    .fill("updated-test-password");
  await page.getByLabel("Confirm new password").fill("different-test-password");
  await button("Reset password");
  await expect(page.getByRole("alert")).toContainText("don’t match");
  await page.getByLabel("Confirm new password").fill("updated-test-password");
  await button("Reset password");
  await expect(page.getByRole("status")).toContainText(
    "password has been changed",
  );
  await expect(page.locator("form")).toHaveCount(0);
  await button("Return to sign in");
  await signIn("updated-test-password");
  await expect(page.getByText("Email verified")).toBeVisible();
});
