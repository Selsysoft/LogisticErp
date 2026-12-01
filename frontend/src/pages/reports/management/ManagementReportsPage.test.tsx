// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let fleetCount = 0;
const downloads: string[] = [];
let gridOverride: unknown = null;
const grid = {
  report: "TRIP_PROFITABILITY",
  title: "Sefer kârlılık",
  period: "2026-11-01 - 2026-11-30",
  columns: [
    { id: "number", label: "Sefer no", type: "text" },
    { id: "date", label: "Tarih", type: "date" },
    { id: "km", label: "Km", type: "number" },
    { id: "profit", label: "Kâr (TL)", type: "money" },
  ],
  rows: [
    ["SF-1", "2026-11-02", 500, 7500],
    ["SF-2", "2026-11-03", null, -3000],
  ],
  totals: ["Toplam", null, 500, 4500],
  notes: ["Faturasız seferin geliri tahminidir."],
};

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/finance/accounts")) {
      return { content: [{ id: "a1", name: "Müşteri A" }] };
    }
    if (path.startsWith("/fleet/")) {
      return {
        content: Array.from({ length: fleetCount }, (_, i) => ({
          id: `f${i}`,
          plate: `34 ABC ${i}`,
          name: `İstasyon ${i}`,
          fullName: `Sürücü ${i}`,
        })),
      };
    }
    return gridOverride ?? grid;
  },
  apiDownload: async (path: string) => {
    downloads.push(path);
  },
}));

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { ManagementReportsPage, managementCellText } from "./ManagementReportsPage";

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

function renderPage(initial = "/") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initial]}>
        <ManagementReportsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  fleetCount = 0;
  downloads.length = 0;
  gridOverride = null;
});
afterEach(cleanup);

describe("Yönetim raporları", () => {
  it("ızgarayı, toplam satırını ve notları gösterir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderPage();
    expect(await screen.findByText("SF-1", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByText("Faturasız seferin geliri tahminidir.")).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (2)")).toBeTruthy();
    expect(totals.getByText("4.500,00")).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/reports/management/trip-profitability"))).toBe(true);
  });

  it("zararına süzgeci sorguya girer, dışa aktarım rapor türünü gönderir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderPage();
    await screen.findByText("SF-1", {}, { timeout: 4000 });
    fireEvent.click(screen.getByLabelText("Yalnız zararına seferler"));
    await screen.findByText("SF-1");
    expect(calls.some((c) => c.includes("lossOnly=true"))).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "CSV" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("/reports/management/export");
    expect(downloads[0]).toContain("report=TRIP_PROFITABILITY");
    expect(downloads[0]).toContain("format=csv");
  });

  it("arama kutusu metin sütunlarını süzer", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage();
    await screen.findByText("SF-2", {}, { timeout: 4000 });
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "sf-1" } });
    expect(screen.queryByText("SF-2")).toBeNull();
    expect(screen.getByText("SF-1")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "yok" } });
    expect(await screen.findByText("Bu süzgeçle kayıt yok.")).toBeTruthy();
  });

  it("arama adresten okunur ve satırları süzer", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage("/?ara=sf-1");
    await screen.findByText("SF-1", {}, { timeout: 4000 });
    expect((screen.getByLabelText("Ara") as HTMLInputElement).value).toBe("sf-1");
    expect(screen.queryByText("SF-2")).toBeNull();
  });

  it("seçim listesi 200 kayıtta kesilmişse uyarı gösterir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    fleetCount = 200;
    renderPage();
    expect(
      (await screen.findAllByText("İlk 200 kayıt listeleniyor; diğerleri için aramayı kullanın."))
        .length,
    ).toBeGreaterThan(0);
  });

  it("izinsiz kullanıcıya erişim yok durumu gösterir", () => {
    login(["REPORT_VIEW"]);
    renderPage();
    expect(screen.getByText("Görebileceğiniz bir yönetim raporu yok.")).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/reports/"))).toBe(false);
  });

  it("hücre metni türe göre biçimlenir", () => {
    expect(managementCellText("money", 1234.5)).toBe("1.234,50");
    expect(managementCellText("number", 3)).toBe("3");
    expect(managementCellText("date", "2026-11-02")).toBe("02.11.2026");
    expect(managementCellText("text", null)).toBe("—");
    expect(managementCellText("text", "x")).toBe("x");
  });

  it("müşteri karnesi teslim sorunu sütunlarını (adet, yüzde) gösterir (P16)", async () => {
    gridOverride = {
      report: "CUSTOMER_SCORECARD",
      title: "Müşteri hizmet karnesi",
      period: "2026-11-01 - 2026-11-30",
      columns: [
        { id: "customer", label: "Müşteri", type: "text" },
        { id: "deliveryIssues", label: "Teslim sorunlu sefer", type: "number" },
        { id: "deliveryIssueRate", label: "Teslim sorunlu %", type: "percent" },
        { id: "shortDeliveries", label: "Eksik teslim", type: "number" },
        { id: "damagedDeliveries", label: "Hasarlı teslim", type: "number" },
      ],
      rows: [["Müşteri A", 3, 12.5, 2, 1]],
      totals: null,
      notes: [],
    };
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderPage("/?report=customerScorecard");
    expect(await screen.findByText("Müşteri A", {}, { timeout: 4000 })).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/reports/management/customer-scorecard"))).toBe(true);
    for (const header of [
      "Teslim sorunlu sefer",
      "Teslim sorunlu %",
      "Eksik teslim",
      "Hasarlı teslim",
    ]) {
      expect(screen.getByText(header)).toBeTruthy();
    }
    expect(screen.getByText("12,50")).toBeTruthy();
  });
});
