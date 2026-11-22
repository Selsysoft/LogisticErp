import { mkdirSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { test, type Page } from "@playwright/test";
import { Owner, plate, unique } from "./fixtures";
import { login, tenantState } from "./support";

/**
 * Ekran denetimi (kullanıcı isteği 2026-11-21). Yalnız `UI_AUDIT_DIR` tanımlıyken koşar (CI'da atlanır):
 *   UI_AUDIT_DIR=<klasör> npx playwright test ui-audit --project=chromium --workers=1
 * Menüdeki her sayfa geniş (1440×900) ve dar (390×844) açılır; ekran görüntüsü, konsol hataları,
 * 4xx/5xx yanıtlar, yatay taşma, tablo satırı ve "ekle" düğmesi bilgisi `rapor.json`'a yazılır.
 * Karşılaştırma yapmaz, test düşürmez.
 */

const AUDIT_DIR = process.env.UI_AUDIT_DIR;

const STATIC_ROUTES = [
  "/dashboard",
  "/finance",
  "/finance/accounts",
  "/finance/funds",
  "/finance/instruments",
  "/finance/settlements",
  "/finance/invoices",
  "/finance/plans",
  "/finance/reports",
  "/finance/definitions",
  "/zto-finans/cari-hareketler",
  "/zto-finans/cari-kartlar",
  "/zto-finans/cari-kartlar/yeni",
  "/zto-finans/bankalar",
  "/zto-finans/kasalar",
  "/zto-finans/banka-hareketleri",
  "/zto-finans/kasa-hareketleri",
  "/zto-finans/transfer-merkezi",
  "/zto-finans/odemeler",
  "/zto-finans/tahsilatlar",
  "/zto-finans/cekler",
  "/zto-finans/cekler/kocanlar",
  "/zto-finans/senetler",
  "/zto-finans/sevk-nakliye-masraflari",
  "/zto-finans/genel-masraflar",
  "/zto-finans/genel-masraflar/takvim",
  "/zto-finans/finans-raporlari",
  "/zto-finans/cari-raporlari",
  "/zto-finans/bilanco",
  "/zto-finans/kur-farki-raporu",
  "/zto-finans/nakit-akis",
  "/zto-finans/tanimlar/para-birimleri",
  "/zto-finans/tanimlar/masraf-kalemleri",
  "/zto-finans/tanimlar/is-yerleri",
  "/zto-finans/tanimlar/subeler",
  "/zto-finans/tanimlar/sirketler",
  "/crm",
  "/crm/customers",
  "/crm/opportunities",
  "/crm/quotes",
  "/crm/contracts",
  "/crm/tariffs",
  "/crm/pricing",
  "/fleet",
  "/fleet/vehicles",
  "/fleet/vehicles/import",
  "/fleet/drivers",
  "/fleet/document-types",
  "/fleet/expenses",
  "/fleet/availability",
  "/fleet/reports",
  "/operations",
  "/operations/board",
  "/operations/profit",
  "/operations/driver-expenses",
  "/operations/points",
  "/operations/rebill",
  "/warehouse",
  "/warehouse/movements",
  "/warehouse/counts",
  "/warehouse/billing",
  "/warehouse/definitions",
  "/customs",
  "/customs/transits",
  "/customs/permits",
  "/customs/crossings",
  "/integrations",
  "/integrations/imports",
  "/integrations/bank",
  "/integrations/gps",
  "/integrations/distances",
  "/reports",
  "/reports/operations",
  "/reports/finance",
  "/reports/fleet",
  "/users",
  "/roles",
  "/audit",
  "/subscription",
  "/account",
];

const VIEWPORTS = [
  { name: "genis", width: 1440, height: 900 },
  { name: "dar", width: 390, height: 844 },
] as const;

type Seed = Record<string, string>;

/** Listeler boş kalmasın diye temel kayıtlar (API). */
async function prepare(): Promise<Seed> {
  const owner = await Owner.login(tenantState());
  const branch = await owner.branch(unique("Denetim Şube "));
  const customer = await owner.account("CUSTOMER", unique("Denetim Müşteri "));
  await owner.account("SUPPLIER", unique("Denetim Tedarikçi "));
  await owner.account("CARRIER", unique("Denetim Taşeron "));
  const vehicle = await owner.vehicle(plate());
  const driver = await owner.driver(unique("Denetim Sürücü "), branch);
  await owner.bank(branch, unique("Denetim Banka "), "1000");
  const shipment = await owner.shipment(customer, branch);
  return {
    vehicle,
    driver,
    customer,
    shipment: shipment.id,
  };
}

function slug(route: string) {
  return route.replace(/^\//, "").replace(/[/?=&]/g, "_") || "kok";
}

async function inspect(page: Page) {
  return page.evaluate(() => {
    const text = (el: Element) => (el.textContent ?? "").replace(/\s+/g, " ").trim();
    // P4b-F0: düğme görünümlü bağlantılar (RouterLink Button) da sayılır.
    const buttons = Array.from(document.querySelectorAll("main button, main a"))
      .filter((b) => (b as HTMLElement).offsetParent !== null)
      .map((b) => text(b) || b.getAttribute("aria-label") || "")
      .filter(Boolean);
    const rows = document.querySelectorAll("main table tbody tr").length;
    const tables = document.querySelectorAll("main table").length;
    const body = text(document.querySelector("main") ?? document.body);
    return {
      title: text(
        document.querySelector("main h1, main h2, main h4, main h5") ?? document.body,
      ).slice(0, 80),
      overflowX: document.documentElement.scrollWidth - window.innerWidth,
      tables,
      rows,
      buttons: [...new Set(buttons)].slice(0, 40),
      hasAdd: buttons.some((b) => /yeni|ekle|oluştur|tanımla|kaydet|\+/i.test(b)),
      // P4b-F0: FacetFilterBar kökü data-testid="facet-filter-bar" taşır.
      filterBars: document.querySelectorAll("[data-testid='facet-filter-bar']").length,
      errorText: /bir sorun oluştu|hata oluştu|yüklenemedi/i.test(body),
      emptyText: /kayıt yok|kayıt bulunamadı|veri yok|henüz/i.test(body),
      sample: body.slice(0, 300),
    };
  });
}

test.describe("ekran denetimi", () => {
  test.skip(!AUDIT_DIR, "UI_AUDIT_DIR tanımlı değil");
  test.setTimeout(60 * 60 * 1000);

  test("menüdeki tüm sayfalar", async ({ page }) => {
    const dir = resolve(process.cwd(), AUDIT_DIR!);
    mkdirSync(dir, { recursive: true });
    const seed = await prepare();
    const routes = [
      ...STATIC_ROUTES,
      `/operations/shipments/${seed.shipment}`,
      `/fleet/vehicles/${seed.vehicle}`,
      `/fleet/drivers/${seed.driver}`,
      `/crm/customers/${seed.customer}`,
      `/finance/accounts/${seed.customer}`,
    ];

    let current: { console: string[]; failed: string[] } = { console: [], failed: [] };
    page.on("console", (msg) => {
      if (msg.type() === "error") current.console.push(msg.text().slice(0, 300));
    });
    page.on("pageerror", (err) => current.console.push(`pageerror: ${err.message.slice(0, 300)}`));
    page.on("response", (res) => {
      if (res.status() >= 400 && res.url().includes("/api/"))
        current.failed.push(
          `${res.status()} ${res.request().method()} ${res.url().replace(/^https?:\/\/[^/]+/, "")}`,
        );
    });

    await login(page, tenantState());
    const report: unknown[] = [];
    for (const vp of VIEWPORTS) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      for (const route of routes) {
        current = { console: [], failed: [] };
        let navError = "";
        try {
          await page.goto(route);
          await page.waitForLoadState("networkidle", { timeout: 15_000 });
          await page
            .getByRole("progressbar")
            .first()
            .waitFor({ state: "detached", timeout: 8_000 })
            .catch(() => undefined);
          await page.waitForTimeout(300);
        } catch (e) {
          navError = String(e).slice(0, 200);
        }
        const info = await inspect(page).catch((e) => ({ inspectError: String(e).slice(0, 200) }));
        const file = `${slug(route)}-${vp.name}.png`;
        await page
          .screenshot({ path: resolve(dir, file), fullPage: true, animations: "disabled" })
          .catch(() => undefined);
        report.push({
          route,
          viewport: vp.name,
          finalUrl: page.url().replace(/^https?:\/\/[^/]+/, ""),
          file,
          navError,
          ...info,
          console: current.console,
          failed: current.failed,
        });
      }
    }
    writeFileSync(resolve(dir, "rapor.json"), JSON.stringify(report, null, 2), "utf8");
  });
});
