// @vitest-environment jsdom
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { ApiError } from "../../../api/client";
import "../../../i18n";
import { facetOption } from "../../../components/filters/facetTestUtils";
import { today } from "../../finance/common";
import { branch, page, pick, signIn } from "../maintenance/testHelpers";
import { FixedCostReconciliationPage, recentMonths } from "./FixedCostReconciliationPage";
import { FixedCostsPage } from "./FixedCostsPage";
import { VehiclePurchaseSection } from "./VehiclePurchaseSection";
import { TourDetailPage } from "./TourDetailPage";
import { ToursPage } from "./ToursPage";
import type { FixedCostReconciliation, TourSheet, VehicleTour } from "./tourTypes";

// Tam paket koşusunda (2 işçi) diyalog çizimleri yavaş: test zaman aşımı describe başına 45 sn.
configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let tours: VehicleTour[] = [];
let sheet: TourSheet;
let tour: VehicleTour;
let fixedCosts: unknown[] = [];
let reconciliation: FixedCostReconciliation;
/** Doluysa apiRequest bu hatayı fırlatır (409 TOUR_OVERLAP gibi). */
let requestError: ApiError | null = null;

const FIN = ["FLEET_VIEW", "FLEET_EDIT", "FINANCIAL_VIEW"];

function makeTour(id: string, over: Partial<VehicleTour> = {}): VehicleTour {
  return {
    id,
    tourNo: `TUR-${id}`,
    companyId: "c1",
    branchId: "b1",
    tractorId: "v1",
    tractorPlate: "34 ABC 123",
    trailerId: "tr1",
    trailerPlate: "34 DRS 01",
    driverId: "d1",
    driverName: "Soner Yılmaz",
    startDate: "2026-10-01",
    endDate: "2026-10-30",
    displayCurrency: "USD",
    startTankLiters: 1500,
    endTankLiters: 380,
    tankPrice: null,
    tankPriceCurrency: null,
    telemetryLiters: 3049,
    telemetryKm: 12560,
    reeferHours: 151,
    reeferDays: null,
    reeferLitersPerUnit: 3.31,
    heaterLiters: 290,
    shortageToleranceLiters: 0,
    shortageLitersManual: null,
    shortagePriceManual: null,
    shortagePriceCurrency: null,
    note: null,
    status: "DRAFT",
    shipmentCount: 2,
    fuelDeductionId: null,
    net: 6849.2,
    closedAt: null,
    closedBy: null,
    createdAt: null,
    createdBy: null,
    updatedAt: null,
    updatedBy: null,
    ...over,
  };
}

/** Soner örneği (14 §1): net 6.849,20 $, ödenecek 676 $. */
function sonerSheet(over: Partial<TourSheet> = {}): TourSheet {
  return {
    tourId: "t1",
    tourNo: "TUR-t1",
    status: "DRAFT",
    displayCurrency: "USD",
    startDate: "2026-10-01",
    endDate: "2026-10-30",
    tractorPlate: "34 ABC 123",
    trailerPlate: "34 DRS 01",
    driverName: "Soner Yılmaz",
    inputs: [
      {
        shipmentId: "s1",
        number: "SF-1",
        route: "İstanbul → Bakü",
        customerName: "Gidiş Müşterisi",
        date: "2026-10-02",
        originalAmount: 11000,
        originalCurrency: "USD",
        invoiced: true,
        amount: 11000,
      },
      {
        shipmentId: "s2",
        number: "SF-2",
        route: "Bakü → İstanbul",
        customerName: "Dönüş Müşterisi",
        date: "2026-10-18",
        originalAmount: 3800,
        originalCurrency: "USD",
        invoiced: false,
        amount: 3800,
      },
    ],
    inputsTotal: 14800,
    outputs: [
      {
        source: "DRIVER_EXPENSE",
        sourceId: "x1",
        kind: "PARKING",
        description: "Tır parkı",
        date: "2026-10-05",
        originalAmount: 3000,
        originalCurrency: "RUB",
        amount: 72,
        customerShare: null,
        driverShare: null,
        paidByCompany: false,
      },
      {
        source: "DRIVER_EXPENSE",
        sourceId: "x2",
        kind: "FINE",
        description: "Mazot cezası",
        date: "2026-10-06",
        originalAmount: 104,
        originalCurrency: "USD",
        amount: 104,
        customerShare: null,
        driverShare: null,
        paidByCompany: false,
      },
      {
        source: "ENTITLEMENT",
        sourceId: "e1",
        kind: "T1",
        description: "T1",
        date: "2026-10-18",
        originalAmount: 60,
        originalCurrency: "USD",
        amount: 60,
        customerShare: null,
        driverShare: null,
        paidByCompany: true,
      },
      {
        source: "ENTITLEMENT",
        sourceId: "e2",
        kind: "TRIP_FEE",
        description: "Sefer ücreti",
        date: "2026-10-30",
        originalAmount: 3000,
        originalCurrency: "USD",
        amount: 3000,
        customerShare: null,
        driverShare: null,
        paidByCompany: false,
      },
      {
        source: "ENTITLEMENT",
        sourceId: "e3",
        kind: "MEAL",
        description: "Yemek",
        date: "2026-10-30",
        originalAmount: 500,
        originalCurrency: "USD",
        amount: 500,
        customerShare: null,
        driverShare: null,
        paidByCompany: false,
      },
    ],
    outputsTotal: 3736,
    outputsRecovered: 0,
    fuelCard: [
      {
        sourceId: "f1",
        kind: "FUEL",
        date: "2026-10-03",
        station: "E100 Azerbaycan",
        abroad: true,
        liters: 3575,
        originalAmount: 2482,
        originalCurrency: "USD",
        amount: 2482,
        unitPrice: 0.69,
        paidByDriver: false,
      },
      {
        sourceId: "f2",
        kind: "ADBLUE",
        date: "2026-10-04",
        station: "E100 AdBlue",
        abroad: true,
        liters: 200,
        originalAmount: 91,
        originalCurrency: "USD",
        amount: 91,
        unitPrice: 0.455,
        paidByDriver: false,
      },
    ],
    fuelCardLiters: 3775,
    fuelCardTotal: 2573,
    tank: {
      startLiters: 1500,
      endLiters: 380,
      price: 0.69,
      priceSource: "WEIGHTED_ABROAD",
      adjustment: -772.8,
    },
    fuelCheck: {
      purchased: 4224,
      consumed: 3964,
      telemetryLiters: 3049,
      reeferLiters: 500,
      heaterLiters: 290,
      expected: 3839,
      toleranceLiters: 0,
      shortageLiters: 125,
      shortagePrice: 0.923,
      shortageAmount: 115.38,
      litersPer100Km: 31.56,
      chargedDeductionId: null,
      chargedAmount: null,
      suggestedAmount: 115.38,
      manual: false,
      manualLiters: null,
      manualPrice: null,
      manualPriceCurrency: null,
      manualPriceDisplay: null,
    },
    fixedShares: [
      fixed("INSURANCE_KASKO", "Sigorta + kasko", 269),
      fixed("DRIVER_INSURANCE", "Şoför sigortası", 240),
      fixed("MAINTENANCE_SHARE", "Genel bakım", 230),
      fixed("TOLL_TAX_INSPECTION", "HGS+MTV+muayene+OSGB", 130),
    ],
    fixedTotal: 869,
    payable: [
      payable("ENTITLEMENT", "DRIVER_EXPENSE", "Şoför masrafları", 176),
      payable("ENTITLEMENT", "TRIP_FEE", "Sefer ücreti", 3000),
      payable("ENTITLEMENT", "MEAL", "Yemek", 500),
      payable("DEDUCTION", "ADVANCE", "Garaj avansı", 3000),
    ],
    payableTotal: 676,
    net: 6849.2,
    warnings: [{ code: "TELEMETRY_MISSING", message: "Seyir verisi eksik: dönüş km yok." }],
    fixedAllocation: "TOUR_MONTHLY",
    allocationDays: null,
    fixedFromSnapshot: false,
    ...over,
  };
}

