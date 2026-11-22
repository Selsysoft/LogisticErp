import { Owner, plate, unique } from "./fixtures";
import { expect, login, tenantState, test } from "./support";

/**
 * P4b-F2: menüden Sürücüler → liste → satır → çekmece; ⋮ menüsünden sürücü adına telefonla izin
 * talebi; bekleyen talep simgesi ve çipi; araç listesinde güncel sürücü bağlantısı.
 */
test("sürücü listesi: satır çekmeceyi açar, ⋮ ile izin kaydı bekleyen talep olarak görünür", async ({
  page,
}) => {
  test.setTimeout(120_000);
  const state = tenantState();
  const owner = await Owner.login(state);
  const branch = await owner.branch(unique("Sürücüler İş Yeri "));
  const vehiclePlate = plate();
  const vehicle = await owner.vehicle(vehiclePlate);
  const driverName = `Liste Sürücü ${unique("")}`;
  const driver = await owner.driver(driverName, branch);
  await owner.request("POST", `/fleet/vehicles/${vehicle}/drivers`, {
    driverId: driver,
    validFrom: new Date().toISOString().slice(0, 10),
  });

  await login(page, state);
  await page
    .getByRole("navigation", { name: "Ana menü" })
    .getByRole("link", { name: "Sürücüler", exact: true })
    .click();
  await expect(page).toHaveURL(/\/fleet\/drivers$/);
  await page.getByRole("textbox", { name: "Ara" }).fill(driverName);
  const row = page.getByRole("row").filter({ hasText: driverName });
  await expect(row).toHaveCount(1);
  await expect(row.getByRole("link", { name: vehiclePlate })).toBeVisible();

  // Satırın boş bir hücresi (kod) çekmeceyi açar.
  await row.getByRole("cell").first().click();
  await expect(page).toHaveURL(new RegExp(`surucu=${driver}`));
  const drawer = page.getByRole("region", { name: new RegExp(driverName) });
  await expect(drawer.getByLabel("Sürücü özeti")).toBeVisible();
  await drawer.getByRole("button", { name: "Kartı kapat" }).click();

  await row.getByRole("button", { name: `${driverName} işlemleri` }).click();
  await page.getByRole("menuitem", { name: "İzin kaydet" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Neden" }).fill("Telefonla bildirdi");
  await dialog.getByRole("button", { name: "Kaydet" }).click();
  await expect(dialog).toHaveCount(0);
  await expect(row.getByRole("img", { name: "1 bekleyen izin talebi" })).toBeVisible();

  await page.getByRole("button", { name: /^Bekleyen talep \d+/ }).click();
  await expect(page).toHaveURL(/durum=PENDING/);
  await expect(row).toHaveCount(1);

  await page.goto(`/fleet/vehicles?ara=${encodeURIComponent(vehiclePlate)}`);
  await expect(page.getByRole("link", { name: driverName })).toHaveAttribute(
    "href",
    `/fleet/drivers?surucu=${driver}`,
  );
});
