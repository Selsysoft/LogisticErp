import { Owner, plate, unique } from "./fixtures";
import { expect, login, newPassword, tenantState, test } from "./support";

/**
 * P4b-F3b: sürücü "Hesabım" yalın kabuğu. Sürücü telefondan (390 px) tarayıcıyla girer; ofis menüsü
 * hiçbir adreste görünmez, kendi seferlerini, avans ve izin taleplerini görür, şifresini değiştirir.
 */
test.use({ viewport: { width: 390, height: 844 }, hasTouch: true });

const TODAY = () => new Date().toISOString().slice(0, 10);

async function linkedDriver() {
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Hesabım İş Yeri "));
  const customer = await owner.account("CUSTOMER", unique("Hesabım Müşterisi "));
  const vehicle = await owner.vehicle(plate());
  const driverName = `Hesabım Sürücü ${unique("")}`;
  const driver = await owner.driver(driverName, branch);
  const email = `${unique("hesabim").toLowerCase()}@${state.code}.test`;
  const credentials = await owner.user("DRIVER", email);
  await owner.linkDriverUser(driver, email);
  const shipment = await owner.shipment(customer, branch);
  await owner.assign(shipment.legs[0].id, vehicle, driver);
  await owner.moveTo(shipment.id, "PLANNED");
  return { owner, branch, driver, driverName, credentials, shipment };
}

test.describe("başkasının kaydı", () => {
  test.use({ allowedStatuses: [404] });

  test("sürücü Hesabım'a açılır, ofis menüsü görmez; avans talebi ofiste ödenir, sürücüde Ödendi", async ({
    page,
  }) => {
    test.setTimeout(120_000);
    const { owner, branch, driver, credentials, shipment } = await linkedDriver();

    await login(page, credentials);
    await expect(page).toHaveURL(/\/hesabim$/);
    await expect(page.getByRole("heading", { level: 1, name: "Hesabım" })).toBeVisible();
    await expect(page.getByText(/Acil durumda yetkiliyi telefonla arayın/)).toBeVisible();

    // Ofis adresleri yalın kabuğa döner; ofis menüsü hiçbir adreste yok.
    for (const path of ["/dashboard", "/fleet", "/operations"]) {
      await page.goto(path);
      await expect(page).toHaveURL(/\/hesabim$/);
      await expect(page.getByRole("navigation", { name: "Ana menü" })).toHaveCount(0);
    }
    await page.goto("/account");
    await expect(page).toHaveURL(/\/account$/);
    await expect(page.getByRole("heading", { name: "Hesap ayarları" })).toBeVisible();
    await expect(page.getByRole("navigation", { name: "Ana menü" })).toHaveCount(0);

    // Seferlerim → ayrıntı (fiyat yok).
    await page.getByRole("tab", { name: "Seferlerim" }).click();
    await page.getByRole("link", { name: `${shipment.number} seferini aç` }).click();
    await expect(page).toHaveURL(new RegExp(`/hesabim/seferler/${shipment.id}$`));
    await expect(page.getByText("Gönderici Tekstil", { exact: false })).toBeVisible();
    await expect(page.getByText("10.000", { exact: false })).toHaveCount(0);

    // Başkasının / olmayan seferi 404.
    await page.goto(`/hesabim/seferler/${crypto.randomUUID()}`);
    await expect(page.getByText("Sefer bulunamadı.")).toBeVisible();

    // Avans talebi (390 px).
    await page.goto("/hesabim/avanslar");
    await page.getByRole("button", { name: "Avans talep et" }).first().click();
    const dialog = page.getByRole("dialog", { name: "Avans talep et" });
    await dialog.getByRole("textbox", { name: "Tutar" }).fill("750");
    await dialog.getByRole("textbox", { name: "Açıklama" }).fill("Yol masrafı");
    await dialog.getByRole("button", { name: "Talebi gönder" }).click();
    await expect(page.getByText("Avans talebiniz gönderildi.")).toBeVisible();
    await expect(page.getByText("Gönderildi").first()).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      390,
    );

    // Ofis: talep listede görünür, finans öder.
    const requests = await owner.request<{ content: { id: string; driverId: string }[] }>(
      "GET",
      `/fleet/advance-requests?driverId=${driver}`,
    );
    const request = requests.content.find((row) => row.driverId === driver);
    expect(request, "ofis avans listesinde talep").toBeTruthy();
    const fund = await owner.bank(branch, unique("Hesabım Banka "), "100000");
    await owner.request("POST", `/fleet/advance-requests/${request!.id}/pay`, {
      fundAccountId: fund,
      date: TODAY(),
    });

    await page.reload();
    await expect(page.getByText("Ödendi").first()).toBeVisible();
    await expect(page.getByText("750,00 TRY").first()).toBeVisible();
  });
});

test("şifre değişince yeniden giriş istenir", async ({ page }) => {
  test.setTimeout(90_000);
  const { credentials } = await linkedDriver();
  await login(page, credentials);
  await page.getByRole("tab", { name: "Ayarlar" }).click();
  await expect(page).toHaveURL(/\/hesabim\/ayarlar$/);
  const password = newPassword();
  await page.getByLabel("Mevcut şifre").fill(credentials.password);
  await page.getByLabel("Yeni şifre", { exact: true }).fill(password);
  await page.getByLabel("Yeni şifre (tekrar)").fill(password);
  await page.getByRole("button", { name: "Kaydet" }).click();
  await expect(page).toHaveURL(/\/login/);
  await login(page, { ...credentials, password });
  await expect(page).toHaveURL(/\/hesabim$/);
});

test.describe("bağsız sürücü kullanıcısı", () => {
  test.use({ allowedStatuses: [403] });

  test("hesabınız sürücü kaydına bağlı değil", async ({ page }) => {
    const state = tenantState();
    const owner = await Owner.login(state);
    const email = `${unique("bagsiz").toLowerCase()}@${state.code}.test`;
    const credentials = await owner.user("DRIVER", email);
    await login(page, credentials);
    await expect(page).toHaveURL(/\/hesabim$/);
    await expect(page.getByText("Hesabınız sürücü kaydına bağlı değil")).toBeVisible();
    await page.goto("/dashboard");
    await expect(page).toHaveURL(/\/hesabim$/);
    await expect(page.getByRole("navigation", { name: "Ana menü" })).toHaveCount(0);
  });
});
