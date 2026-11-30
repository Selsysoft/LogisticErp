// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
const downloads: string[] = [];
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/reports/fleet/vehicle-profitability")) {
      return {
        rows: [
          {
            vehicleId: "v1",
            plate: "34ABC1",
            kind: "TRACTOR",
            tripCount: 3,
            totalKm: 1000,
            revenueTl: 5000,
            netProfitTl: 1500,
          },
          {
            vehicleId: "v2",
            plate: "06XYZ2",
            kind: "TRUCK",
            tripCount: 2,
            totalKm: 500,
            revenueTl: 2000,
            netProfitTl: 500,
          },
        ],
      };
    }
    if (path.startsWith("/reports/fleet/vehicle-ledger")) {
      return {
        content: [
          {
            id: "e1",
            date: "2026-11-02",
            type: "FUEL",
            description: "Mazot",
            km: 0,
            liters: 120,
            amountTl: 3000,
          },
        ],
      };
    }
    if (path.startsWith("/reports/fleet/fuel-purchases")) {
      return {
        rows: [
          {
            id: "f1",
            date: "2026-11-03",
            plate: "34ABC1",
            station: "Opet Gebze",
            liters: 100,
            amountTl: 3000,
            netTl: 2500,
          },
          {
            id: "f2",
            date: "2026-11-04",
            plate: "06XYZ2",
            station: "Shell Ankara",
            liters: 50,
            amountTl: 1500,
            netTl: 1250,
          },
        ],
      };
    }
    if (path.startsWith("/reports/fleet/maintenance-plan")) {
      return {
        rows: [
          {
            vehicleId: "v1",
            plate: "34ABC1",
            serviceDate: "2026-10-01",
            state: "OVERDUE",
            dayDelta: 12,
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/aging")) {
      return [
        {
          accountId: "a1",
          accountCode: "C1",
          accountName: "Alfa AŞ",
          currency: "TRY",
          notDue: 100,
          total: 300,
          tlTotal: 300,
        },
        {
          accountId: "a2",
          accountCode: "C2",
          accountName: "Beta Ltd",
          currency: "EUR",
          notDue: 10,
          total: 10,
          tlTotal: 400,
        },
      ];
    }
    if (path.startsWith("/finance/reports/daily")) {
      return {
        rows: [
          {
            id: "s1",
            settlementDate: "2026-11-05",
            fundName: "Kasa",
            accountName: "Alfa AŞ",
            method: "CASH",
            money: { amount: "250.00", currency: "TRY" },
          },
        ],
      };
    }
    if (path.startsWith("/organization/branches")) {
      return page([]);
    }
    if (path.startsWith("/fleet/vehicles")) {
      return page([{ id: "v1", plate: "34ABC1" }]);
    }
    if (path.startsWith("/fleet/fuel-stations")) {
      return page([{ id: "st1", name: "Opet Gebze" }]);
    }
    throw new Error(`yanıt yok ${path}`);
  },
  apiDownload: async (path: string) => {
    downloads.push(path);
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { FinanceExtReportPage } from "./FinanceExtReportPage";
import { FuelReportPage } from "./FuelReportPage";
import { MaintenanceReportPage } from "./MaintenanceReportPage";
import { VehiclesReportPage } from "./VehiclesReportPage";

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

describe("Araç rapor sekmesi", () => {
  it("kârlılığı toplam satırıyla gösterir", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW", "FINANCIAL_VIEW"]);
    renderPage(<VehiclesReportPage />);
    expect(await screen.findByText("34ABC1", {}, { timeout: 4000 })).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (2)")).toBeTruthy();
    expect(totals.getByText("7.000,00")).toBeTruthy();
    expect(totals.getByText("2.000,00")).toBeTruthy();
    expect(screen.getByText("Çekici")).toBeTruthy();
  });

  it("FINANCIAL_VIEW yoksa mali sütunlar yok", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW"]);
    renderPage(<VehiclesReportPage />);
    expect(await screen.findByText("34ABC1", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Gelir (TL)" })).toBeNull();
    expect(screen.getByRole("columnheader", { name: "Toplam km" })).toBeTruthy();
  });

  it("arama satırı süzer, dışa aktarım süzgeçleri taşır", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW"]);
    renderPage(<VehiclesReportPage />);
    await screen.findByText("34ABC1", {}, { timeout: 4000 });
    fireEvent.change(screen.getByRole("searchbox", { name: "Ara" }), {
      target: { value: "06xyz" },
    });
    expect(screen.queryByText("34ABC1")).toBeNull();
    expect(screen.getByText("06XYZ2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    fireEvent.click(screen.getByRole("button", { name: "CSV" }));
    await vi.waitFor(() => expect(downloads.length).toBe(2));
    expect(downloads[0]).toContain(
      "/reports/fleet/export?report=VEHICLE_PROFITABILITY&format=xlsx",
    );
    expect(downloads[0]).toContain("from=");
    expect(downloads[1]).toContain("format=csv");
  });

  it("araç dökümü araç seçilmeden sorgu atmaz, seçince araçla çağırır", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW"]);
    renderPage(<VehiclesReportPage />);
    await screen.findByText("34ABC1", {}, { timeout: 4000 });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Rapor" }));
    fireEvent.click(await screen.findByRole("option", { name: "Araç dökümü" }));
    expect(
      await screen.findByText("Araç dökümü tek araç için alınır; süzgeçten bir araç seçin."),
    ).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/reports/fleet/vehicle-ledger"))).toBe(false);
    fireEvent.mouseDown(screen.getAllByRole("combobox", { name: "Araç" })[0]);
    fireEvent.click(await screen.findByRole("option", { name: "34ABC1" }));
    expect(await screen.findByText("Mazot", {}, { timeout: 4000 })).toBeTruthy();
    expect(
      calls.some(
        (c) => c.startsWith("/reports/fleet/vehicle-ledger") && c.includes("vehicleId=v1"),
      ),
    ).toBe(true);
  });

  it("izin yoksa erişim yok durumu gösterilir", async () => {
    login(["REPORT_VIEW"]);
    renderPage(<VehiclesReportPage />);
    expect(await screen.findByText("Görebileceğiniz bir rapor yok.")).toBeTruthy();
  });
});

describe("Yakıt rapor sekmesi", () => {
  it("istasyon süzgeci sorguya girer, toplamlar yazılır", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW", "FINANCIAL_VIEW"]);
    renderPage(<FuelReportPage />);
    expect(await screen.findByText("Opet Gebze", {}, { timeout: 4000 })).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("150,00")).toBeTruthy();
    expect(totals.getByText("4.500,00")).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "İstasyon" }));
    fireEvent.click(await screen.findByRole("option", { name: "Opet Gebze" }));
    await vi.waitFor(() =>
      expect(
        calls.some(
          (c) => c.startsWith("/reports/fleet/fuel-purchases") && c.includes("stationId=st1"),
        ),
      ).toBe(true),
    );
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("report=FUEL_PURCHASES");
    expect(downloads[0]).toContain("stationId=st1");
  });
});

