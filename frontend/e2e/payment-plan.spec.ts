import { Owner, unique } from "./fixtures";
import { expect, login, mailMessage, tenantState, test } from "./support";

// K10: ödeme planlaması kiracı bayrağı varsayılan kapalı; bu dosyanın senaryoları açar.
test.beforeAll(async () => {
  const owner = await Owner.login(tenantState());
  await owner.request("PUT", "/finance/settings", { paymentPlanningEnabled: true });
});

test("finans ödeme planı girer, patron onaylar, finans bankadan öder", async ({
  page,
  browser,
}) => {
  test.setTimeout(90_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  // Plan, bankanın iş yerinde açılır; seçenek adıyla seçilir (paralel spec'lerin iş yerleri araya girmez).
  const branchName = `Merkez ${unique("")}`;
  const branch = await owner.branch(branchName);
  const supplierName = `Tedarikçi ${unique("")}`;
  await owner.account("SUPPLIER", supplierName);
  const bankName = `Plan Bankası ${unique("")}`;
  const bank = await owner.bank(branch, bankName, "50000");
  const finance = await owner.user(
    "FINANCE",
    `${unique("finans").toLowerCase()}@${state.code}.test`,
  );
  const description = `Yakıt ödemesi ${unique("")}`;

  await login(page, finance);
  await page.goto("/finance/plans");
  await page.getByRole("button", { name: "Plan ekle" }).click();
  const create = page.getByRole("dialog");
  await create.getByRole("combobox", { name: /^Cari/ }).click();
  await page.getByRole("option", { name: new RegExp(supplierName) }).click();
  await create.getByRole("combobox", { name: /^İş yeri/ }).click();
  await page.getByRole("option", { name: new RegExp(`${branchName}$`) }).click();
  await create.getByLabel(/^Tutar/).fill("12500");
  await create.getByLabel(/^Açıklama/).fill(description);
  await create.getByRole("button", { name: "Kaydet" }).click();
  await expect(create).toBeHidden();

  const row = page.getByRole("row").filter({ hasText: description });
  await expect(row.getByText("Taslak")).toBeVisible();
  await row.getByRole("button", { name: "Onaya gönder" }).click();
  await expect(row.getByText("Onay bekliyor")).toBeVisible();
  // Finans rolünün onay yetkisi yoktur.
  await expect(row.getByRole("button", { name: "Onayla" })).toHaveCount(0);

  const patron = await browser.newPage();
  await login(patron, state);
  await patron.goto("/finance/plans");
  const pending = patron.getByRole("row").filter({ hasText: description });
  await pending.getByRole("button", { name: "Onayla" }).click();
  await expect(pending.getByText("Onaylandı")).toBeVisible();
  await patron.close();

  await page.reload();
  await row.getByRole("button", { name: "Öde" }).click();
  const pay = page.getByRole("dialog");
  await pay.getByRole("combobox", { name: /^Banka\/kasa hesabı/ }).click();
  await page.getByRole("option", { name: new RegExp(bankName) }).click();
  await pay.getByRole("button", { name: "Öde" }).click();
  await expect(pay).toBeHidden();
  await expect(row.getByText("Ödendi")).toBeVisible();
  await expect.poll(() => owner.fundBalance(bank)).toBe(37500);
});

test.describe("dört göz ilkesi", () => {
  // Kendi planını onaylama denemesi sunucudan bilerek 403 alır.
  test.use({ allowedStatuses: [403] });

  test("planı oluşturan onaylayamaz; ekran nedenini ve çözüm yolunu söyler", async ({ page }) => {
    const owner = await Owner.login(tenantState());
    const branch = await owner.branch();
    const supplier = await owner.account("SUPPLIER", `Tedarikçi ${unique("")}`);
    const description = `Kendi planı ${unique("")}`;
    const plan = await owner.request<{ id: string }>("POST", "/finance/payment-plans", {
      accountId: supplier,
      branchId: branch,
      money: { amount: "300", currency: "TRY" },
      dueDate: new Date().toISOString().slice(0, 10),
      description,
    });
    await owner.request("POST", `/finance/payment-plans/${plan.id}/submit`);

    await login(page, tenantState());
    await page.goto("/finance/plans");
    const row = page.getByRole("row").filter({ hasText: description });
    await row.getByRole("button", { name: "Onayla" }).click();
    await expect(page.getByRole("alert").filter({ hasText: /başka bir yetkili/ })).toContainText(
      "Finans > Tanımlar",
    );
    await expect(row.getByText("Onay bekliyor")).toBeVisible();
  });

  test("patron seçtiği planları topluca onaylar; kendi planı onaylanmaz ve nedeni yazılır", async ({
    page,
  }) => {
    test.setTimeout(90_000);
    const state = tenantState();
    const owner = await Owner.login(state);
    const branch = await owner.branch();
    const supplier = await owner.account("SUPPLIER", `Tedarikçi ${unique("")}`);
    const finance = await Owner.login(
      await owner.user("FINANCE", `${unique("finans").toLowerCase()}@${state.code}.test`),
    );
    const pendingPlan = async (by: Owner, description: string) => {
      const plan = await by.request<{ id: string }>("POST", "/finance/payment-plans", {
        accountId: supplier,
        branchId: branch,
        money: { amount: "1000", currency: "TRY" },
        dueDate: new Date().toISOString().slice(0, 10),
        description,
      });
      await by.request("POST", `/finance/payment-plans/${plan.id}/submit`);
    };
    const first = `Toplu A ${unique("")}`;
    const second = `Toplu B ${unique("")}`;
    const own = `Toplu kendi ${unique("")}`;
    await pendingPlan(finance, first);
    await pendingPlan(finance, second);
    await pendingPlan(owner, own);

    await login(page, state);
    await page.goto("/finance/plans");
    for (const description of [first, second, own]) {
      await page.getByRole("checkbox", { name: `Seç: ${description}` }).check();
    }
    await page.getByRole("button", { name: "Seçilenleri onayla (3)" }).click();

    const summary = page.getByRole("alert").filter({ hasText: "2 plan onaylandı." });
    await expect(summary).toContainText(`${own}: Kendi oluşturduğunuz planı`);
    for (const description of [first, second]) {
      await expect(
        page.getByRole("row").filter({ hasText: description }).getByText("Onaylandı"),
      ).toBeVisible();
    }
    await expect(
      page.getByRole("row").filter({ hasText: own }).getByText("Onay bekliyor"),
    ).toBeVisible();
    await expect(page.getByRole("button", { name: /Seçilenleri onayla/ })).toHaveCount(0);
  });
});

test("patron gerekçeyle reddeder; finans gerekçeyi geçmişte görür, planı yeniden onaya gönderir", async ({
  page,
  browser,
}) => {
  test.setTimeout(90_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch();
  const supplier = await owner.account("SUPPLIER", `Tedarikçi ${unique("")}`);
  const financeLogin = await owner.user(
    "FINANCE",
    `${unique("finans").toLowerCase()}@${state.code}.test`,
  );
  const finance = await Owner.login(financeLogin);
  const description = `Lastik ödemesi ${unique("")}`;
  const plan = await finance.request<{ id: string }>("POST", "/finance/payment-plans", {
    accountId: supplier,
    branchId: branch,
    money: { amount: "4200", currency: "TRY" },
    dueDate: new Date().toISOString().slice(0, 10),
    description,
  });
  await finance.request("POST", `/finance/payment-plans/${plan.id}/submit`);

  const patron = await browser.newPage();
  await login(patron, state);
  await patron.goto("/finance/plans");
  const pending = patron.getByRole("row").filter({ hasText: description });
  await pending.getByRole("button", { name: "Reddet" }).click();
  const reject = patron.getByRole("dialog");
  // Gerekçesiz ret gönderilmez.
  await reject.getByRole("button", { name: "Reddet" }).click();
  await expect(reject.getByText("Bu alan zorunlu.")).toBeVisible();
  await reject.getByLabel(/^Ret gerekçesi/).fill("Fatura eki eksik");
  await reject.getByRole("button", { name: "Reddet" }).click();
  await expect(reject).toBeHidden();
  await expect(pending.getByText("Reddedildi")).toBeVisible();
  await patron.close();

  // Planı girene gerekçeli ret e-postası gerçek SMTP'den (Mailpit) gelir.
  const mail = await mailMessage(financeLogin.email, "Ödeme planı reddedildi");
  expect(mail.Text).toContain("Ret gerekçesi: Fatura eki eksik");
  expect(mail.Text).toContain("4.200,00 TRY");
  expect(mail.Text).toContain(`Reddeden: ${state.email}`);

  await login(page, financeLogin);
  await page.goto("/finance/plans");
  const row = page.getByRole("row").filter({ hasText: description });
  await expect(row.getByText("Reddedildi")).toBeVisible();
  await expect(row.getByText("Ret gerekçesi: Fatura eki eksik")).toBeVisible();
  await row.getByRole("button", { name: "Geçmiş" }).click();
  const history = page.getByRole("dialog");
  const rejected = history.getByRole("row").filter({ hasText: "Reddedildi" });
  await expect(rejected).toContainText("Fatura eki eksik");
  await expect(rejected).toContainText(state.email);
  await history.getByRole("button", { name: "Kapat" }).click();
  await expect(history).toBeHidden();

  await row.getByRole("button", { name: "Onaya gönder" }).click();
  await expect(row.getByText("Onay bekliyor")).toBeVisible();
  await expect(row.getByText(/Ret gerekçesi/)).toHaveCount(0);
  await expect
    .poll(async () =>
      (
        await finance.request<{ eventType: string }[]>(
          "GET",
          `/finance/payment-plans/${plan.id}/events`,
        )
      ).map((event) => event.eventType),
    )
    .toEqual(["CREATED", "SUBMITTED", "REJECTED", "SUBMITTED"]);
});
