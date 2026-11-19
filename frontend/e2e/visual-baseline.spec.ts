import { mkdirSync } from "node:fs";
import { resolve } from "node:path";
import type { Page } from "@playwright/test";
import { Owner, plate, unique } from "./fixtures";
import { expect, login, tenantState, test } from "./support";

/**
 * DA-T T0 — tasarım taban görüntüleri. Yalnız `VISUAL_SNAPSHOT_DIR` tanımlıyken koşar (CI'da atlanır):
 *   VISUAL_SNAPSHOT_DIR=../docs/devreye-alma/yurutme/gorseller/once npx playwright test visual-baseline
 * 5 MUI sayfası + kabuk + 3 ZTO ekranı, geniş (1440×900) ve dar (390×844): `<ekran>-<genis|dar>.png`.
 * Karşılaştırma yapmaz; tema/kabuk değişikliğinin önce-sonra görüntüsünü üretir.
 */

const SNAPSHOT_DIR = process.env.VISUAL_SNAPSHOT_DIR;

const VIEWPORTS = [
  { name: "genis", size: { width: 1440, height: 900 } },
  { name: "dar", size: { width: 390, height: 844 } },
] as const;

type Seed = { shipmentId: string };

let seed: Seed | undefined;

/** Listeler boş görünmesin diye bir sefer, araç, sürücü ve banka hesabı açılır (API). */
async function prepare(): Promise<Seed> {
  if (seed) return seed;
  const owner = await Owner.login(tenantState());
  const branch = await owner.branch(unique("Görsel Şube "));
  const customer = await owner.account("CUSTOMER", unique("Görsel Müşteri "));
  await owner.vehicle(plate());
  await owner.driver(unique("Görsel Sürücü "));
  await owner.bank(branch, unique("Görsel Banka "), "1000");
  const shipment = await owner.shipment(customer, branch);
  seed = { shipmentId: shipment.id };
  return seed;
}

async function settle(page: Page) {
  await page.waitForLoadState("networkidle");
  await expect(page.getByRole("progressbar")).toHaveCount(0);
  await expect(page.getByText("Bir sorun oluştu")).toHaveCount(0);
  await page.evaluate(() => document.fonts.ready);
  // Geçiş animasyonları (Drawer, Fade) bitsin.
  await page.waitForTimeout(400);
}

async function shoot(page: Page, name: string, viewport: string, fullPage = true) {
  const dir = resolve(process.cwd(), SNAPSHOT_DIR!);
  mkdirSync(dir, { recursive: true });
  await page.screenshot({
    path: resolve(dir, `${name}-${viewport}.png`),
    fullPage,
    animations: "disabled",
  });
}

for (const viewport of VIEWPORTS) {
  test.describe(`taban görüntüleri (${viewport.name})`, () => {
    test.skip(!SNAPSHOT_DIR, "VISUAL_SNAPSHOT_DIR tanımlı değil");
    test.use({ viewport: viewport.size });

    test(`9 ekran ${viewport.name} görüntülenir`, async ({ page }) => {
      test.setTimeout(180_000);
      const { shipmentId } = await prepare();
      await login(page, tenantState());

      const screens: { name: string; url: string }[] = [
        { name: "ana-sayfa", url: "/dashboard" },
        { name: "sefer-listesi", url: "/operations" },
        { name: "sefer-detayi", url: `/operations/shipments/${shipmentId}` },
        { name: "arac-listesi", url: "/fleet/vehicles" },
        { name: "teklif-listesi", url: "/crm/quotes" },
        { name: "zto-cari-listesi", url: "/zto-finans/cari-kartlar" },
        { name: "zto-banka-kasa", url: "/zto-finans/bankalar" },
        { name: "zto-odemeler", url: "/zto-finans/odemeler" },
      ];
      for (const screen of screens) {
        await page.goto(screen.url);
        await settle(page);
        await shoot(page, screen.name, viewport.name);
      }

      // Kabuk: üst çubuk + menü, yalnız görünüm alanı. Dar ekranda menü düğmesiyle açılır.
      await page.goto("/dashboard");
      await settle(page);
      if (viewport.name === "dar") {
        await page.getByRole("button", { name: "Menü", exact: true }).click();
        // Menü iki `nav` listesi taşır (modüller + yönetim); ilki görünür olunca çekmece açıktır.
        await expect(page.getByRole("navigation").first()).toBeVisible();
        await settle(page);
      }
      await shoot(page, "kabuk", viewport.name, false);
    });
  });
}
