import type { Locator, Page } from "@playwright/test";
import { Owner, plate, unique } from "./fixtures";
import {
  ADMIN_EMAIL,
  ADMIN_PASSWORD,
  api,
  expect,
  linkFromMail,
  login,
  newPassword,
  tenantState,
  test,
  TenantState,
} from "./support";

/**
 * Kapı-1 duman senaryoları (P6-D1). Altı senaryo, ilk müşteri devreye alımının en kritik zincirini
 * tek dosyada gezer. Ön koşul verisi (şirket, iş yeri, araç, sefer) API ile hazırlanır; senaryonun
 * konusu olan adım ekrandan yürütülür. Seçiciler rol/etiketle yazıldı; yazıldığı sırada koşulmadı,
 * emin olunmayan seçiciler "BELİRSİZ" yorumuyla işaretlidir.
 *
 * 1, 2 ve 3 kendi temiz kiracısını açar (SaaS yönetici API'si; multi-company.spec.ts ile aynı yöntem).
 * 4, 5 ve 6 ortak e2e kiracısında çalışır; adlar benzersizdir.
 */

/** UTF-8 BOM; kaynakta görünmez karakter bırakmamak için kodla üretilir. */
const BOM_CHAR = String.fromCharCode(0xfeff);
const BOM = new RegExp(`^${BOM_CHAR}`);
const TR_IBAN = "TR330006100519786457841326";

/** Sınırsız plana bağlı, temiz bir kiracı açar ve sahibini etkinleştirir. */
async function provisionTenant(): Promise<TenantState> {
  const { accessToken } = await api<{ accessToken: string }>("POST", "/admin/auth/login", {
    body: { email: ADMIN_EMAIL, password: ADMIN_PASSWORD },
  });
  const code = `k1${Date.now().toString(36)}${process.pid.toString(36)}`;
  const email = `owner@${code}.test`;
  const tenant = await api<{ id: string }>("POST", "/admin/tenants", {
    token: accessToken,
    body: {
      code,
      name: `${code} Lojistik`,
      defaultCurrency: "TRY",
      timeZone: "Europe/Istanbul",
      ownerEmail: email,
      ownerFullName: "Kapı Bir Sahibi",
    },
  });
  const plan = await api<{ id: string }>("POST", "/admin/plans", {
    token: accessToken,
    body: {
      code: code.toUpperCase().slice(0, 32),
      name: "E2E kapı 1",
      monthlyPrice: "0",
      currency: "TRY",
      maxUsers: null,
      maxVehicles: null,
      maxShipmentsMonth: null,
      maxCompanies: null,
      maxBranches: null,
      active: true,
    },
  });
  await api("PUT", `/admin/tenants/${tenant.id}/plan`, {
    token: accessToken,
    body: { planId: plan.id },
  });
  const invite = new URL(await linkFromMail(email, "Hesabınızı etkinleştirin"));
  const password = newPassword();
  await api("POST", "/auth/password-reset/confirm", {
    tenant: code,
    body: { token: invite.searchParams.get("token"), newPassword: password },
  });
  return { code, email, password };
}

/** ZTO onay penceresinde (.modal-content) "Tamam" düğmesine basar. */
async function confirmOk(page: Page, message: RegExp) {
  await page
    .locator(".modal-content")
    .filter({ hasText: message })
    .getByRole("button", { name: /Tamam/ })
    .click();
}

