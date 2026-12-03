// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let status = "IN_TRANSIT";

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return respond(path);
    },
    apiRequest: async () => ({}),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ShipmentDetailPage } from "./ShipmentDetailPage";

const money = (amount: string) => ({ amount, currency: "TRY" });

const LEG_BASE = {
  origin: "İstanbul",
  destination: "Ankara",
  plannedStart: "2026-11-21T08:00:00Z",
  plannedEnd: "2026-11-22T08:00:00Z",
  transportMode: "ROAD",
  vehicleId: null,
  vehiclePlate: null,
  trailerId: null,
  trailerPlate: null,
  driverId: null,
  driverName: null,
  carrierAccountId: null,
  carrierName: null,
  carrierPlate: null,
  carrierTrailerPlate: null,
  carrierDriverName: null,
  carrierDriverPhone: null,
  startOdometer: null,
  endOdometer: null,
  actualKm: null,
};

function shipment() {
  return {
    id: "s1",
    number: "SF-1",
    createdByName: "Ayşe Kaya",
    createdAt: "2026-11-01T10:00:00Z",
    updatedByName: "Mehmet Demir",
    updatedAt: "2026-11-02T10:00:00Z",
    accountId: "a1",
    accountName: "Müşteri AŞ",
    status,
    origin: "İstanbul",
    destination: "Ankara",
    plannedPickup: "2026-11-21T08:00:00Z",
    plannedDelivery: "2026-11-22T08:00:00Z",
    net: money("1000"),
    total: money("1200"),
    vat: money("200"),
    withholding: money("0"),
    branchId: "b1",
    shipperName: "Gönderen",
    shipperAddress: null,
    consigneeName: "Alan",
    consigneeAddress: null,
    vehicleType: null,
    distanceKm: 450,
    notes: null,
    breakdown: { components: [] },
    international: false,
    originCountry: null,
    destinationCountry: null,
    incoterm: null,
    liabilityPolicy: null,
    senderInstructions: null,
    attachedDocuments: null,
    totalWeightKg: 20000,
    tonnage: 20,
    nextSteps: [
      {
        target: "DELIVERED",
        action: "STATUS",
        primary: true,
        allowed: false,
        reasonCode: "POD_REQUIRED",
        reason: "Teslim kanıtı girilmeden teslim edildi yapılamaz.",
      },
      {
        target: "CANCELLED",
        action: "STATUS",
        primary: false,
        allowed: true,
        reasonCode: null,
        reason: null,
      },
    ],
    cargo: [
      {
        id: "c1",
        description: "Demir",
        quantity: 10,
        packaging: "Palet",
        weightKg: 12000,
        grossWeightKg: 27000,
        tareWeightKg: 15000,
        receiptNo: "F-77",
        weighbridgeNo: "K-9",
        volumeM3: null,
        adrClass: null,
        unNumber: null,
      },
      {
        id: "c2",
        description: "Çelik",
        quantity: 4,
        packaging: null,
        weightKg: 8000,
        grossWeightKg: null,
        tareWeightKg: null,
        receiptNo: null,
        weighbridgeNo: null,
        volumeM3: null,
        adrClass: null,
        unNumber: null,
      },
    ],
    legs: [
      {
        ...LEG_BASE,
        id: "l1",
        sequenceNo: 1,
        vehicleId: "v1",
        vehiclePlate: "34AB01",
        driverId: "d1",
        driverName: "Ali Veli",
        startOdometer: 1000,
        endOdometer: 1250,
        actualKm: 250,
      },
      {
        ...LEG_BASE,
        id: "l2",
        sequenceNo: 2,
        origin: "Ankara",
        destination: "Kayseri",
        carrierAccountId: "t1",
        carrierName: "Taşeron Ltd",
        carrierPlate: "34TS01",
        carrierTrailerPlate: "34TS02",
        carrierDriverName: "Veli Usta",
        carrierDriverPhone: "05551112233",
      },
    ],
  };
}

function respond(path: string): unknown {
  if (path === "/shipment/shipments/s1") {
    return shipment();
  }
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "a1", label: "Müşteri AŞ" }],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [],
      acceptedQuoteLines: [],
    };
  }
  // Bölümlerin liste uçları (belgeler, zaman çizelgesi, gider, dosya, konum) boş döner.
  return [];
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

let search = "";
function LocationProbe() {
  search = useLocation().search;
  return null;
}

