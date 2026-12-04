// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

let tour: unknown = undefined;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const get = async (path: string): Promise<unknown> => {
    if (path.endsWith("/profit/detail")) {
      return {
        shipmentId: "s1",
        invoiced: true,
        revenue: { tl: 500000, usd: 12500 },
        revenueDate: "2026-11-01",
        revenueUsdRate: 40,
        costs: [
          { kind: "FUEL", amount: { tl: 30000, usd: 750 } },
          { kind: "DRIVER_TRIP_FEE", amount: { tl: 100000, usd: 2500 } },
        ],
        cost: { tl: 130000, usd: 3250 },
        sections: [
          { kind: "DRIVER", amount: { tl: 100000, usd: 2500 } },
          { kind: "FIXED", amount: { tl: 4000, usd: 100 } },
          { kind: "OPERATION", amount: { tl: 30000, usd: 750 } },
        ],
        margin: { tl: 370000, usd: 9250 },
        marginPercentTl: 74,
        marginPercentUsd: 74,
        groups: [
          {
            key: "DRIVER",
            total: { tl: 100000, usd: 2500 },
            lines: [
              {
                kind: "DRIVER_TRIP_FEE",
                label: null,
                amount: { tl: 100000, usd: 2500 },
                currency: "TRY",
                originalAmount: 100000,
                date: "2026-11-01",
                usdRate: 40,
                info: false,
              },
              {
                kind: "TRIP_FEE_OFFSET",
                label: null,
                amount: { tl: 28000, usd: 700 },
                currency: "TRY",
                originalAmount: 28000,
                date: "2026-11-01",
                usdRate: 40,
                info: true,
              },
            ],
          },
          {
            key: "FIXED_TRACTOR",
            total: { tl: 4000, usd: 100 },
            lines: [
              {
                kind: "FIXED_SHARE",
                label: "Kasko 34 AB 1",
                amount: { tl: 4000, usd: 100 },
                currency: "TRY",
                originalAmount: 4000,
                date: "2026-11-30",
                usdRate: 40,
                info: false,
              },
            ],
          },
          {
            key: "OPERATION",
            total: { tl: 30000, usd: 750 },
            lines: [
              {
                kind: "FUEL",
                label: "Mazot",
                amount: { tl: 30000, usd: 750 },
                currency: "TRY",
                originalAmount: 30000,
                date: "2026-11-01",
                usdRate: 40,
                info: false,
                source: "VEHICLE_EXPENSE",
                sourceId: "ve1",
              },
            ],
          },
        ],
        usdMissing: 0,
      };
    }
    if (path.includes("/by-shipment/")) return tour;
    if (path.includes("/shipment-drafts")) {
      return [
        {
          shipmentId: "s1",
          number: "SV-2026-000024",
          origin: "İstanbul",
          destination: "Moskova",
          customerName: "ACME Lojistik",
          status: "IN_TRANSIT",
          branchId: "b1",
          tractorId: "v1",
          tractorPlate: "34 AB 1",
          trailerId: null,
          trailerPlate: null,
          driverId: "d1",
          driverName: "Ali Veli",
          startDate: "2026-11-01",
          endDate: "2026-11-05",
        },
      ];
    }
    if (path.startsWith("/fleet/vehicles") || path.startsWith("/fleet/drivers")) {
      return { content: [], totalElements: 0 };
    }
    if (path.startsWith("/organization/branches")) {
      return { content: [{ id: "b1", code: "IST", name: "İstanbul", active: true }] };
    }
    if (path.startsWith("/finance/currencies")) return [{ code: "USD", name: "USD" }];
    return {};
  };
  return { ...original, apiGet: get };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ProfitTab } from "./ProfitTab";
import type { Shipment } from "./types";

function renderTab(shipment: Partial<Shipment> = { id: "s1" }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProfitTab shipment={shipment as Shipment} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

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

beforeEach(() => {
  tour = undefined;
  login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("sefer kârlılığı sekmesi (2026-12-03)", { timeout: 30_000 }, () => {
  it("2026-12-04: varsayılan USD; detay paneli ve TL anahtarı", async () => {
    renderTab();
    expect(await screen.findByText("12.500,00 $")).toBeTruthy();
    expect(screen.getByText("Maliyet ve hak ediş detayları")).toBeTruthy();
    expect(screen.getByText(/^Çekici sabit payları/)).toBeTruthy();
    expect(screen.getByText("Kasko 34 AB 1")).toBeTruthy();
    expect(screen.getByText(/Resmi maaştan mahsup/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "TL" }));
    expect(await screen.findByText("500.000,00 TL")).toBeTruthy();
    expect(screen.queryByText("12.500,00 $")).toBeNull();
  });

  it("DA-22: gider = hak ediş + sabit pay + sefer giderleri; tabloda yalnız sefer giderleri", async () => {
    renderTab();
    expect((await screen.findAllByText(/Şoför sefer ücreti/)).length).toBeGreaterThan(0);
    expect(screen.getAllByText("Turun sabit payları").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Sefer giderleri").length).toBeGreaterThan(0);
    const table = screen.getByRole("table", { name: /Bu sefere işlenen giderler/ });
    expect(table.textContent).toContain("Mazot");
    expect(table.textContent).toContain("Araç gideri (yakıt/masraf kaydı)");
    // Hak ediş ve sabit pay satırları sefer giderleri tablosunda yok.
    expect(table.textContent).not.toContain("Kasko 34 AB 1");
    expect(table.textContent).not.toMatch(/Şoför sefer ücreti/);
    expect(await screen.findByText(/bir tura \(Sefer Hesabı\) bağlı değil/)).toBeTruthy();
    // Filo düzenleme izni yoksa tur açma düğmesi yok.
    expect(screen.queryByRole("button", { name: "Bu sefer için tur aç" })).toBeNull();
  });

  it("DA-22: tursuz seferde Tur aç; sefer seçili gelir, alanlar seferden dolar", async () => {
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW", "FLEET_EDIT"]);
    renderTab();
    fireEvent.click(await screen.findByRole("button", { name: "Bu sefer için tur aç" }));
    expect(await screen.findByRole("dialog", { name: "Yeni tur" })).toBeTruthy();
    expect(await screen.findByDisplayValue("İstanbul → Moskova")).toBeTruthy();
    expect(screen.getByDisplayValue("ACME Lojistik")).toBeTruthy();
  });

  it("DA-20b P5: araçlı seferde filo düzenleme izniyle Yakıt ekle düğmesi", async () => {
    const legs = [{ id: "l1", vehicleId: "v1", vehiclePlate: "34 AB 1", driverId: "d1" }];
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW", "FLEET_EDIT"]);
    renderTab({ id: "s1", legs } as unknown as Partial<Shipment>);
    expect(await screen.findByRole("button", { name: "Yakıt ekle" })).toBeTruthy();
    cleanup();
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW"]);
    renderTab({ id: "s1", legs } as unknown as Partial<Shipment>);
    expect(await screen.findByText("Mazot")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Yakıt ekle" })).toBeNull();
    // Araçsız seferde de düğme yok.
    cleanup();
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW", "FLEET_EDIT"]);
    renderTab();
    expect(await screen.findByText("Mazot")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Yakıt ekle" })).toBeNull();
  });

  it("mali izin yoksa yalnız bilgi notu", async () => {
    login(["SHIPMENT_VIEW"]);
    renderTab();
    expect(await screen.findByText(/mali veri görme izni/)).toBeTruthy();
    expect(screen.queryByText("Mazot")).toBeNull();
  });
});