test("1) temiz kiracıda iki şirket, her birine iş yeri ve kullanıcı", async ({ page }) => {
  test.setTimeout(150_000);
  const state = await provisionTenant();
  const owner = await Owner.login(state);

  const company = await owner.request<{ id: string }>("POST", "/organization/companies", {
    code: "KAPI2",
    title: "Kapı İkinci Taşımacılık Ltd. Şti.",
    shortName: "Kapı İkinci",
    taxIdType: "VKN",
    taxNumber: null,
  });
  const branchAName = `Birinci İş Yeri ${unique("")}`;
  const branchBName = `İkinci İş Yeri ${unique("")}`;
  await owner.request("POST", "/organization/branches", { name: branchAName });
  await owner.request("POST", "/organization/branches", {
    name: branchBName,
    companyId: company.id,
  });
  const userA = `${unique("a").toLowerCase()}@${state.code}.test`;
  const userB = `${unique("b").toLowerCase()}@${state.code}.test`;
  await owner.user("FINANCE", userA);
  await owner.user("FINANCE", userB);

  await login(page, state);
  // İki şirket olunca AppBar'da şirket seçici çıkar (multi-company.spec.ts ile aynı etiket).
  const switcher = page.getByRole("combobox", { name: "Aktif şirket" });
  await expect(switcher).toBeVisible();
  await switcher.click();
  await expect(page.getByRole("option", { name: "Kapı İkinci" })).toBeVisible();
  await page.keyboard.press("Escape");

  // İş yerleri ZTO "İş Yerleri" tanım ekranında, her iş yeri kendi şirketinin altında listelenir.
  await page.goto("/zto-finans/tanimlar/is-yerleri");
  // BELİRSİZ: ZTO tablo satırı; ad hücresi metniyle aranır.
  await expect(page.getByText(branchAName).first()).toBeVisible();
  await expect(page.getByText(branchBName).first()).toBeVisible();

  await page.goto("/users");
  await expect(page.getByRole("row").filter({ hasText: userA })).toHaveCount(1);
  await expect(page.getByRole("row").filter({ hasText: userB })).toHaveCount(1);
});

test("2) araç, dorse, sürücü kaydı ve sürücülerden personel üret", async ({ page }) => {
  test.setTimeout(150_000);
  const state = await provisionTenant();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Filo İş Yeri "));

  const tractorPlate = plate();
  const trailerPlate = plate();
  await owner.vehicle(tractorPlate);
  await owner.request("POST", "/fleet/vehicles", {
    plate: trailerPlate,
    kind: "TRAILER",
    ownership: "OWNED",
    status: "ACTIVE",
  });
  const driverName = `Kapı Sürücü ${unique("")}`;
  await owner.driver(driverName, branch);

  await login(page, state);
  await page.goto("/fleet/vehicles");
  await page.getByRole("textbox", { name: "Ara" }).fill(tractorPlate);
  await expect(page.getByRole("row").filter({ hasText: tractorPlate })).toHaveCount(1);
  // Varsayılan görünüm "Takımlar" dorseleri göstermez (DA-7.4); dorse "Dorseler" sekmesinde.
  const trailersTab = page.getByRole("tab", { name: /Dorseler/ });
  await trailersTab.click();
  // React Router 7 adres değişikliğini geçişle (startTransition) işler; sekme seçilmeden yazılan
  // arama eski adresin üzerine yazar ve görünümü geri alır. Seçimi bekle.
  await expect(trailersTab).toHaveAttribute("aria-selected", "true");
  await page.getByRole("textbox", { name: "Ara" }).fill(trailerPlate);
  await expect(page.getByRole("row").filter({ hasText: trailerPlate })).toHaveCount(1);

  await page.goto("/fleet/drivers");
  await page.getByRole("textbox", { name: "Ara" }).fill(driverName);
  await expect(page.getByRole("row").filter({ hasText: driverName })).toHaveCount(1);

  await page.goto("/personnel");
  await page.getByRole("button", { name: "Sürücülerden personel üret" }).click();
  const dialog = page.getByRole("dialog", { name: "Sürücülerden personel üretilsin mi?" });
  await dialog.getByRole("button", { name: "Üret" }).click();
  // Sonuç iletisi: "{{created}} kart açıldı, ..." (en az bir kart açılmış olmalı).
  await expect(page.getByText(/[1-9]\d* kart açıldı/)).toBeVisible();
  // Üretilen kart personel listesinde satır olarak görünür (ad hücresi kartı açan düğmedir).
  await expect(page.getByRole("row").filter({ hasText: driverName })).toHaveCount(1);
});