function fixed(kind: string, label: string, amount: number) {
  return {
    definitionId: `fx-${kind}`,
    kind,
    label,
    period: "MONTH",
    originalAmount: amount,
    originalCurrency: "USD",
    amount,
    days: null as number | null,
  };
}

function payable(direction: string, kind: string, description: string, amount: number) {
  return {
    direction,
    kind,
    sourceId: null,
    description,
    date: "2026-10-30",
    originalAmount: amount,
    originalCurrency: "USD",
    amount,
    proposed: false,
  };
}

/** Mali izin yok: sunucu tutarları boş gönderir. */
function maskedSheet(): TourSheet {
  const base = sonerSheet();
  return {
    ...base,
    inputs: base.inputs.map((row) => ({ ...row, amount: null, originalAmount: null })),
    inputsTotal: null,
    outputsTotal: null,
    fuelCardTotal: null,
    fixedTotal: null,
    payableTotal: null,
    net: null,
    tank: { ...base.tank, price: null, adjustment: null },
    fuelCheck: {
      ...base.fuelCheck,
      shortageAmount: null,
      shortagePrice: null,
      suggestedAmount: null,
    },
  };
}

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/integration/gps/vehicles/v1/odometer")) {
        return {
          vehicleId: "v1",
          from: "2026-10-01",
          to: "2026-10-30",
          startKm: 100000,
          endKm: 112890.5,
          distanceKm: 12890.5,
          readings: 400,
        };
      }
      if (path.startsWith("/fleet/tours/t1/sheet")) return sheet;
      if (path.startsWith("/fleet/tours/fixed-cost-reconciliation")) return reconciliation;
      if (path.startsWith("/fleet/tours/t1/entitlements")) {
        return [
          {
            id: "e1",
            kind: "T1",
            label: "Sınır geçiş ücreti (T1)",
            amount: 60,
            currency: "USD",
            date: "2026-10-18",
            note: null,
            paidByCompany: true,
          },
        ];
      }
      if (path.startsWith("/fleet/tours/t1/candidates")) {
        return [
          {
            shipmentId: "s9",
            number: "SF-9",
            customerId: "k1",
            customerName: "Aday Müşteri",
            origin: "Tiflis",
            destination: "İstanbul",
            pickupDate: "2026-10-20",
            status: "DELIVERED",
            tourId: null,
            tourNo: null,
          },
        ];
      }
      if (path.startsWith("/fleet/tours/shipment-drafts")) {
        return [
          {
            shipmentId: "s7",
            number: "SV-2026-000024",
            origin: "İstanbul",
            destination: "Moskova",
            customerName: "ACME Lojistik",
            status: "IN_TRANSIT",
            branchId: "b1",
            tractorId: "v1",
            tractorPlate: "34 ABC 123",
            trailerId: "tr1",
            trailerPlate: "34 DRS 01",
            driverId: "d1",
            driverName: "Soner Yılmaz",
            startDate: "2026-11-02",
            endDate: "2026-11-09",
          },
        ];
      }
      if (path.startsWith("/fleet/tours/t1")) return tour;
      if (path.startsWith("/fleet/tours")) return page(tours);
      if (path.startsWith("/fleet/fixed-costs/vehicles/v1/purchase")) {
        return {
          vehicleId: "v1",
          price: 100000,
          currency: "USD",
          purchaseDate: "2024-01-01",
          monthlyDepreciation: 1666.67,
        };
      }
      if (path.startsWith("/fleet/fixed-costs")) return fixedCosts;
      if (path.startsWith("/finance/currencies")) {
        return [
          { code: "TRY", name: "Türk lirası" },
          { code: "USD", name: "ABD doları" },
        ];
      }
      if (path.startsWith("/fleet/drivers")) {
        return page([{ id: "d1", fullName: "Soner Yılmaz", code: "S1" }]);
      }
      if (path.startsWith("/fleet/vehicles?kind=TRAILER")) {
        return page([{ id: "tr1", plate: "34 DRS 01", kind: "TRAILER", branchId: "b1" }]);
      }
      if (path.startsWith("/fleet/vehicles")) {
        return page([
          { id: "v1", plate: "34 ABC 123", kind: "TRACTOR", branchId: "b1" },
          { id: "tr1", plate: "34 DRS 01", kind: "TRAILER", branchId: "b1" },
        ]);
      }
      if (path.startsWith("/organization/branches")) return page([branch]);
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      if (requestError) throw requestError;
      return method === "POST" && path === "/fleet/tours" ? makeTour("t9") : {};
    },
    apiDownload: async () => undefined,
  };
});

