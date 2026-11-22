import { expect, login, tenantState, test } from "./support";

/** Menüdeki her modül açılır ve hata göstermez; sayfalar ayrı dosyadan yüklendiği için önemlidir. */
const MODULES = [
  { menu: "Finans", url: /\/finance$/ },
  { menu: "ZTO Finans", url: /\/zto-finans\/cari-hareketler$/ },
  { menu: "Operasyon", url: /\/operations$/ },
  { menu: "Satış/CRM", url: /\/crm$/ },
  { menu: "Filo", url: /\/fleet$/ },
  // P4b-F0: Filo sekmelerine Lojistik kısayolları (kullanıcı kararları 3 ve 5).
  { menu: "Araçlar", url: /\/fleet\/vehicles$/ },
  { menu: "Sürücüler", url: /\/fleet\/drivers$/ },
  { menu: "Depo", url: /\/warehouse$/ },
  { menu: "Gümrük", url: /\/customs$/ },
  { menu: "Entegrasyonlar", url: /\/integrations$/ },
  { menu: "Raporlar", url: /\/reports/ },
  { menu: "Kullanıcılar", url: /\/users$/ },
  { menu: "Ana Sayfa", url: /\/dashboard$/ },
];

test("bütün modüller menüden açılır", async ({ page }) => {
  await login(page, tenantState());
  const nav = page.getByRole("navigation");
  for (const module of MODULES) {
    await nav.getByRole("link", { name: module.menu, exact: true }).click();
    await expect(page).toHaveURL(module.url);
    await expect(page.getByRole("progressbar")).toHaveCount(0);
    await expect(page.getByText("Bir sorun oluştu")).toHaveCount(0);
  }
});

test("sefer detay adresinin sonu silinince sefer listesi açılır", async ({ page }) => {
  await login(page, tenantState());
  await page.goto("/operations/shipments");
  await expect(page).toHaveURL(/\/operations$/);
  await expect(page.getByRole("button", { name: "Yeni sefer" })).toBeVisible();
});

test("Sürücüler menüsünde yalnız Sürücüler seçili; sürücü uygulaması ofis menüsünde yok (P4b-F0)", async ({
  page,
}) => {
  await login(page, tenantState());
  const nav = page.getByRole("navigation", { name: "Ana menü" });
  await nav.getByRole("link", { name: "Sürücüler", exact: true }).click();
  await expect(page).toHaveURL(/\/fleet\/drivers$/);
  await expect(nav.locator('[aria-current="page"]')).toHaveCount(1);
  await expect(nav.getByRole("link", { name: "Sürücüler", exact: true })).toHaveAttribute(
    "aria-current",
    "page",
  );
  await expect(nav.locator('a[href="/driver"]')).toHaveCount(0);
});

/** Kalıcı taşma denetimi (P4b-F0): sayfa gövdesi yatay kaydırılmaz. */
const NO_OVERFLOW = [
  { route: "/operations", widths: [1440, 390] },
  { route: "/fleet/drivers", widths: [1440, 390] },
  { route: "/zto-finans/bankalar", widths: [390] },
  { route: "/zto-finans/cari-hareketler", widths: [390] },
  { route: "/zto-finans/transfer-merkezi", widths: [390] },
] as const;

test("sayfalar yatay taşmaz (scrollWidth <= innerWidth)", async ({ page }) => {
  await login(page, tenantState());
  for (const { route, widths } of NO_OVERFLOW) {
    for (const width of widths) {
      await page.setViewportSize({ width, height: width > 600 ? 900 : 844 });
      await page.goto(route);
      await expect(page.getByRole("progressbar")).toHaveCount(0);
      await expect(page.locator("main")).toBeVisible();
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - window.innerWidth,
      );
      expect(overflow, `${route} @ ${width}px`).toBeLessThanOrEqual(0);
    }
  }
});