describe("Bakım rapor sekmesi", () => {
  it("bakım planı durumunu etiketler", async () => {
    login(["REPORT_VIEW", "FLEET_VIEW"]);
    renderPage(<MaintenanceReportPage />);
    expect(await screen.findByText("34ABC1", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByText("Gecikmiş")).toBeTruthy();
  });
});

describe("Finans (ek) rapor sekmesi", () => {
  it("yaşlandırmada para birimi karışıksa yalnız TL karşılığını toplar", async () => {
    login(["FINANCE_VIEW"]);
    renderPage(<FinanceExtReportPage />);
    expect(await screen.findByText("Alfa AŞ", {}, { timeout: 4000 })).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("700,00")).toBeTruthy();
    expect(totals.queryByText("310,00")).toBeNull();
    expect(
      calls.some((c) => c.startsWith("/finance/reports/aging") && c.includes("type=RECEIVABLE")),
    ).toBe(true);
    // P11-F1 (R.2): tarih tabanı ortak süzgeç çubuğunda; seçim sorguya girer.
    expect(calls.some((c) => c.includes("basis=TRANSACTION"))).toBe(true);
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Tarih tabanı" }));
    fireEvent.click(await screen.findByRole("option", { name: "Vade tarihi" }));
    await vi.waitFor(() =>
      expect(
        calls.some((c) => c.startsWith("/finance/reports/aging") && c.includes("basis=DUE")),
      ).toBe(true),
    );
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("/finance/reports/aging/export?format=xlsx");
  });

  it("günlük ödeme ve tahsilat raporuna geçilir, tutar tek para biriminde toplanır", async () => {
    login(["FINANCE_VIEW"]);
    renderPage(<FinanceExtReportPage />);
    await screen.findByText("Alfa AŞ", {}, { timeout: 4000 });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Rapor" }));
    fireEvent.click(await screen.findByRole("option", { name: "Günlük ödeme ve tahsilat" }));
    expect(await screen.findByText("Kasa", {}, { timeout: 4000 })).toBeTruthy();
    expect(
      calls.some((c) => c.startsWith("/finance/reports/daily") && c.includes("type=COLLECTION")),
    ).toBe(true);
    expect(within(screen.getByTestId("report-totals")).getByText("250,00")).toBeTruthy();
  });
});