function Probe() {
  const location = useLocation();
  return <div data-testid="konum">{location.pathname + location.search}</div>;
}

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/fleet/tours" element={<ToursPage />} />
          <Route path="/fleet/tours/fixed-costs" element={<FixedCostsPage />} />
          <Route
            path="/fleet/tours/fixed-cost-reconciliation"
            element={<FixedCostReconciliationPage />}
          />
          <Route path="/fleet/tours/:id" element={<TourDetailPage />} />
        </Routes>
        <Probe />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const sent = (method: string, path: string) =>
  calls.filter((call) => call.method === method && call.path === path);

beforeEach(() => {
  calls.length = 0;
  signIn(FIN);
  tours = [
    makeTour("t1"),
    makeTour("t2", {
      tourNo: "TUR-t2",
      status: "CLOSED",
      driverName: "Emrah Kaya",
      driverId: "d2",
      tractorPlate: "34 XYZ 9",
      trailerPlate: null,
      trailerId: null,
      startDate: "2026-11-01",
      endDate: "2026-11-25",
    }),
  ];
  tour = makeTour("t1");
  sheet = sonerSheet();
  fixedCosts = [];
  requestError = null;
  reconciliation = {
    month: "2026-10",
    currency: "USD",
    monthDays: 31,
    allocation: "TOUR_MONTHLY",
    rows: [
      {
        vehicleId: "v1",
        plate: "34 ABC 123",
        companyId: "c1",
        tourCount: 1,
        tourDays: 30,
        idleDays: 1,
        utilizationPct: 96.77,
        fixedCost: 869,
        allocated: 840.97,
        shipmentAllocated: 0,
        idleShipments: 0,
        difference: 28.03,
      },
      {
        vehicleId: "v2",
        plate: "34 XYZ 9",
        companyId: "c1",
        tourCount: 2,
        tourDays: 31,
        idleDays: 0,
        utilizationPct: 100,
        fixedCost: 869,
        allocated: 1738,
        shipmentAllocated: 0,
        idleShipments: 0,
        difference: -869,
      },
      {
        vehicleId: "v3",
        plate: "34 IDL 3",
        companyId: "c1",
        tourCount: 0,
        tourDays: 0,
        idleDays: 31,
        utilizationPct: 0,
        fixedCost: 300,
        allocated: 0,
        shipmentAllocated: 300,
        idleShipments: 2,
        difference: 0,
      },
    ],
    fixedTotal: 2038,
    allocatedTotal: 2578.97,
    shipmentAllocatedTotal: 300,
    differenceTotal: -840.97,
    warnings: [],
  };
});

afterEach(cleanup);