function renderPage(url = "/operations/shipments/s1") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/operations/shipments/:id" element={<ShipmentDetailPage />} />
        </Routes>
        <LocationProbe />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  status = "IN_TRANSIT";
  search = "";
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "SHIPMENT_INVOICE", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("Sefer detayı yeni yerleşim (P5-F2b)", { timeout: 30_000 }, () => {
  it("sayfa başlığı ve kırıntı: modül düz metin, Seferler bağlantı, son adım sefer numarası", async () => {
    renderPage();
    expect(
      await screen.findByRole("heading", { level: 1, name: "SF-1 · Müşteri AŞ" }),
    ).toBeTruthy();
    const crumbs = screen.getByRole("navigation", { name: "Kırıntı yolu" });
    expect(within(crumbs).queryByRole("link", { name: "Operasyon" })).toBeNull();
    expect(within(crumbs).getByText("Operasyon")).toBeTruthy();
    expect(within(crumbs).getByRole("link", { name: "Seferler" }).getAttribute("href")).toBe(
      "/operations",
    );
    expect(within(crumbs).getByText("SF-1").getAttribute("aria-current")).toBe("page");
  });

  it("solda özet: durum etiketi, sıradaki adım ve nedeni, güzergâh, taraflar", async () => {
    renderPage();
    const summary = await screen.findByRole("region", { name: "Özet" });
    expect(within(summary).getByText("Yolda")).toBeTruthy();
    const next = within(summary).getByRole("button", { name: "Teslim edildi yap" });
    expect(next.hasAttribute("disabled")).toBe(true);
    expect(within(summary).getByText(/Teslim kanıtı girilmeden/)).toBeTruthy();
    expect(within(summary).getByText("İstanbul → Ankara")).toBeTruthy();
    expect(within(summary).getByText("Gönderen")).toBeTruthy();
    expect(within(summary).getByText("Alan")).toBeTruthy();
    expect(within(summary).getByRole("button", { name: "Müşteri takibi" })).toBeTruthy();
    expect(within(summary).getByRole("button", { name: "Seferi iptal et" })).toBeTruthy();
  });

  it("sağda sekmeler: ilerleyiş varsayılan (etap, teslim kanıtı, fatura, zaman çizelgesi)", async () => {
    renderPage();
    const tabs = await screen.findByRole("tablist", { name: "Sefer bölümleri" });
    const names = within(tabs)
      .getAllByRole("tab")
      .map((tab) => tab.textContent);
    expect(names).toEqual([
      "İlerleyiş",
      "Yük ve fiyat",
      "Giderler",
      "Kârlılık",
      "Hareketler",
      "Belgeler",
    ]);
    expect(within(tabs).getByRole("tab", { name: "İlerleyiş" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    const panel = screen.getByRole("tabpanel", { name: "İlerleyiş" });
    for (const name of ["Etaplar", "Teslim kanıtı", "Navlun faturası", "Zaman çizelgesi"]) {
      expect(within(panel).getByRole("heading", { name })).toBeTruthy();
    }
    expect(within(panel).queryByRole("heading", { name: "Yük" })).toBeNull();
  });

  it("kayıt izi satırı ve Hareketler sekmesi (P6-F2)", async () => {
    renderPage();
    const trail = await screen.findByRole("note", { name: "Kayıt izi" });
    expect(trail.textContent).toContain("Oluşturan Ayşe Kaya");
    expect(trail.textContent).toContain("Son güncelleyen Mehmet Demir");
    fireEvent.click(screen.getByRole("tab", { name: "Hareketler" }));
    const panel = screen.getByRole("tabpanel", { name: "Hareketler" });
    expect(await within(panel).findByText("Bu sefere ait hareket yok.")).toBeTruthy();
    expect(search).toBe("?bolum=hareketler");
  });

  it("sekme değişince bölüm adrese yazılır; adresten açılır", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("tab", { name: "Yük ve fiyat" }));
    const panel = screen.getByRole("tabpanel", { name: "Yük ve fiyat" });
    expect(within(panel).getByRole("heading", { name: "Yük" })).toBeTruthy();
    expect(within(panel).getByRole("heading", { name: "Fiyat" })).toBeTruthy();
    expect(within(panel).getByRole("heading", { name: "Uluslararası taşıma" })).toBeTruthy();
    expect(search).toBe("?bolum=yuk");

    fireEvent.click(screen.getByRole("tab", { name: "Giderler" }));
    expect(
      within(screen.getByRole("tabpanel", { name: "Giderler" })).getByRole("heading", {
        name: "Sefer giderleri",
      }),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole("tab", { name: "İlerleyiş" }));
    expect(search).toBe("");
  });

  it("adresteki bölüm açılır; bilinmeyen bölüm ilerleyişe düşer", async () => {
    renderPage("/operations/shipments/s1?bolum=belgeler");
    const panel = await screen.findByRole("tabpanel", { name: "Belgeler" });
    expect(within(panel).getByRole("heading", { name: "CMR ve irsaliye" })).toBeTruthy();
    cleanup();
    renderPage("/operations/shipments/s1?bolum=yok");
    expect(await screen.findByRole("tabpanel", { name: "İlerleyiş" })).toBeTruthy();
  });
});
