import { test, expect, type Page } from "@playwright/test";

test.skip(
  process.env.BALANCEHUB_ISOLATED_TEST !== "true" ||
    !process.env.BALANCEHUB_API_TARGET,
  "Requires the isolated backend suite",
);

async function join(page: Page, name: string) {
  const email = name.toLowerCase() + "@example.test";
  const password = "synthetic-browser-password";
  await page.goto("/register");
  await page.getByLabel("Display name").fill(name);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toContainText("Account created");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText(email)).toBeVisible();
  await page.getByRole("navigation").getByText("Connections").click();
  await expect(page.getByText("No connections yet")).toBeVisible();
}

test("two people reconnect and share an expense despite a lost response", async ({
  page,
  browser,
  baseURL,
}) => {
  test.setTimeout(150000);
  await page.setViewportSize({ width: 320, height: 800 });
  const other = await browser.newPage({
    baseURL,
    viewport: { width: 375, height: 812 },
  });
  try {
    await join(page, "Sender");
    await join(other, "Recipient");
    const send = async () => {
      await page.getByLabel("Friend’s email").fill("recipient@example.test");
      await page.getByRole("button", { name: "Send invite" }).click();
      await expect(
        page.getByRole("button", { name: "Cancel request" }),
      ).toBeVisible();
    };
    await send();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(320);
    await other.reload();
    await expect(other.getByText("Incoming request")).toBeVisible();
    await other.getByRole("button", { name: "Accept", exact: true }).click();
    await expect(other.getByRole("button", { name: "Remove" })).toBeVisible();
    await page.reload();
    await page.getByRole("link", { name: "Recipient" }).click();
    await expect(page.getByText("Accepted", { exact: true })).toBeVisible();
    const pairUrl = page.url();
    await page.getByRole("button", { name: "Remove" }).click();
    await page.getByRole("button", { name: "Confirm removal" }).click();
    await expect(page.getByRole("article").getByText("Removed")).toBeVisible();
    await page.getByText("All connections").click();
    await send();
    await other.reload();
    await other.getByRole("button", { name: "Reject", exact: true }).click();
    await expect(
      other.getByRole("article").getByText("Rejected"),
    ).toBeVisible();
    await other.getByRole("link", { name: "Sender" }).click();
    await expect(other).toHaveURL(pairUrl);
    await page.goto("/connections");
    await send();
    await other.reload();
    await other.getByRole("button", { name: "Accept", exact: true }).click();
    await expect(other.getByRole("button", { name: "Remove" })).toBeVisible();
    await page.goto("/");
    const shared = page.getByRole("region", { name: "Shared balances" });
    await expect(shared.getByText("Net shared balance")).toBeVisible();
    await expect(shared.getByRole("heading")).toHaveText("₹0.00");
    const wallet = page.getByRole("region", { name: "Private wallet" });
    for (const [name, value] of [
      ["Add initial balance", "5000"],
      ["Cash In", "20"],
      ["Cash Out", "15"],
      ["Personal expense", "5"],
    ] as const) {
      await wallet.getByRole("link", { name }).click();
      await page.getByLabel("Amount in rupees").fill(value);
      await page.getByText("Review entry").click();
      await page.getByText("Save entry").click();
      await expect(
        page.getByRole("heading", { name: "Wallet history" }),
      ).toBeVisible();
      await page.goto("/");
    }
    await expect(wallet.getByText("₹5,000.00")).toBeVisible();
    await page.goto("/expenses/new");
    await page.getByLabel(/Deduct the full bill/).check();
    await page.getByLabel("Description").fill("Lunch");
    await page.getByLabel("Total paid").fill("100.01");
    await page.getByRole("checkbox", { name: "Recipient" }).check();
    await expect(page.getByText("₹50.01")).toBeVisible();
    await page.getByRole("button", { name: "Exact" }).click();
    await page.getByLabel("Amount for Include myself").fill("60");
    await page.getByLabel("Amount for Recipient").fill("40");
    await expect(
      page.getByRole("button", { name: "Review expense" }),
    ).toBeDisabled();
    await page.getByLabel("Amount for Recipient").fill("40.01");
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(320);
    await page.getByRole("button", { name: "Review expense" }).click();
    const keys: string[] = [];
    await page.route("**/api/v1/expenses", async (route) => {
      keys.push(route.request().headers()["idempotency-key"]!);
      if (keys.length === 1) {
        const response = await route.fetch();
        expect(response.status()).toBe(201);
        await route.abort();
      } else await route.continue();
    });
    await page.getByRole("button", { name: "Send for approval" }).click();
    await page.getByRole("button", { name: "Retry submission" }).click();
    await expect(page.getByText("You paid ₹100.01")).toBeVisible();
    const lunchUrl = page.url();
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBeTruthy();
    expect(keys[1]).toBe(keys[0]);
    await other.goto("/expenses");
    await expect(other.getByRole("link", { name: /Lunch/ })).toHaveCount(1);
    await other.getByRole("link", { name: /Lunch/ }).click();
    await expect(other.getByText("Pending approval")).toBeVisible();
    await expect(other.getByText("₹40.01")).toBeVisible();
    await expect(other.getByText(/100\.01|60\.00/)).toHaveCount(0);
    await expect(page.getByRole("button", { name: "Approve" })).toHaveCount(0);
    await expect(
      page.getByRole("button", { name: "Cancel share" }),
    ).toBeVisible();
    await expect(
      other.getByRole("button", { name: "Cancel share" }),
    ).toHaveCount(0);
    await other.getByRole("button", { name: "Approve" }).click();
    await other.getByRole("button", { name: "Confirm approval" }).click();
    await expect(other.getByText("APPROVED", { exact: true })).toBeVisible();
    await other.goto("/");
    await expect(other.getByText("−₹40.01", { exact: true })).toBeVisible();
    await page.goto("/");
    await expect(page.getByText("+₹40.01", { exact: true })).toBeVisible();
    await expect(wallet.getByText("₹4,899.99")).toBeVisible();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(320);
    await page.getByRole("link", { name: /Recipient.*Owes you/ }).click();
    await expect(
      page.getByRole("heading", { name: "Owes you ₹40.01" }),
    ).toBeVisible();
    await expect(page.getByText("Recipient approved a share")).toBeVisible();
    await other.getByRole("navigation").getByText("Activity").click();
    await expect(other.getByText("You approved a share")).toBeVisible();
    await page.unroute("**/api/v1/expenses");
    for (const decision of ["reject", "cancel"]) {
      await page.goto("/expenses/new");
      await page.getByLabel("Description").fill("Extra " + decision);
      await page.getByLabel("Total paid").fill("20");
      await page.getByRole("checkbox", { name: "Recipient" }).check();
      await page.getByRole("button", { name: "Review expense" }).click();
      await page.getByRole("button", { name: "Send for approval" }).click();
      await expect(
        page.getByRole("button", { name: "Cancel share" }),
      ).toBeVisible();
      if (decision === "reject") {
        await other.goto(page.url());
        await other.getByRole("button", { name: "Reject" }).click();
        await other.getByLabel(/Reason/).fill("Wrong bill");
        await other.getByRole("button", { name: "Confirm rejection" }).click();
        await expect(
          other.getByText("REJECTED", { exact: true }),
        ).toBeVisible();
      } else {
        await page.getByRole("button", { name: "Cancel share" }).click();
        await page
          .getByRole("button", { name: "Confirm cancellation" })
          .click();
        await expect(
          page.getByText("CANCELLED", { exact: true }),
        ).toBeVisible();
      }
    }
    await page.goto("/");
    await expect(page.getByText("+₹40.01", { exact: true })).toBeVisible();
    await page.goto(pairUrl);
    await expect(
      page.getByRole("link", { name: "Record a payment" }),
    ).toHaveCount(0);
    await other.goto(pairUrl);
    await other.getByRole("link", { name: "Record a payment" }).click();
    await expect(other.getByText(/Available to record/)).toContainText(
      "₹40.01",
    );
    await other.getByLabel("Amount paid").fill("40.02");
    await expect(
      other.getByRole("button", { name: "Review payment" }),
    ).toBeDisabled();
    await other.getByLabel("Amount paid").fill("40.01");
    await other.getByLabel(/Deduct this payment/).uncheck();
    await other.getByLabel("Payment method").selectOption("CASH");
    await other.getByRole("button", { name: "Review payment" }).click();
    await other.getByRole("button", { name: "Record payment" }).click();
    await expect(
      other.getByRole("button", { name: "Cancel payment" }),
    ).toBeVisible();
    await expect(
      other.getByRole("button", { name: "I received this payment" }),
    ).toHaveCount(0);
    await page.goto("/");
    await expect(page.getByText("+₹40.01", { exact: true })).toBeVisible();
    await expect(page.getByText("Payments pending: 1")).toBeVisible();
    await page.getByRole("link", { name: /Payment history/ }).click();
    await page.getByRole("link", { name: /Pending confirmation/ }).click();
    await expect(
      page.getByRole("button", { name: "Cancel payment" }),
    ).toHaveCount(0);
    await page.getByLabel(/Add receipt to my wallet/).check();
    await page.getByRole("button", { name: "I received this payment" }).click();
    await page.getByRole("button", { name: "Confirm receipt" }).click();
    await expect(
      page.getByRole("heading", { name: "₹40.01 · Confirmed" }),
    ).toBeVisible();
    await expect(page.getByText("Recorded in your wallet")).toBeVisible();
    await page.goto("/");
    await expect(wallet.getByText("₹4,940.00")).toBeVisible();
    await expect(shared.getByRole("heading")).toHaveText("₹0.00");
    for (const member of [page, other]) {
      await member.goto(pairUrl);
      await expect(
        member.getByRole("heading", { name: "Settled" }),
      ).toBeVisible();
      await expect(member.getByText(/confirmed a payment/)).toBeVisible();
      await expect(
        member.getByRole("link", { name: "Record a payment" }),
      ).toHaveCount(0);
      expect(
        await member.evaluate(
          () => document.documentElement.scrollWidth === innerWidth,
        ),
      ).toBe(true);
    }
    await other.goto(lunchUrl);
    await other.getByText("Report a problem").click();
    await other.getByLabel(/Reason shared with/).fill("Duplicate lunch");
    await other.getByRole("button", { name: "Open dispute" }).click();
    await other.getByRole("button", { name: "Confirm decision" }).click();
    await expect(other.getByText("Dispute · OPEN")).toBeVisible();
    await page.goto(lunchUrl);
    await expect(page.getByText("Duplicate lunch")).toBeVisible();
    await page.getByText("Report a problem").click();
    await page.getByLabel(/Reason shared with/).fill("Already paid");
    await page.getByRole("button", { name: "Request reversal" }).click();
    await page.getByRole("button", { name: "Confirm decision" }).click();
    await expect(page.getByText("Correction · PENDING")).toBeVisible();
    await expect(
      page.getByRole("button", { name: "Approve reversal" }),
    ).toHaveCount(0);
    await other.reload();
    await other.getByRole("button", { name: "Approve reversal" }).click();
    await other.getByRole("button", { name: "Confirm decision" }).click();
    await expect(other.getByText("Dispute · REVERSED")).toBeVisible();
    await expect(page.getByText("Dispute · REVERSED")).toBeVisible({
      timeout: 15000,
    });
    await page.goto("/");
    await expect(shared.getByRole("heading")).toHaveText("−₹40.01");
    await expect(wallet.getByText("₹4,940.00")).toBeVisible();
  } finally {
    await other.close();
  }
});

