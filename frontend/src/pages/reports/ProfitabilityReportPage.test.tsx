// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let rows: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/reports/profitability")) {
      return {
        rows,
        totalElements: rows.length,
        revenueTl: 1000,
        costTl: 600,
        marginTl: 400,
        marginPercent: 40,
      };
    }
    if (path.startsWith("/organization/branches")) {
      return { content: [], page: 0, size: 200, totalElements: 0, totalPages: 0 };
    }
    throw new Error(`yanıt yok ${path}`);
  },
}));

import "../../i18n";
import { ProfitabilityReportPage } from "./ProfitabilityReportPage";

const ROW = {
  key: "a1",
  label: "Müşteri AŞ",
  shipments: 3,
  revenueTl: 1000,
  costTl: 600,
  marginTl: 400,
  marginPercent: 40,
};

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProfitabilityReportPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  rows = [ROW];
});

afterEach(cleanup);

describe("Kârlılık raporu yeni katman (P5-F2b)", { timeout: 30_000 }, () => {
  it("sayfa başlığı + kırıntı, dışa aktarım başlıkta, süzgeç kutusu, kırılım tablosu kutusu", async () => {
    renderPage();
    expect(screen.getByRole("heading", { level: 1, name: "Kârlılık" })).toBeTruthy();
    const crumbs = screen.getByRole("navigation", { name: "Kırıntı yolu" });
    expect(within(crumbs).getByText("Raporlar")).toBeTruthy();
    expect(within(crumbs).queryByRole("link")).toBeNull();
    const header = screen.getByRole("banner");
    expect(within(header).getByRole("button", { name: "Excel" })).toBeTruthy();
    const filters = screen.getByRole("region", { name: "Süzgeç" });
    expect(within(filters).getByRole("combobox", { name: "Kırılım" })).toBeTruthy();
    const table = await screen.findByRole("region", { name: "Müşteri kırılımı" });
    expect(within(table).getByText("Müşteri AŞ")).toBeTruthy();
    expect(screen.getByText("400,00 TL")).toBeTruthy();
  });

  it("tablo altında sayfalamadan bağımsız toplam satırı vardır", async () => {
    renderPage();
    const table = await screen.findByRole("region", { name: "Müşteri kırılımı" });
    const totals = await within(table).findByTestId("table-totals");
    expect(within(totals).getByText("Toplam")).toBeTruthy();
    expect(within(totals).getByText("1.000,00")).toBeTruthy();
    expect(within(totals).getByText("600,00")).toBeTruthy();
    expect(within(totals).getByText("400,00")).toBeTruthy();
  });

  it("şirket kapsamı iş yeri menüsünde sunulur ve dışa aktarım şirketi taşır", async () => {
    renderPage();
    await screen.findByRole("region", { name: "Müşteri kırılımı" });
    expect(calls.some((c) => c.startsWith("/reports/profitability"))).toBe(true);
    expect(calls.every((c) => !c.includes("companyId="))).toBe(true);
  });

  it("kırılım değişince tablo kutusunun başlığı ve sorgu değişir", async () => {
    renderPage();
    await screen.findByRole("region", { name: "Müşteri kırılımı" });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Kırılım" }));
    fireEvent.click(await screen.findByRole("option", { name: "Araç" }));
    expect(await screen.findByRole("region", { name: "Araç kırılımı" })).toBeTruthy();
    await waitFor(() => expect(calls.some((path) => path.includes("group=VEHICLE"))).toBe(true));
    expect(screen.getByText(/etaplara eşit bölünür/)).toBeTruthy();
  });

  it("satır yoksa tablo kutusunda boş durum", async () => {
    rows = [];
    renderPage();
    const table = await screen.findByRole("region", { name: "Müşteri kırılımı" });
    expect(within(table).queryByRole("table")).toBeNull();
  });
});