test("3) müşteri CSV şablonu indir, yükle: önizleme ve yükleme", async ({ page }) => {
  test.setTimeout(120_000);
  const state = await provisionTenant();
  await login(page, state);
  await page.goto("/crm/import");

  const download = page.waitForEvent("download");
  await page.getByRole("button", { name: "Şablonu indir (.csv)" }).click();
  const template = await download;
  const { readFile } = await import("node:fs/promises");
  const header = (await readFile((await template.path()) as string, "utf8"))
    .replace(BOM, "")
    .split(/\r?\n/)[0];
  const columns = header.split(";");
  const title = `Kapı İçe Aktarma ${unique("")} A.Ş.`;
  const row = columns.map((name) => (name.startsWith("Unvan") ? title : "")).join(";");

  await page.getByLabel("Dosya seç (.csv)").setInputFiles({
    name: "musteriler.csv",
    mimeType: "text/csv",
    buffer: Buffer.from(`${BOM_CHAR}${header}\r\n${row}\r\n`, "utf8"),
  });
  await expect(page.getByText("Seçilen dosya: musteriler.csv")).toBeVisible();
  await page.getByRole("button", { name: "Önizle" }).click();
  await expect(page.getByText("Önizleme hatasız; yükleyebilirsiniz.")).toBeVisible();
  await page.getByRole("button", { name: "Yükle", exact: true }).click();
  await expect(page.getByText("Yükleme tamamlandı.")).toBeVisible();

  await page.goto("/crm/customers");
  await page.getByRole("textbox", { name: "Ara" }).fill(title);
  await expect(page.getByRole("row").filter({ hasText: title })).toHaveCount(1);
});