test("live settlement approvals, wallet and inbox across two sessions", async ({
  page,
  browser,
  baseURL,
}) => {
  test.setTimeout(180000);
  const creditor = page,
    debtor = await browser.newPage({
      baseURL,
      viewport: { width: 375, height: 812 },
    });
  await creditor.setViewportSize({ width: 320, height: 800 });
  const visible = expect.configure({ timeout: 15000 });
  const net = (user: Page) =>
    user.getByRole("region", { name: "Shared balances" }).getByRole("heading");
  const cash = (user: Page) =>
    user.getByRole("region", { name: "Private wallet" }).locator("strong");
  try {
    await join(creditor, "Creditor");
    await join(debtor, "Debtor");
    await creditor.getByLabel("Friend’s email").fill("debtor@example.test");
    await creditor.getByRole("button", { name: "Send invite" }).click();
    await visible(debtor.getByText("Incoming request")).toBeVisible();
    await debtor.getByRole("button", { name: "Accept", exact: true }).click();
    await visible(
      creditor.locator("p").filter({ hasText: /^Accepted$/ }),
    ).toBeVisible();
    await debtor.goto("/");
    await debtor.getByRole("link", { name: "Add initial balance" }).click();
    await debtor.getByLabel("Amount in rupees").fill("1000");
    await debtor.getByText("Review entry").click();
    await debtor.getByText("Save entry").click();
    await visible(
      debtor.getByRole("heading", { name: "Wallet history" }),
    ).toBeVisible();
    await debtor.goto("/notifications");
    await creditor.goto("/expenses/new");
    await creditor.getByLabel("Description").fill("Shared dinner");
    await creditor.getByLabel("Total paid").fill("500");
    await creditor.getByRole("checkbox", { name: "Debtor" }).check();
    await creditor.getByRole("checkbox", { name: "Include myself" }).uncheck();
    await creditor.getByRole("button", { name: "Review expense" }).click();
    await creditor.getByRole("button", { name: "Send for approval" }).click();
    await visible(creditor.getByText("You paid ₹500.00")).toBeVisible();
    await creditor.goto("/");
    await visible(net(creditor)).toHaveText("₹0.00");
    await visible(
      debtor.getByRole("link", { name: /new expense share/ }),
    ).toBeVisible();
    await debtor.getByRole("link", { name: /new expense share/ }).click();
    await debtor.getByRole("button", { name: "Approve" }).click();
    await debtor.getByRole("button", { name: "Confirm approval" }).click();
    await visible(net(creditor)).toHaveText("+₹500.00");
    await creditor.goto("/notifications");
    await creditor.getByText("Mark all as read").click();
    await visible(
      creditor.getByText("Mark as read", { exact: true }),
    ).toHaveCount(0);
    await creditor.goto("/");
    const approvals = creditor.getByRole("list", { name: "Incoming payments" });
    for (const action of ["Approve", "Reject"]) {
      await debtor.goto("/");
      await debtor.getByRole("link", { name: /Creditor.*You owe/ }).click();
      await debtor.getByRole("link", { name: "Record a payment" }).click();
      await debtor.getByLabel("Amount paid").fill("200");
      await debtor.getByRole("button", { name: "Review payment" }).click();
      const statuses: number[] = [];
      await debtor.route("**/api/v1/settlements", async (route) => {
        if (route.request().method() !== "POST") return route.continue();
        const headers = route.request().headers();
        const [one, two] = await Promise.all([
          route.fetch(),
          route.fetch({
            headers:
              action === "Approve"
                ? headers
                : {
                    ...headers,
                    "idempotency-key": "12345678-1234-4234-9234-123456789abc",
                  },
          }),
        ]);
        statuses.push(one.status(), two.status());
        await route.fulfill({ response: one.status() === 201 ? one : two });
      });
      await debtor.getByRole("button", { name: "Record payment" }).click();
      await visible(
        debtor.getByRole("button", { name: "Cancel payment" }),
      ).toBeVisible();
      expect(statuses.sort()).toEqual(
        action === "Approve" ? [201, 201] : [201, 409],
      );
      await debtor.unroute("**/api/v1/settlements");
      await debtor.goto("/");
      await visible(cash(debtor)).toHaveText(
        action === "Approve" ? "₹800.00" : "₹600.00",
      );
      await visible(approvals.getByText("Debtor · ₹200.00")).toBeVisible();
      await visible(
        creditor.locator(".sync-badge").filter({ hasText: /unread/ }),
      ).toBeVisible();
      await expect(approvals.locator("li")).toHaveCount(1);
      await expect(approvals.locator("time")).toHaveText(/\d/);
      const amount = action === "Approve" ? "₹500.00" : "₹300.00";
      await visible(net(debtor)).toHaveText("−" + amount);
      await visible(net(creditor)).toHaveText("+" + amount);
      await approvals
        .getByRole("button", { name: action, exact: true })
        .click();
      await approvals
        .getByRole("button", {
          name: action === "Approve" ? "Confirm receipt" : "Reject record",
        })
        .click();
      await visible(approvals).toHaveCount(0);
      await visible(net(creditor)).toHaveText("+₹300.00");
      await visible(net(debtor)).toHaveText("−₹300.00");
      await visible(cash(creditor)).toHaveText("₹200.00");
      await visible(
        debtor.getByText(
          action === "Approve" ? /confirmed a payment/ : /rejected a payment/,
        ),
      ).toBeVisible();
      await expect(cash(debtor)).toHaveText(
        action === "Approve" ? "₹800.00" : "₹600.00",
      );
    }
    for (const member of [creditor, debtor]) {
      await member.goto("/budget");
      const totals = member.locator(".plan-grid").first();
      await visible(
        totals
          .locator("span")
          .filter({ hasText: /^Spent/ })
          .locator("b"),
      ).toHaveText(member === creditor ? "₹0.00" : "₹500.00");
      await visible(
        totals
          .locator("span")
          .filter({ hasText: /^Income/ })
          .locator("b"),
      ).toHaveText("₹0.00");
      await member.goto("/settlements");
      await visible(member.getByRole("link", { name: /Rejected/ })).toHaveCount(
        1,
      );
      await visible(
        member.getByRole("link", { name: /Confirmed/ }),
      ).toHaveCount(1);
    }
  } finally {
    await debtor.close();
  }
});
