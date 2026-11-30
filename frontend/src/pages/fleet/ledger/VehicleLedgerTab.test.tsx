// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useAuthStore } from "../../../auth/authStore";
import "../../../i18n";
import { VehicleLedgerTab } from "./VehicleLedgerTab";

configure({ asyncUtilTimeout: 5000 });

const calls: string[] = [];
const downloads: string[] = [];

const ENTRIES = [
  {
    id: "e1",
    date: "2026-11-10",
    type: "TRIP",
    description: "Mersin seferi",
    status: "DELIVERED",
    driverName: "Ali Demir",
    km: 800,
    liters: null,
    amountTl: 50000,
    expense: false,
  },
  {
    id: "e2",
    date: "2026-11-11",
    type: "COST_SHARE",
    description: "Köprü payı",
    status: null,
    driverName: null,
    km: null,
    liters: null,
    amountTl: 300,
    expense: false,
  },
];

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: async (path: string) => {
      calls.push(path);
      if (path.includes("/ledger")) {
        return {
          content: path.includes("type=EXPENSE") ? [ENTRIES[1]] : ENTRIES,
          page: 0,
          size: 20,
          totalElements: 2,
          summary: {
            tripCount: 3,
            totalKm: 1234,
            totalLiters: 400,
            litersPer100Km: 32.4,
            costPerKm: 11,
            fuelTlPerKm: 7,
            revenueTl: 90000,
            expenseTl: 20000,
            netProfitTl: 70000,
          },
        };
      }
      if (path.includes("/driver-breakdown"))
        return [
          {
            driverId: "d1",
            driverName: "Ali Demir",
            tripCount: 2,
            km: 900,
            liters: 300,
            litersPer100Km: 33.3,
            fuelAmountTl: 12000,
            driverExpenseTl: 800,
          },
        ];
      if (path.includes("/fuel-allocation"))
        return {
          trips: [
            {
              legId: "l1",
              shipmentId: "s1",
              shipmentNumber: "SF-1",
              driverName: "Ali Demir",
              km: 800,
              liters: 260,
              litersPer100Km: 32.5,
              driverLitersPer100Km: 33.3,
              amountTl: 9000,
              tlPerKm: 11.25,
            },
          ],
        };
      throw new Error(`beklenmeyen istek ${path}`);
    },
  };
});

function renderTab() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <VehicleLedgerTab vehicleId="v1" />
    </QueryClientProvider>,
  );
}

function setPermissions(permissions: string[]) {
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
  calls.length = 0;
  setPermissions(["FLEET_VIEW", "FINANCIAL_VIEW"]);
});
afterEach(cleanup);

describe("VehicleLedgerTab", { timeout: 30_000 }, () => {
  it("özet, döküm satırları, sefer tüketimi ve sürücü kırılımı çizilir; masraf payı görünür", async () => {
    renderTab();
    expect(await screen.findByText("Köprü payı")).toBeTruthy();
    expect(screen.getByText("Net kâr")).toBeTruthy();
    expect(screen.getByText("Masraf payı")).toBeTruthy();
    const trips = await screen.findByRole("region", { name: "Sefer başına yakıt tüketimi" });
    expect(within(trips).getByText("SF-1")).toBeTruthy();
    expect(within(trips).getByText("33,30")).toBeTruthy();
    const breakdown = await screen.findByRole("region", { name: "Araç sürücü kırılımı" });
    expect(within(breakdown).getByText("Ali Demir")).toBeTruthy();
    expect(
      within(breakdown).getByRole("columnheader", { name: "Sürücü masrafı (TL)" }),
    ).toBeTruthy();
  });

  it("Giderler görünümü type=EXPENSE ister; tür süzgeci type gönderir", async () => {
    renderTab();
    await screen.findByText("Mersin seferi");
    fireEvent.mouseDown(screen.getByRole("combobox", { name: /Tür/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Yakıt" }));
    await screen.findByText("Mersin seferi");
    expect(calls.some((c) => c.includes("/ledger") && c.includes("type=FUEL"))).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Giderler" }));
    await vi.waitFor(() =>
      expect(calls.some((c) => c.includes("/ledger") && c.includes("type=EXPENSE"))).toBe(true),
    );
    await vi.waitFor(() => expect(screen.queryByText("Mersin seferi")).toBeNull());
    expect(screen.queryByRole("combobox", { name: /Tür/ })).toBeNull();
  });

  it("tarih alanı from/to gönderir", async () => {
    renderTab();
    await screen.findByText("Mersin seferi");
    const input = screen.getByLabelText("Başlangıç tarihi");
    fireEvent.change(input, { target: { value: "01.11.2026" } });
    fireEvent.blur(input);
    await vi.waitFor(() => expect(calls.some((c) => c.includes("from=2026-11-01"))).toBe(true));
  });

  it("FINANCIAL_VIEW yoksa mali özet ve sütunlar çizilmez", async () => {
    setPermissions(["FLEET_VIEW"]);
    renderTab();
    await screen.findByText("Mersin seferi");
    expect(screen.queryByText("Net kâr")).toBeNull();
    expect(screen.queryByText("Gelir")).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Tutar (TL)" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Sürücü masrafı (TL)" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Yakıt (TL)" })).toBeNull();
    expect(screen.getByText("Toplam km")).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Sürücü ort." })).toBeTruthy();
  });

  it("Excel/PDF düğmeleri sunucu dışa aktarımını mevcut süzgeçle çağırır", async () => {
    renderTab();
    await screen.findByText("Mersin seferi");
    fireEvent.click(screen.getByRole("button", { name: "PDF indir" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("/reports/fleet/export?");
    expect(downloads[0]).toContain("report=VEHICLE_LEDGER");
    expect(downloads[0]).toContain("vehicleId=v1");
    expect(downloads[0]).toContain("format=PDF");
    expect(downloads[0]).toContain("arac-dokumu.pdf");
  });
});