test("4) sefer teslim (belgesiz, eksik ikonu) ve toplu fatura", async ({ page }) => {
  test.setTimeout(150_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Toplu Fatura İş Yeri "));
  const customerName = `Toplu Fatura Müşteri ${unique("")}`;
  const customer = await owner.account("CUSTOMER", customerName);
  const shipment = await owner.shipment(customer, branch);
  // Teslim kanıtı belgesiz girilir: "Teslim belgesi yok" eksiği oluşur.
  await owner.deliver(shipment.id, shipment.legs[0].id, "Depo Sorumlusu");

  await login(page, state);
  await page.goto(`/operations?ara=${encodeURIComponent(shipment.number)}`);
  const row = page.getByRole("row").filter({ hasText: shipment.number });
  await expect(row).toHaveCount(1);
  await expect(row.getByRole("img", { name: /eksik bilgi/ })).toBeVisible();

  await page.goto("/operations/bulk-invoice");
  await page.getByRole("combobox", { name: /^Müşteri/ }).fill(customerName);
  await page.getByRole("option", { name: new RegExp(customerName) }).click();
  // BELİRSİZ: tek şirketli kiracıda şirket kendiliğinden seçili gelir; gelmezse ilk seçenek seçilir.
  const company = page.getByRole("combobox", { name: /^Şirket/ });
  if (!(await company.textContent())?.trim()) {
    await company.click();
    await page.getByRole("option").first().click();
  }
  await page.getByRole("checkbox", { name: `${shipment.number} seferini seç` }).check();
  await page.getByRole("textbox", { name: /^Fatura no/ }).fill(unique("KAPI-"));
  await page.getByRole("button", { name: "Faturayı kes" }).click();
  // Belge yüklenmediği için "belge yüklenmeden kesildi" iletisi gelir; her iki ileti de başarıdır.
  await expect(page.getByText(/numaralı fatura (belge yüklenmeden )?kesildi/)).toBeVisible({
    timeout: 30_000,
  });
  // Kesilen fatura kalıcı "Kesilen toplu faturalar" listesinde görünür.
  await expect(page.getByText("Kesilen toplu faturalar")).toBeVisible();
});

test("5) sürücü avans talebi: onay, talimat, ödeme ve dekont, Tamamlandı", async ({ page }) => {
  test.setTimeout(240_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Avans İş Yeri "));
  const driverName = `Avans Sürücü ${unique("")}`;
  const driver = await owner.driver(driverName, branch);
  const bankName = unique("Avans Banka ");
  await owner.bank(branch, bankName, "100000");

  await login(page, state);
  await page.goto(`/fleet/drivers?surucu=${driver}&sekme=avanslar`);
  const drawer = page.getByRole("region", { name: new RegExp(driverName) });
  await drawer.getByRole("button", { name: "Avans talebi kaydet" }).first().click();
  const request = page.getByRole("dialog", {
    name: new RegExp(`Avans talebi kaydet · ${driverName}`),
  });
  await request.getByRole("textbox", { name: "Tutar" }).fill("750");
  await request.getByRole("textbox", { name: "Neden" }).fill("Yol harçlığı");
  await request.getByRole("button", { name: "Kaydet" }).click();
  await expect(page.getByText("Avans talebi kaydedildi.")).toBeVisible();

  // Yeni talep "Beklemede" sekmesinde: onaya gönder → onayla.
  await page.goto("/zto-finans/odeme-onay?statusFilter=awaiting");
  // BELİRSİZ: satır talep eden ya da sürücü adını içerir; ad hücresiyle aranır.
  let row = page.getByRole("row").filter({ hasText: driverName });
  await expect(row).toHaveCount(1);
  await row.getByRole("button", { name: /onaya gönder$/ }).click();
  await confirmOk(page, /ödeme talebini onaya göndermek/);
  await expect(page).toHaveURL(/statusFilter=pending/);

  row = page.getByRole("row").filter({ hasText: driverName });
  await row.getByRole("button", { name: /onayla$/ }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Tamam" }).click();
  await confirmOk(page, /ödeme talebini onaylamak/);
  await expect(page).toHaveURL(/statusFilter=approved/);
  await expect(page.getByText(/^Onaylayan: /).first()).toBeVisible();

  // Talimat: sürücünün kayıtlı IBAN'ı yok, alıcı elle girilir.
  row = page.getByRole("row").filter({ hasText: driverName });
  await row.getByRole("button", { name: /talimat ver$/ }).click();
  const instruction = page
    .locator(".modal-content")
    .filter({ has: page.getByRole("heading", { name: "Banka Talimatı Detayları" }) });
  await instruction.getByRole("button", { name: "Kendim Girmek İstiyorum" }).click();
  await instruction.getByLabel(/alıcı IBAN$/).fill(TR_IBAN);
  // Alıcı hesap adı ZTO'daki gibi cariden gelen salt-okunur metindir, doldurulmaz.
  await expect(instruction.getByText(driverName).first()).toBeVisible();
  const note = instruction.getByLabel(/ açıklama$/);
  if (!(await note.inputValue())) await note.fill("Avans ödemesi");
  await instruction.getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }).click();
  await expect(page).toHaveURL(/statusFilter=ordered/);

  // Ödeme + dekont.
  row = page.getByRole("row").filter({ hasText: driverName });
  await row.getByRole("button", { name: /ödemeyi kaydet$/ }).click();
  const pay = page
    .locator(".modal-content")
    .filter({ has: page.getByRole("heading", { name: "Ödemeyi Kaydet" }) });
  const fund = pay.getByLabel(/Banka \/ Kasa/);
  const value = await fund.locator("option", { hasText: bankName }).getAttribute("value");
  await fund.selectOption(value ?? "");
  await pay.getByLabel("Dekont").setInputFiles({
    name: "dekont.pdf",
    mimeType: "application/pdf",
    buffer: Buffer.from("%PDF-1.4\n%%EOF\n"),
  });
  await pay.getByRole("button", { name: "Ödemeyi Kaydet" }).click();
  await expect(page).toHaveURL(/statusFilter=completed/, { timeout: 45_000 });
  row = page.getByRole("row").filter({ hasText: driverName });
  await expect(row.getByText("Tamamlandı")).toBeVisible();
  await expect(row.getByText(/^Ödeyen: /)).toBeVisible();
});

test("6) günlük elle kur döviz giderinde önerilir; FINANCIAL_VIEW'siz kullanıcı tutarı görmez", async ({
  page,
  browser,
}) => {
  test.setTimeout(240_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Kur İş Yeri "));
  const vehiclePlate = plate();
  await owner.vehicle(vehiclePlate);

  await login(page, state);
  await page.goto("/finance/daily-rates");
  await page.getByRole("textbox", { name: "Elle kur EUR" }).fill("47,25");
  await page.getByRole("button", { name: "EUR Elle kuru kaydet" }).click();
  await expect(page.getByText("Günlük kur kaydedildi.")).toBeVisible();

  await page.goto("/fleet/expenses");
  // Boş listede boş durum kartında ikinci bir "Gider ekle" düğmesi de var; üstteki menü düğmesi.
  await page.getByRole("button", { name: "Gider ekle" }).first().click();
  await page.getByRole("menuitem", { name: "Diğer araç gideri" }).click();
  const dialog = page.getByRole("dialog");
  // BELİRSİZ: araç ve iş yeri seçici etiketleri (finans formlarındaki "Araç", "İş yeri" combobox).
  await dialog.getByRole("combobox", { name: /^Araç/ }).click();
  await page.getByRole("option", { name: new RegExp(vehiclePlate) }).click();
  await dialog.getByRole("combobox", { name: /^İş yeri/ }).click();
  await page
    .getByRole("option")
    .filter({ hasText: /Kur İş Yeri/ })
    .first()
    .click();
  await dialog.getByRole("textbox", { name: "Tutar" }).fill("200");
  await dialog.getByRole("combobox", { name: /^Para birimi/ }).click();
  await page.getByRole("option", { name: "EUR", exact: true }).click();
  await expect(dialog.getByTestId("kur-notu")).toContainText("Günün kuru: 47,25 (elle günlük kur)");
  await expect(dialog.getByTestId("kur-notu")).toContainText("200,00 EUR × 47,25");

  // FINANCIAL_VIEW'siz rol: yalnız sefer görüntüleme izni; sefer tutarı sunucuda maskelenir.
  const customer = await owner.account("CUSTOMER", unique("Maskeli Müşteri "));
  const shipment = await owner.shipment(customer, branch);
  const owned = page.getByRole("row").filter({ hasText: shipment.number });
  await page.goto(`/operations?ara=${encodeURIComponent(shipment.number)}`);
  await expect(owned).toHaveCount(1);
  // BELİRSİZ: tutar biçimi "10.000,00 ₺"; sahibin satırında görünmesi olumlu denetimdir.
  await expect(owned).toContainText(/10\.000/);

  const roleCode = unique("K1NOFIN");
  await owner.request("POST", "/identity/roles", {
    code: roleCode,
    name: "Tutarsız sefer izleyici",
    priority: 10,
    landingPath: "/operations",
    permissions: ["SHIPMENT_VIEW"],
  });
  const email = `${unique("tutarsiz").toLowerCase()}@${state.code}.test`;
  const limited = await owner.user(roleCode, email);
  const other = await browser.newPage();
  await login(other, limited);
  await other.goto(`/operations?ara=${encodeURIComponent(shipment.number)}`);
  const masked: Locator = other.getByRole("row").filter({ hasText: shipment.number });
  await expect(masked).toHaveCount(1);
  await expect(masked).not.toContainText(/10\.000/);
  await other.close();
});
