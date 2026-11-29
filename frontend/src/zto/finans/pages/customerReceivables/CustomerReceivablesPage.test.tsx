// @vitest-environment jsdom
import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../../i18n";
import type { CustomerReceivableRow } from "../../../../pages/finance/customerReceivablesApi";
import { apiError, fakeApi, headers, renderAt, signIn } from "../definitions/definitionTestUtils";
import { CustomerReceivablesPage } from "./CustomerReceivablesPage";
import { netClass, rowId, totalRecords, totalsByCurrency } from "./customerReceivablesLogic";

vi.mock("../../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../../api/client")>()),
  apiGet: (path: string) => fakeApi.request("GET", path),
  apiRequest: (method: string, path: string, body?: unknown) => fakeApi.request(method, path, body),
}));

function row(extra: Partial<CustomerReceivableRow>): CustomerReceivableRow {
  return {
    accountId: "a1",
    accountCode: "M-001",
    accountName: "Acar Gıda",
    currency: "TRY",
    recordCount: 2,
    receivableTotal: 1500,
    collectionTotal: 400,
    netAmount: 1100,
    firstDate: "2026-01-05",
    lastDate: "2026-03-10",
    ...extra,
  };
}

const ROWS = [
  row({}),
  row({
    accountId: "a2",
    accountCode: "M-002",
    accountName: "Bora Tekstil",
    recordCount: 1,
    receivableTotal: 100,
    collectionTotal: 300,
    netAmount: -200,
  }),
  row({
    accountId: "a1",
    currency: "USD",
    recordCount: 1,
    receivableTotal: 50,
    collectionTotal: 0,
    netAmount: 50,
  }),
];

function render() {
  return renderAt("/zto-finans/musteri-alacaklari", {
    "musteri-alacaklari": <CustomerReceivablesPage />,
  });
}

beforeEach(() => {
  fakeApi.reset();
  signIn(["FINANCE_VIEW"]);
});
afterEach(cleanup);
vi.setConfig({ testTimeout: 20_000 });

describe("customerReceivablesLogic", () => {
  it("para birimi başına toplamlar, kayıt toplamı, net rengi ve satır kimliği", () => {
    expect(totalsByCurrency(ROWS)).toEqual([
      { currency: "TRY", receivable: 1600, collection: 700, net: 900 },
      { currency: "USD", receivable: 50, collection: 0, net: 50 },
    ]);
    expect(totalsByCurrency([])).toEqual([]);
    expect(totalRecords(ROWS)).toBe(4);
    expect([netClass(1), netClass(-1), netClass(0)]).toEqual([
      "text-danger",
      "text-warning",
      "text-muted",
    ]);
    expect(rowId(ROWS[2])).toBe("a1:USD");
  });
});

describe("CustomerReceivablesPage", () => {
  it("ZTO sütunları, tutar renkleri, alt toplam ve Detayları Gör bağlantısı", async () => {
    fakeApi.on("GET", "/finance/customer-receivables", ROWS);
    render();
    expect(await screen.findByRole("heading", { name: /Alacak Hesapları Paneli/ })).toBeTruthy();
    expect(screen.getByRole("heading", { name: /Alacak Hesapları - Tüm İşlemler/ })).toBeTruthy();
    const bora = (await screen.findByText("Bora Tekstil")).closest("tr") as HTMLElement;
    expect(headers()).toEqual([
      "Müşteri",
      "Kayıt Sayısı",
      "Toplam Tutar",
      "Tahsilatlar",
      "Net Alacak",
      "İlk Tarih",
      "Son Tarih",
      "İşlemler",
    ]);
    const cells = Array.from(bora.children, (td) => td.textContent);
    expect(cells.slice(0, 7)).toEqual([
      "Bora TekstilID: M-002",
      "1",
      "100,00 ₺",
      "300,00 ₺",
      "-200,00 ₺",
      "05.01.2026",
      "10.03.2026",
    ]);
    expect(bora.children[4].querySelector("strong")?.className).toBe("text-warning");
    expect(bora.children[3].querySelector("strong")?.className).toBe("text-success");
    const usd = screen.getAllByText("Acar Gıda")[1].closest("tr") as HTMLElement;
    expect(usd.children[3].textContent).toBe("0 $");
    const details = within(bora).getByRole("link", { name: /Detayları Gör: Bora Tekstil/ });
    expect(details.getAttribute("href")).toBe(
      "/zto-finans/cari-kartlar/a2/hareketler?currency=TRY",
    );
    const foot = document.querySelector("#dataTable tfoot tr") as HTMLElement;
    expect(foot.children[1].textContent).toBe("4");
    expect(foot.children[2].textContent).toBe("1.600,00 ₺50,00 $");
    expect(foot.children[4].querySelector("strong")?.className).toBe("text-danger");
    expect(screen.getByRole("link", { name: /Tahsilatlar/ }).getAttribute("href")).toBe(
      "/zto-finans/tahsilatlar",
    );
    expect(document.querySelector(".zto-finans")?.className).toContain("zto-page-account-credits");
    // Arama: müşteri kodu ile süzülür.
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "M-002" } });
    expect(await screen.findByText("Bora Tekstil")).toBeTruthy();
    expect(screen.queryByText("Acar Gıda")).toBeNull();
  });

  it("boş liste ve yükleme hatası", async () => {
    fakeApi.on("GET", "/finance/customer-receivables", () => {
      throw apiError(500, "INTERNAL", "Sunucu hatası");
    });
    render();
    const alert = await screen.findByRole("alert");
    expect(alert.textContent).toContain("Alacak hesapları yüklenemedi: Sunucu hatası");
    cleanup();
    fakeApi.on("GET", "/finance/customer-receivables", []);
    render();
    expect(await screen.findByText("Alacak kaydı olan müşteri carisi yok.")).toBeTruthy();
    const foot = document.querySelector("#dataTable tfoot tr") as HTMLElement;
    expect(foot.children[2].textContent).toBe("-");
  });
});
