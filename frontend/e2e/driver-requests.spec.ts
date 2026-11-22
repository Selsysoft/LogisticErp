import { Owner, unique } from "./fixtures";
import { expect, login, tenantState, test } from "./support";

/**
 * P4b-F3a: sürücü telefonla arar, ofis talebi çekmecenin Avanslar sekmesinden kaydeder (kanal
 * Telefon); Operasyon > Sürücü talepleri listesinde yönetici finansa iletir, finans onaylar ve öder;
 * talep "Ödendi" olur, ödeyen adı görünür. İzin talebi aynı sayfanın İzin talepleri listesinde onaylanır.
 */
test("sürücü talepleri: telefonla avans talebi → ilet → onay → öde; izin onayı", async ({
  page,
}) => {
  test.setTimeout(120_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Talep İş Yeri "));
  const driverName = `Talep Sürücü ${unique("")}`;
  const driver = await owner.driver(driverName, branch);
  const bankName = unique("Talep Banka ");
  await owner.bank(branch, bankName, "100000");
  await owner.request("POST", `/fleet/drivers/${driver}/leave-requests`, {
    leaveType: "PAID",
    startDate: "2099-01-10",
    endDate: "2099-01-12",
    channel: "PHONE",
  });

  await login(page, state);
  await page.goto(`/fleet/drivers?surucu=${driver}&sekme=avanslar`);
  const drawer = page.getByRole("region", { name: new RegExp(driverName) });
  await drawer.getByRole("button", { name: "Avans talebi kaydet" }).first().click();
  const dialog = page.getByRole("dialog", {
    name: new RegExp(`Avans talebi kaydet · ${driverName}`),
  });
  await dialog.getByRole("textbox", { name: "Tutar" }).fill("600");
  await dialog.getByRole("textbox", { name: "Neden" }).fill("Telefonla istedi");
  await dialog.getByRole("button", { name: "Kaydet" }).click();
  await expect(page.getByText("Avans talebi kaydedildi.")).toBeVisible();
  await expect(drawer.getByText("Yeni talep")).toBeVisible();
  // Kanal hücresi; neden hücresi ("Telefonla istedi") de "Telefon" içerir.
  await expect(drawer.getByRole("cell", { name: "Telefon", exact: true })).toBeVisible();

  await page.goto(`/operations/driver-requests?ara=${encodeURIComponent(driverName)}`);
  await expect(page.getByTestId("facet-filter-bar")).toBeVisible();
  const row = page.getByRole("row").filter({ hasText: driverName });
  await expect(row).toHaveCount(1);
  await row.getByRole("button", { name: /talebini finansa ilet$/ }).click();
  await expect(row.getByText("Finans onayında")).toBeVisible();
  await row.getByRole("button", { name: /talebini onayla$/ }).click();
  await expect(row.getByText("Onaylandı, ödenecek")).toBeVisible();
  await row.getByRole("button", { name: /talebini öde$/ }).click();
  const pay = page.getByRole("dialog", { name: /^Avans öde · AV-/ });
  await pay.getByRole("combobox", { name: /Banka\/Kasa/ }).click();
  await page.getByRole("option", { name: new RegExp(bankName) }).click();
  await pay.getByRole("button", { name: "Öde" }).click();
  // Ödeme cari + fon defterine yazar; paralel koşuda ilk (soğuk) çağrı 11,5 sn sürdü (tekil 1,5 sn).
  await expect(page.getByText("Avans ödendi.")).toBeVisible({ timeout: 30_000 });
  await expect(row.getByText("Ödendi")).toBeVisible();
  await expect(row.getByText(/^Ödeyen: /)).toBeVisible();

  await page.getByRole("tab", { name: "İzin talepleri" }).click();
  await expect(page).toHaveURL(/liste=izin$/);
  await page.getByRole("textbox", { name: "Ara" }).fill(driverName);
  const leave = page.getByRole("row").filter({ hasText: driverName });
  await expect(leave).toHaveCount(1);
  await leave.getByRole("button", { name: /izin talebini onayla$/ }).click();
  await expect(leave.getByText("Onaylandı")).toBeVisible();
});