describe("Sefer Hesabı listesi", { timeout: 45_000 }, () => {
  it("satırları gösterir; durum süzgeci adrese yazılır ve listeyi daraltır", async () => {
    renderAt("/fleet/tours");
    expect(await screen.findByText("TUR-t1")).toBeTruthy();
    expect(screen.getByText("34 ABC 123-34 DRS 01")).toBeTruthy();
    expect(screen.getByText("Emrah Kaya")).toBeTruthy();
    expect(screen.getByText("01.10.2026 – 30.10.2026")).toBeTruthy();
    const list = calls.find((call) => call.path.startsWith("/fleet/tours?"));
    expect(list?.path).toContain("sort=startDate%2Cdesc");

    fireEvent.click(await facetOption(/^Kapalı/));
    await waitFor(() => expect(screen.getByTestId("konum").textContent).toContain("durum=CLOSED"));
    await waitFor(() => expect(screen.queryByText("TUR-t1")).toBeNull());
    expect(screen.getByText("TUR-t2")).toBeTruthy();
  });

  it("adresteki arama sunucuya gider; boş listede yeni tur düğmesi", async () => {
    tours = [];
    renderAt("/fleet/tours?ara=34%20ABC");
    expect(await screen.findByText("Süzgece uyan tur yok.")).toBeTruthy();
    expect(calls.some((call) => call.path.includes("search=34+ABC"))).toBe(true);
    cleanup();
    renderAt("/fleet/tours");
    expect(await screen.findByText("Henüz tur yok.")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Yeni tur" }).length).toBeGreaterThan(1);
  });

  it("yeni tur: tek iş yeri kendiliğinden, USD varsayılan; zorunlu alan eksikse gönderilmez", async () => {
    renderAt("/fleet/tours");
    fireEvent.click((await screen.findAllByRole("button", { name: "Yeni tur" }))[0]);
    const dialog = await screen.findByRole("dialog", { name: "Yeni tur" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(sent("POST", "/fleet/tours")).toHaveLength(0);
    expect(within(dialog).getAllByText("Zorunlu alan.").length).toBeGreaterThan(0);

    await pick(dialog, /^Çekici/, "34 ABC 123");
    fireEvent.change(within(dialog).getByLabelText(/^Gidiş tarihi/), {
      target: { value: "01.10.2026" },
    });
    fireEvent.change(within(dialog).getByLabelText(/^Dönüş tarihi/), {
      target: { value: "30.10.2026" },
    });
    fireEvent.change(within(dialog).getByLabelText("Gidiş depo (L)"), {
      target: { value: "1500" },
    });
    fireEvent.change(within(dialog).getByLabelText("Seyir tüketimi (L)"), {
      target: { value: "3049,5" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours")).toHaveLength(1));
    expect(sent("POST", "/fleet/tours")[0].body).toMatchObject({
      branchId: "b1",
      tractorId: "v1",
      trailerId: null,
      startDate: "2026-10-01",
      endDate: "2026-10-30",
      displayCurrency: "USD",
      startTankLiters: 1500,
      telemetryLiters: 3049.5,
      tankPrice: null,
    });
    await waitFor(() => expect(screen.getByTestId("konum").textContent).toBe("/fleet/tours/t9"));
  });
});

describe("Seferden tur (DA-22)", { timeout: 45_000 }, () => {
  it("sefer seçilince çekici, dorse, şoför, tarihler dolar; güzergâh salt okunur; sefer gönderilir", async () => {
    renderAt("/fleet/tours");
    fireEvent.click((await screen.findAllByRole("button", { name: "Yeni tur" }))[0]);
    const dialog = await screen.findByRole("dialog", { name: "Yeni tur" });
    await pick(dialog, /^Sefer \(isteğe bağlı\)/, /SV-2026-000024/);
    const route = await within(dialog).findByDisplayValue("İstanbul → Moskova");
    expect(route.hasAttribute("readonly")).toBe(true);
    expect(within(dialog).getByDisplayValue("ACME Lojistik")).toBeTruthy();
    expect((within(dialog).getByLabelText(/^Gidiş tarihi/) as HTMLInputElement).value).toBe(
      "02.11.2026",
    );
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours")).toHaveLength(1));
    expect(sent("POST", "/fleet/tours")[0].body).toMatchObject({
      branchId: "b1",
      tractorId: "v1",
      trailerId: "tr1",
      driverId: "d1",
      shipmentId: "s7",
      startDate: "2026-11-02",
      endDate: "2026-11-09",
    });
  });
});

describe("Tur detayı (Soner örneği)", { timeout: 45_000 }, () => {
  it("bölümleri ve rakamları müşteri tablosu düzeninde gösterir", async () => {
    renderAt("/fleet/tours/t1");
    const net = await screen.findByTestId("tur-net");
    expect(net.textContent).toContain("6.849,20 USD");
    expect(screen.getByTestId("tur-odenecek").textContent).toContain("676,00 USD");

    const inputs = screen.getByRole("region", { name: "Girdiler" });
    expect(within(inputs).getByText("Gidiş Müşterisi")).toBeTruthy();
    expect(within(inputs).getByText("14.800,00 USD")).toBeTruthy();

    const outputs = screen.getByRole("region", { name: "Çıktılar" });
    expect(within(outputs).getByText("Masraf (şoför masrafları)")).toBeTruthy();
    expect(within(outputs).getAllByText("176,00 USD").length).toBeGreaterThan(0);
    expect(within(outputs).getByText("3.736,00 USD")).toBeTruthy();
    expect(within(outputs).getByText("3.000,00 RUB")).toBeTruthy();
    expect(within(outputs).getAllByText("Şirket öder").length).toBeGreaterThan(0);

    const tank = screen.getByRole("region", { name: "Mazot hesabı" });
    expect(within(tank).getByText("-1.120 L")).toBeTruthy();
    expect(within(tank).getByText("-772,80 USD")).toBeTruthy();
    expect(within(tank).getByText("Kârdan düşülür")).toBeTruthy();
    expect(within(tank).getByText("Yurt dışı alımların ağırlıklı fiyatı")).toBeTruthy();

    const card = screen.getByRole("region", { name: "Mazot kartı" });
    expect(within(card).getByText("AdBlue")).toBeTruthy();
    expect(within(card).getByText("2.573,00 USD")).toBeTruthy();

    const fixedBox = screen.getByRole("region", { name: "Sabit paylar" });
    expect(within(fixedBox).getByText("869,00 USD")).toBeTruthy();

    const check = screen.getByRole("region", { name: "Yakıt kontrolü" });
    expect(within(check).getByText("125 L")).toBeTruthy();
    expect(within(check).getByText("31,56")).toBeTruthy();

    const driver = screen.getByRole("region", { name: "Şoför hesabı" });
    expect(within(driver).getByText("Garaj avansı")).toBeTruthy();
    expect(within(driver).getByText("-3.000,00 USD")).toBeTruthy();

    expect(screen.getByRole("region", { name: "Uyarılar" }).textContent).toContain(
      "Seyir verisi eksik",
    );
    expect(screen.getByRole("button", { name: "Excel" })).toBeTruthy();
  });

  it("açığı şoföre kes (K12b): litre + fiyat önerisi değiştirilir, tutar = litre × fiyat", async () => {
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Açığı şoföre kes" }));
    const dialog = await screen.findByRole("dialog", { name: "Yakıt açığını şoföre kes" });
    const litre = within(dialog).getByLabelText(/^Açık litresi/) as HTMLInputElement;
    const price = within(dialog).getByLabelText(/^Birim fiyat/) as HTMLInputElement;
    expect(litre.value).toBe("125");
    expect(price.value).toBe("0,923");
    expect(within(dialog).getByText("Sistem önerisi: 125 L × 0,923 USD.")).toBeTruthy();
    expect(within(dialog).getByTestId("tur-acik-hesap").textContent).toBe("Tutar: 115,38 USD");
    fireEvent.change(litre, { target: { value: "120" } });
    fireEvent.change(price, { target: { value: "1" } });
    expect(within(dialog).getByTestId("tur-acik-hesap").textContent).toBe("Tutar: 120,00 USD");
    // Geçersiz fiyat gönderilmez.
    fireEvent.change(price, { target: { value: "0" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Açığı şoföre kes" }));
    expect(sent("POST", "/fleet/tours/t1/fuel-shortage/charge")).toHaveLength(0);
    fireEvent.change(price, { target: { value: "0,95" } });
    await pick(dialog, /^Para birimi/, "TRY");
    expect(within(dialog).getByText("Tutar tur bitiş kuruyla USD olarak kesilir.")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Açığı şoföre kes" }));
    await waitFor(() =>
      expect(sent("POST", "/fleet/tours/t1/fuel-shortage/charge")).toHaveLength(1),
    );
    expect(sent("POST", "/fleet/tours/t1/fuel-shortage/charge")[0].body).toEqual({
      liters: 120,
      unitPrice: 0.95,
      currency: "TRY",
      date: today(),
    });
  });

  it("yakıt kontrolü (K12b): öneri etiketleri, tolerans bilgi; elle değerler ve kesinti iptal", async () => {
    renderAt("/fleet/tours/t1");
    const check = await screen.findByRole("region", { name: "Yakıt kontrolü" });
    expect(within(check).getByText("Takip (Seyir) tüketimi (öneri)")).toBeTruthy();
    expect(within(check).getByText("Açık (öneri)")).toBeTruthy();
    expect(within(check).getByText("Tolerans (bilgi)")).toBeTruthy();
    expect(within(check).getByText(/Tolerans yalnız bilgi amaçlıdır/)).toBeTruthy();
    expect(within(check).queryByTestId("tur-elle-acik")).toBeNull();
    cleanup();
    sheet = sonerSheet({
      fuelCheck: {
        ...sonerSheet().fuelCheck,
        manual: true,
        manualLiters: 100,
        manualPrice: 30,
        manualPriceCurrency: "TRY",
        manualPriceDisplay: 0.75,
        shortageAmount: 75,
        chargedDeductionId: "dd1",
        chargedAmount: 75,
      },
    });
    renderAt("/fleet/tours/t1");
    const manual = await screen.findByTestId("tur-elle-acik");
    expect(within(manual).getByText("100 L")).toBeTruthy();
    expect(within(manual).getByText("30,00 TRY / L (0,75 USD / L)")).toBeTruthy();
    const region = screen.getByRole("region", { name: "Yakıt kontrolü" });
    expect(within(region).getByText("75,00 USD")).toBeTruthy();
    expect(within(region).getByText("115,38 USD")).toBeTruthy();
    expect(screen.getByText("Şoföre kesildi: 75,00 USD")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Kesinti iptal" })).toBeTruthy();
  });

  it("sistem açık hesaplamadıysa da açık elle kesilebilir", async () => {
    sheet = sonerSheet({
      fuelCheck: {
        ...sonerSheet().fuelCheck,
        shortageLiters: 0,
        shortagePrice: null,
        shortageAmount: 0,
        suggestedAmount: 0,
      },
    });
    renderAt("/fleet/tours/t1");
    expect(await screen.findByText("Yakıt açığı yok.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Açığı şoföre kes" }));
    const dialog = await screen.findByRole("dialog", { name: "Yakıt açığını şoföre kes" });
    expect(
      within(dialog).getByText("Sistem açık hesaplamadı; litre ve fiyatı elle yazın."),
    ).toBeTruthy();
    expect(within(dialog).getByTestId("tur-acik-hesap").textContent).toBe(
      "Tutar: litre ve fiyat girilince hesaplanır.",
    );
  });

  it("kesinti iptal: gerekçe zorunlu", async () => {
    sheet = sonerSheet({
      fuelCheck: { ...sonerSheet().fuelCheck, chargedDeductionId: "dd1", chargedAmount: 115.38 },
    });
    renderAt("/fleet/tours/t1");
    expect(await screen.findByText("Şoföre kesildi: 115,38 USD")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Açığı şoföre kes" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Kesinti iptal" }));
    const dialog = await screen.findByRole("dialog", { name: "Yakıt açığı kesintisini iptal et" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kesinti iptal" }));
    expect(await within(dialog).findByText("Gerekçe zorunludur.")).toBeTruthy();
    expect(sent("POST", "/fleet/tours/t1/fuel-shortage/reverse")).toHaveLength(0);
    fireEvent.change(within(dialog).getByLabelText(/Gerekçe/), {
      target: { value: "Seyir verisi hatalı" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kesinti iptal" }));
    await waitFor(() =>
      expect(sent("POST", "/fleet/tours/t1/fuel-shortage/reverse")).toHaveLength(1),
    );
    expect(sent("POST", "/fleet/tours/t1/fuel-shortage/reverse")[0].body).toEqual({
      date: today(),
      reason: "Seyir verisi hatalı",
    });
  });

  it("ek hak ediş: T1 seçilince 'şirket öder' işaretlenir", async () => {
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Hak ediş ekle" }));
    const dialog = await screen.findByRole("dialog", { name: "Ek hak ediş" });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Sınır geçiş ücreti (T1)" }));
    const company = within(dialog).getByRole("checkbox", {
      name: /Şirket öder/,
    }) as HTMLInputElement;
    expect(company.checked).toBe(true);
    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "60" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours/t1/entitlements")).toHaveLength(1));
    expect(sent("POST", "/fleet/tours/t1/entitlements")[0].body).toEqual({
      kind: "T1",
      money: { amount: "60", currency: "USD" },
      date: today(),
      paidByCompany: true,
      note: null,
    });
  });

  it("aday seferleri çoklu seçimle ekler; satırdan sefer çıkarılır", async () => {
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Sefer ekle" }));
    const dialog = await screen.findByRole("dialog", { name: "Tura sefer ekle" });
    fireEvent.click(await within(dialog).findByRole("checkbox", { name: "SF-9 seferini seç" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Seçilenleri ekle" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours/t1/shipments")).toHaveLength(1));
    expect(sent("POST", "/fleet/tours/t1/shipments")[0].body).toEqual({ shipmentIds: ["s9"] });

    fireEvent.click(screen.getByRole("button", { name: "SF-2 seferini turdan çıkar" }));
    await waitFor(() => expect(sent("DELETE", "/fleet/tours/t1/shipments/s2")).toHaveLength(1));
  });

  it("mali izni olmayan: tutarlar gizli, mali düğmeler yok", async () => {
    signIn(["FLEET_VIEW", "FLEET_EDIT"]);
    sheet = maskedSheet();
    renderAt("/fleet/tours/t1");
    expect(await screen.findByText("Tutarlar mali görme izni olmayanlara gizlidir.")).toBeTruthy();
    expect(screen.queryByTestId("tur-net")).toBeNull();
    expect(screen.queryByText(/6\.849/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Açığı şoföre kes" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Hak ediş ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Excel" })).toBeNull();
    // Litreler görünür kalır.
    expect(
      within(screen.getByRole("region", { name: "Yakıt kontrolü" })).getByText("125 L"),
    ).toBeTruthy();
  });

  it("DA-20b P5: sefer sevk izniyle 'Turdan sefer oluştur' düğmesi", async () => {
    renderAt("/fleet/tours/t1");
    expect(await screen.findByRole("button", { name: "Turu kapat" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Turdan sefer oluştur" })).toBeNull();
    cleanup();
    signIn([...FIN, "SHIPMENT_DISPATCH"]);
    renderAt("/fleet/tours/t1");
    expect(await screen.findByRole("button", { name: "Turdan sefer oluştur" })).toBeTruthy();
  });

  it("kapalı turda düzenleme düğmeleri pasif ve nedeni yazılı", async () => {
    tour = makeTour("t1", { status: "CLOSED" });
    sheet = sonerSheet({ status: "CLOSED" });
    renderAt("/fleet/tours/t1");
    expect(await screen.findByText("Tur kapalı; değişiklik için önce yeniden açın.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Düzenle" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect((screen.getByRole("button", { name: "Sefer ekle" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect(
      (screen.getByRole("button", { name: "Hak ediş ekle" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Yeniden aç" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours/t1/reopen")).toHaveLength(1));
  });

  it("kapat, düzenle ve sil: uçlar çağrılır, silinince listeye dönülür", async () => {
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Turu kapat" }));
    await waitFor(() => expect(sent("POST", "/fleet/tours/t1/close")).toHaveLength(1));

    fireEvent.click(screen.getByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Turu düzenle" });
    expect((within(dialog).getByLabelText("Gidiş depo (L)") as HTMLInputElement).value).toBe(
      "1500",
    );
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("PUT", "/fleet/tours/t1")).toHaveLength(1));
    expect(sent("PUT", "/fleet/tours/t1")[0].body).toMatchObject({
      trailerId: "tr1",
      driverId: "d1",
      reeferHours: 151,
      reeferDays: null,
      reeferLitersPerUnit: 3.31,
    });

    fireEvent.click(screen.getByRole("button", { name: "Sil" }));
    const confirm = await screen.findByRole("dialog", { name: "Sil" });
    fireEvent.click(within(confirm).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(sent("DELETE", "/fleet/tours/t1")).toHaveLength(1));
    await waitFor(() => expect(screen.getByTestId("konum").textContent).toBe("/fleet/tours"));
  });

  it("DA-21c: takipten km öneri olarak görünür, düğmeyle Seyir km'ye yazılır", async () => {
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Turu düzenle" });
    const hint = await within(dialog).findByTestId("tur-takip-km");
    expect(hint.textContent).toContain("12890,5 km");
    expect(
      calls.some((call) =>
        call.path.startsWith("/integration/gps/vehicles/v1/odometer?from=2026-10-01&to=2026-10-30"),
      ),
    ).toBe(true);
    const km = within(dialog).getByLabelText("Seyir km") as HTMLInputElement;
    expect(km.value).toBe("12560");
    fireEvent.click(within(hint).getByRole("button", { name: "Seyir km'ye yaz" }));
    expect(km.value).toBe("12890,5");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("PUT", "/fleet/tours/t1")).toHaveLength(1));
    expect(sent("PUT", "/fleet/tours/t1")[0].body).toMatchObject({ telemetryKm: 12890.5 });
  });

  it("ek hak ediş satırı düzenlenir ve silinir", async () => {
    renderAt("/fleet/tours/t1");
    const outputs = await screen.findByRole("region", { name: "Çıktılar" });
    expect(within(outputs).getByText("Sınır geçiş ücreti (T1)")).toBeTruthy();
    fireEvent.click(
      screen.getByRole("button", { name: "Sınır geçiş ücreti (T1) satırını düzenle" }),
    );
    const dialog = await screen.findByRole("dialog", { name: "Hak ediş satırını düzenle" });
    expect((within(dialog).getByLabelText(/^Tutar/) as HTMLInputElement).value).toBe("60");
    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "105" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("PUT", "/fleet/tours/t1/entitlements/e1")).toHaveLength(1));
    expect(sent("PUT", "/fleet/tours/t1/entitlements/e1")[0].body).toMatchObject({
      kind: "T1",
      money: { amount: "105", currency: "USD" },
      paidByCompany: true,
    });
    fireEvent.click(screen.getByRole("button", { name: "Sınır geçiş ücreti (T1) satırını sil" }));
    const confirm = await screen.findByRole("dialog", { name: "Sil" });
    fireEvent.click(within(confirm).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(sent("DELETE", "/fleet/tours/t1/entitlements/e1")).toHaveLength(1));
  });

  it("390 px: bölümler tek sütunda alt alta, tablolar kendi içinde kayar", async () => {
    renderAt("/fleet/tours/t1");
    const grid = await screen.findByTestId("tur-bolumler");
    // jsdom medya sorgularını uygulamaz; temel (xs) değer tek sütundur.
    expect(getComputedStyle(grid).gridTemplateColumns).toBe("minmax(0, 1fr)");
    const inputs = screen.getByRole("region", { name: "Girdiler" });
    const container = inputs.querySelector(".MuiTableContainer-root") as HTMLElement;
    expect(getComputedStyle(container).overflowX).toBe("auto");
  });
});

describe("Sabit gider tanımları", { timeout: 45_000 }, () => {
  it("diyalog araç kapsamında tanım yazar", async () => {
    renderAt("/fleet/tours/fixed-costs");
    fireEvent.click((await screen.findAllByRole("button", { name: "Sabit gider ekle" }))[0]);
    const dialog = await screen.findByRole("dialog", { name: "Sabit gider tanımı" });
    await pick(dialog, /^Araç/, "34 ABC 123");
    await pick(dialog, /^Tür/, "Sigorta + kasko");
    fireEvent.change(within(dialog).getByLabelText(/Etiket/), {
      target: { value: "Kasko 2026" },
    });
    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "120000" } });
    await pick(dialog, /^Para birimi/, "TRY");
    fireEvent.click(within(dialog).getByRole("radio", { name: "Yıllık" }));
    fireEvent.change(within(dialog).getByLabelText(/^Geçerlilik başlangıcı/), {
      target: { value: "01.01.2026" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(sent("POST", "/fleet/fixed-costs")).toHaveLength(1));
    expect(sent("POST", "/fleet/fixed-costs")[0].body).toEqual({
      scope: "VEHICLE",
      vehicleId: "v1",
      driverId: null,
      companyId: null,
      kind: "INSURANCE_KASKO",
      label: "Kasko 2026",
      money: { amount: "120000", currency: "TRY" },
      period: "YEAR",
      validFrom: "2026-01-01",
      validTo: null,
    });
  });
});

describe("Sabit gider listesi ve araç alış bedeli", { timeout: 45_000 }, () => {
  it("liste satırı gösterilir ve silinir", async () => {
    fixedCosts = [
      {
        id: "fc1",
        companyId: null,
        scope: "TENANT",
        vehicleId: null,
        vehiclePlate: null,
        driverId: null,
        driverName: null,
        kind: "MAINTENANCE_SHARE",
        label: "Genel bakım payı",
        amount: 230,
        currency: "USD",
        period: "TOUR",
        validFrom: "2026-01-01",
        validTo: null,
        updatedAt: null,
        updatedBy: null,
      },
    ];
    renderAt("/fleet/tours/fixed-costs");
    expect(await screen.findByText("Genel bakım payı")).toBeTruthy();
    expect(screen.getByText("230,00 USD")).toBeTruthy();
    expect(screen.getByText("Kiracı geneli", { selector: "td" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Genel bakım payı tanımını sil" }));
    const confirm = await screen.findByRole("dialog", { name: "Sabit gider tanımları" });
    fireEvent.click(within(confirm).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(sent("DELETE", "/fleet/fixed-costs/fc1")).toHaveLength(1));
  });

  it("araç kartında alış bedeli yazılır; mali izin yoksa bölüm yok", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <VehiclePurchaseSection vehicleId="v1" />
      </QueryClientProvider>,
    );
    expect(await screen.findByText(/Aylık amortisman: 1\.666,67 USD/)).toBeTruthy();
    const price = screen.getByLabelText("Alış bedeli") as HTMLInputElement;
    expect(price.value).toBe("100000");
    fireEvent.change(price, { target: { value: "120000,5" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(sent("PUT", "/fleet/fixed-costs/vehicles/v1/purchase")).toHaveLength(1),
    );
    expect(sent("PUT", "/fleet/fixed-costs/vehicles/v1/purchase")[0].body).toEqual({
      price: { amount: "120000.5", currency: "USD" },
      purchaseDate: "2024-01-01",
    });
    cleanup();
    signIn(["FLEET_VIEW", "FLEET_EDIT"]);
    const { container } = render(
      <QueryClientProvider client={client}>
        <VehiclePurchaseSection vehicleId="v1" />
      </QueryClientProvider>,
    );
    expect(container.textContent).toBe("");
  });
});

describe("K12b: Sefer Hesabı eklemeleri", { timeout: 45_000 }, () => {
  it("tur listesinde Net sütunu; kapalı turda ipucu kapanış neti; mali izin yoksa sütun yok", async () => {
    tours = [
      makeTour("t1", { net: 6849.2 }),
      makeTour("t2", { tourNo: "TUR-t2", status: "CLOSED", net: -120.5, tractorId: "v2" }),
    ];
    renderAt("/fleet/tours");
    expect(await screen.findByText("TUR-t1")).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Net" })).toBeTruthy();
    expect(screen.getByLabelText("6.849,20 USD · Açık tur: güncel hesaptan net kâr.")).toBeTruthy();
    expect(
      screen.getByLabelText(
        "-120,50 USD · Kapalı tur: kapanıştaki net kâr (sonraki değişiklikler etkilemez).",
      ),
    ).toBeTruthy();
    expect(screen.getByRole("link", { name: "Sabit gider mutabakatı" }).getAttribute("href")).toBe(
      "/fleet/tours/fixed-cost-reconciliation",
    );
    cleanup();
    signIn(["FLEET_VIEW", "FLEET_EDIT"]);
    tours = [makeTour("t1", { net: null })];
    renderAt("/fleet/tours");
    expect(await screen.findByText("TUR-t1")).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Net" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Sabit gider mutabakatı" })).toBeNull();
  });

  it("409 TOUR_OVERLAP tur diyaloğunda başlıklı uyarı ve tarih alanlarında gösterilir", async () => {
    requestError = new ApiError(409, {
      code: "TOUR_OVERLAP",
      message: "Çekicinin bu tarihlerle çakışan turu var: TUR-t2.",
      details: [],
      traceId: null,
    });
    renderAt("/fleet/tours/t1");
    fireEvent.click(await screen.findByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Turu düzenle" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    const alert = await within(dialog).findByTestId("tur-cakisma");
    expect(alert.textContent).toContain("Tarihler çakışıyor");
    expect(alert.textContent).toContain("Çekicinin bu tarihlerle çakışan turu var: TUR-t2.");
    expect(within(dialog).getAllByText("Bu çekicinin başka turuyla çakışıyor.")).toHaveLength(2);
    // Tarih değişince alan uyarısı kalkar.
    fireEvent.change(within(dialog).getByLabelText(/^Dönüş tarihi/), {
      target: { value: "29.10.2026" },
    });
    await waitFor(() =>
      expect(within(dialog).queryAllByText("Bu çekicinin başka turuyla çakışıyor.")).toHaveLength(
        0,
      ),
    );
    // Başka hatalar genel hata kutusunda kalır.
    requestError = new ApiError(400, {
      code: "VALIDATION",
      message: "Geçersiz",
      details: [],
      traceId: null,
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Geçersiz")).toBeTruthy();
    expect(within(dialog).queryByTestId("tur-cakisma")).toBeNull();
  });

  it("sabit paylar: günlük oranda yöntem, tur günü ve tanım günü; kapalı turda kapanış notu", async () => {
    renderAt("/fleet/tours/t1");
    let method = await screen.findByTestId("tur-sabit-yontem");
    expect(method.textContent).toBe("Dağıtım yöntemi: Tur başına aylık pay");
    let box = screen.getByRole("region", { name: "Sabit paylar" });
    expect(within(box).queryByRole("columnheader", { name: "Gün" })).toBeNull();
    cleanup();
    sheet = sonerSheet({
      status: "CLOSED",
      fixedAllocation: "DAILY_PRORATA",
      allocationDays: 33,
      fixedFromSnapshot: true,
      fixedShares: [{ ...fixed("INSURANCE_KASKO", "Sigorta + kasko", 290), days: 33 }],
      fixedTotal: 290,
    });
    tour = makeTour("t1", { status: "CLOSED" });
    renderAt("/fleet/tours/t1");
    method = await screen.findByTestId("tur-sabit-yontem");
    expect(method.textContent).toContain("Dağıtım yöntemi: Günlük oran · 33 gün (dinlenme dahil)");
    expect(method.textContent).toContain("Kapanıştaki değerler");
    box = screen.getByRole("region", { name: "Sabit paylar" });
    expect(within(box).getByRole("columnheader", { name: "Gün" })).toBeTruthy();
    expect(within(box).getByText("33")).toBeTruthy();
    expect(within(box).getAllByText("290,00 USD").length).toBeGreaterThan(0);
  });
});

describe("K12b: sabit gider mutabakatı", { timeout: 45_000 }, () => {
  it("ay seçimi, F/Y/fark satırları (boşta/fazla metinle), toplam ve Excel; süzgeç adreste", async () => {
    renderAt("/fleet/tours/fixed-cost-reconciliation?ay=2026-10");
    expect(await screen.findByText("34 ABC 123")).toBeTruthy();
    const first = calls.find((call) =>
      call.path.startsWith("/fleet/tours/fixed-cost-reconciliation"),
    );
    expect(first?.path).toBe("/fleet/tours/fixed-cost-reconciliation?month=2026-10");
    expect(screen.getByText("Boşta")).toBeTruthy();
    expect(screen.getByText("Fazla yüklendi")).toBeTruthy();
    expect(screen.getByText("28,03 USD")).toBeTruthy();
    expect(screen.getByText("-869,00 USD")).toBeTruthy();
    expect(screen.getByText("%96,77")).toBeTruthy();
    expect(screen.getByTestId("mutabakat-ozet").textContent).toContain(
      "Dağıtım yöntemi: Tur başına aylık pay · Ay 31 gün · USD",
    );
    expect(screen.getByTestId("mutabakat-toplam").textContent).toContain(
      "Toplam fark: -840,97 USD",
    );
    // DA-22: tursuz seferlere düşen kalan (S) ayrı sütun ve toplam.
    expect(screen.getByText("300,00 USD · 2 sefer")).toBeTruthy();
    expect(screen.getByTestId("mutabakat-toplam").textContent).toContain("Toplam S: 300,00 USD");
    expect(screen.getByRole("button", { name: "Excel" })).toBeTruthy();

    // Araç süzgeci sunucuya gider ve adrese yazılır.
    await pick(document.body, /^Çekici/, "34 ABC 123");
    await waitFor(() => expect(screen.getByTestId("konum").textContent).toContain("arac=v1"));
    await waitFor(() =>
      expect(
        calls.some(
          (call) =>
            call.path === "/fleet/tours/fixed-cost-reconciliation?month=2026-10&vehicleId=v1",
        ),
      ).toBe(true),
    );
  });

  it("plaka araması istemcide süzer; boş sonuçta süzgeç mesajı; boş ayda tanım bağlantısı", async () => {
    renderAt("/fleet/tours/fixed-cost-reconciliation?ay=2026-10&ara=xyz");
    expect(await screen.findByText("34 XYZ 9")).toBeTruthy();
    expect(screen.queryByText("34 ABC 123")).toBeNull();
    cleanup();
    renderAt("/fleet/tours/fixed-cost-reconciliation?ay=2026-10&ara=qqq");
    expect(await screen.findByText("Süzgece uyan çekici yok.")).toBeTruthy();
    cleanup();
    reconciliation = { ...reconciliation, rows: [], warnings: ["Kur yok: EUR"] };
    renderAt("/fleet/tours/fixed-cost-reconciliation?ay=2026-10");
    expect(await screen.findByText("Bu ay için sabit gideri olan çekici yok.")).toBeTruthy();
    expect(screen.getByText("Kur yok: EUR")).toBeTruthy();
    expect(screen.getAllByRole("link", { name: "Sabit gider tanımları" }).length).toBeGreaterThan(
      0,
    );
  });

  it("geçersiz ay adresi bu aya döner; ay listesi yeniden eskiye 24 ay", async () => {
    expect(recentMonths("2026-02", 4)).toEqual(["2026-02", "2026-01", "2025-12", "2025-11"]);
    renderAt("/fleet/tours/fixed-cost-reconciliation?ay=bozuk");
    expect(await screen.findByText("34 ABC 123")).toBeTruthy();
    const first = calls.find((call) =>
      call.path.startsWith("/fleet/tours/fixed-cost-reconciliation"),
    );
    expect(first?.path).toBe(`/fleet/tours/fixed-cost-reconciliation?month=${today().slice(0, 7)}`);
  });

  it("sabit gider tanımları sayfasından mutabakata bağlantı", async () => {
    renderAt("/fleet/tours/fixed-costs");
    const link = await screen.findByRole("link", { name: "Sabit gider mutabakatı" });
    expect(link.getAttribute("href")).toBe("/fleet/tours/fixed-cost-reconciliation");
  });
});
