// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
const downloads: string[] = [];

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/reports/trips")) {
      return {
        rows: [
          {
            shipmentId: "s1",
            number: "SF-1",
            customer: "Alfa AŞ",
            status: "DELIVERED",
            tonnage: 10,
            revenueTl: 1000,
            costTl: 600,
            marginTl: 400,
            waitingHours: 5,
            waitingHourlyRate: 400,
            waitingAmount: 2000,
            stopCharges: 150,
            currency: "TRY",
          },
          {
            shipmentId: "s2",
            number: "SF-2",
            customer: "Beta AŞ",
            status: "PLANNED",
            tonnage: 5,
            revenueTl: 500,
            costTl: 100,
            marginTl: 400,
          },
        ],
      };
    }
    if (path.startsWith("/reports/customer-profitability")) {
      return {
        rows: [{ accountId: "a1", customer: "Alfa AŞ", shipments: 3, revenueTl: 900, invoices: 2 }],
      };
    }
    if (path.startsWith("/reports/profit-tonnage")) {
      return { rows: [{ key: "k", label: "İstanbul", shipments: 2, tonnage: 7 }] };
    }
    if (path.startsWith("/organization/branches")) {
      return { content: [], page: 0, size: 200, totalElements: 0, totalPages: 0 };
    }
    if (path.startsWith("/finance/accounts")) {
      return { content: [{ id: "acc-1", name: "Alfa AŞ" }] };
    }
    throw new Error(`yanıt yok ${path}`);
  },
  apiDownload: async (path: string) => {
    downloads.push(path);
  },
}));

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { CustomersReportPage } from "../CustomersReportPage";
import { TripsReportPage } from "../TripsReportPage";

function login(permissions: string[]) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions,
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
}

function renderPage(ui: React.ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  downloads.length = 0;
});
afterEach(cleanup);

describe("Sefer rapor sekmesi", () => {
  it("tabloyu, toplam satırını ve mali sütunları gösterir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderPage(<TripsReportPage />);
    expect(await screen.findByText("SF-1", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Gelir (TL)" })).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (2)")).toBeTruthy();
    expect(totals.getByText("15,00")).toBeTruthy();
    expect(totals.getByText("1.500,00")).toBeTruthy();
    // R.15 (P9-B2): bekleme saati, ücreti, tutarı ve durak masrafı.
    expect(screen.getByRole("columnheader", { name: "Bekleme (saat)" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Saat ücreti" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Durak masrafı" })).toBeTruthy();
    expect(screen.getByText("2.000,00")).toBeTruthy();
  });

  it("FINANCIAL_VIEW yoksa mali sütunlar yok", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage(<TripsReportPage />);
    expect(await screen.findByText("SF-1", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Gelir (TL)" })).toBeNull();
    expect(screen.getByRole("columnheader", { name: "Tonaj" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Bekleme (saat)" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Saat ücreti" })).toBeNull();
  });

  it("durum süzgeci sorguya girer, arama satırı süzer", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage(<TripsReportPage />);
    await screen.findByText("SF-1", {}, { timeout: 4000 });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Durum" }));
    fireEvent.click(await screen.findByRole("option", { name: "Planlandı" }));
    expect(await screen.findByText("SF-1")).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/reports/trips") && c.includes("status=PLANNED"))).toBe(
      true,
    );
    fireEvent.change(screen.getByRole("searchbox", { name: "Ara" }), {
      target: { value: "beta" },
    });
    expect(screen.queryByText("SF-1")).toBeNull();
    expect(screen.getByText("SF-2")).toBeTruthy();
  });

  it("Excel ve CSV düğmeleri sunucu dışa aktarım ucunu süzgeçlerle çağırır", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage(<TripsReportPage />);
    await screen.findByText("SF-1", {}, { timeout: 4000 });
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    fireEvent.click(screen.getByRole("button", { name: "CSV" }));
    await vi.waitFor(() => expect(downloads.length).toBe(2));
    expect(downloads[0]).toContain("/reports/trip-reports/export?report=TRIPS&format=XLSX");
    expect(downloads[0]).toContain("from=");
    expect(downloads[1]).toContain("format=CSV");
  });

  it("kırılım seçilince kâr ve tonaj raporu ilk sütunu kırılım adıyla gösterir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage(<TripsReportPage />);
    await screen.findByText("SF-1", {}, { timeout: 4000 });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Rapor" }));
    fireEvent.click(await screen.findByRole("option", { name: "Kâr ve tonaj" }));
    expect(await screen.findByText("İstanbul", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Müşteri" })).toBeTruthy();
    expect(
      calls.some((c) => c.startsWith("/reports/profit-tonnage") && c.includes("group=CUSTOMER")),
    ).toBe(true);
    // Dışa aktarım ucu kırılımı tonnageGroup adıyla bekler; ekrandaki kırılımla iner.
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("report=PROFIT_TONNAGE");
    expect(downloads[0]).toContain("tonnageGroup=CUSTOMER");
    expect(downloads[0]).not.toContain("&group=");
  });
});

describe("Müşteri rapor sekmesi", () => {
  it("müşteri kârlılığını listeler ve dışa aktarır", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCE_VIEW", "FINANCIAL_VIEW"]);
    renderPage(<CustomersReportPage />);
    expect(await screen.findByText("Alfa AŞ", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByTestId("report-totals")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("report=CUSTOMER_PROFITABILITY");
  });

  it("izin yoksa erişim yok durumu gösterilir", async () => {
    login(["REPORT_VIEW"]);
    renderPage(<CustomersReportPage />);
    expect(await screen.findByText("Görebileceğiniz bir rapor yok.")).toBeTruthy();
  });
});
