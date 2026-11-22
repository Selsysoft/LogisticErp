// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let boardRows: unknown[] = [];
let profitRows: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/shipment/board?")) return boardRows;
    if (path.startsWith("/shipment/reports/profit?")) return profitRows;
    throw new Error(`yanıt yok ${path}`);
  },
}));
// Çekmece kendi ucunu çağırır; bu testte yalnız adres parametresi denetlenir.
vi.mock("./ShipmentDrawer", () => ({ ShipmentDrawer: () => null }));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { BoardPage } from "./BoardPage";
import { ProfitPage } from "./ProfitPage";

const leg = (overrides: Record<string, unknown>) => ({
  id: "l1",
  sequenceNo: 1,
  origin: "İstanbul",
  destination: "Ankara",
  plannedStart: "2026-11-21T08:00:00Z",
  plannedEnd: "2026-11-22T08:00:00Z",
  vehicleId: "v1",
  vehiclePlate: "34AB01",
  trailerId: null,
  trailerPlate: null,
  driverId: "d1",
  driverName: "Ali Veli",
  carrierAccountId: null,
  carrierName: null,
  transportMode: "ROAD",
  carrierPlate: null,
  carrierTrailerPlate: null,
  carrierDriverName: null,
  carrierDriverPhone: null,
  startOdometer: null,
  endOdometer: null,
  actualKm: null,
  ...overrides,
});

const BOARD = [
  { shipmentId: "s1", shipmentNumber: "SF-1", status: "PLANNED", leg: leg({}) },
  {
    shipmentId: "s2",
    shipmentNumber: "SF-2",
    status: "QUOTED",
    leg: leg({ id: "l2", vehicleId: null, vehiclePlate: null, driverId: null, driverName: null }),
  },
  {
    shipmentId: "s3",
    shipmentNumber: "SF-3",
    status: "IN_TRANSIT",
    leg: leg({
      id: "l3",
      vehicleId: null,
      vehiclePlate: null,
      driverId: null,
      driverName: null,
      carrierAccountId: "c1",
      carrierName: "Taşıyıcı AŞ",
    }),
  },
];

const PROFIT = [
  {
    shipmentId: "s1",
    number: "SF-1",
    accountName: "Acme",
    status: "DELIVERED",
    revenueTl: 1000,
    costTl: 600,
    marginTl: 400,
    marginPercent: 40,
    invoiced: true,
    cancellationLoss: false,
  },
  {
    shipmentId: "s2",
    number: "SF-2",
    accountName: "Beta",
    status: "DELIVERED",
    revenueTl: 500,
    costTl: 800,
    marginTl: -300,
    marginPercent: -60,
    invoiced: true,
    cancellationLoss: false,
  },
  {
    shipmentId: "s3",
    number: "SF-3",
    accountName: "Acme",
    status: "PLANNED",
    revenueTl: null,
    costTl: 100,
    marginTl: null,
    marginPercent: null,
    invoiced: false,
    cancellationLoss: false,
  },
];

let location = "";
function LocationProbe() {
  location = useLocation().search;
  return null;
}

function renderAt(element: React.ReactNode, entry: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        {element}
        <LocationProbe />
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
  calls.length = 0;
  location = "";
  boardRows = BOARD;
  profitRows = PROFIT;
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
});

afterEach(cleanup);

describe("Sevkiyat panosu (P4b-F1)", { timeout: 30_000 }, () => {
  it("tarih aralığı adresten okunur; süzgeç çubuğu ve arama var", async () => {
    renderAt(<BoardPage />, "/operations/board?baslangic=2026-11-01&bitis=2026-11-30");
    await screen.findByText("SF-1");
    expect(calls).toContain("/shipment/board?from=2026-11-01&to=2026-11-30");
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    expect((screen.getByLabelText("Başlangıç") as HTMLInputElement).value).toBe("01.11.2026");
    expect(screen.getByLabelText("Ara")).toBeTruthy();
  });

  it("atanmamış etapta Araç sütununda 'Atanmadı' ve 'Ata' çekmeceyi etaplar sekmesinde açar", async () => {
    renderAt(<BoardPage />, "/operations/board");
    const row = (await screen.findByText("SF-2")).closest("tr")!;
    const cells = row.querySelectorAll("td");
    const vehicleIndex = [...row.closest("table")!.querySelectorAll("th")].findIndex(
      (th) => th.textContent === "Araç",
    );
    expect(cells[vehicleIndex].textContent).toContain("Atanmadı");
    fireEvent.click(within(row).getByRole("button", { name: "SF-2 etap ataması" }));
    await waitFor(() => expect(location).toContain("sefer=s2"));
    expect(location).toContain("sekme=etaplar");
    // Taşeron etabı atanmış sayılır: "Atanmadı" yok.
    const carrierRow = screen.getByText("SF-3").closest("tr")!;
    expect(within(carrierRow).queryByText("Atanmadı")).toBeNull();
  });

  it("durum çipi ve arama süzer, adrese yazılır", async () => {
    renderAt(<BoardPage />, "/operations/board");
    const chips = await screen.findByRole("group", { name: "Durum" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Yolda 1" }));
    await waitFor(() => expect(location).toContain("durum=IN_TRANSIT"));
    expect(screen.queryByText("SF-1")).toBeNull();
    expect(screen.getByText("SF-3")).toBeTruthy();
  });

  it("arama adresten okunur", async () => {
    renderAt(<BoardPage />, "/operations/board?ara=ali");
    await screen.findByText("SF-1");
    expect(screen.queryByText("SF-2")).toBeNull();
  });

  it("boş panoda açıklama ve 'Yeni sefer' eylemi", async () => {
    boardRows = [];
    renderAt(<BoardPage />, "/operations/board");
    expect(await screen.findByText("Bu tarih aralığında etap yok.")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Yeni sefer" }).getAttribute("href")).toBe(
      "/operations?yeni=1",
    );
  });

  it("süzgece uyan kayıt yoksa 'Temizle' eylemi", async () => {
    renderAt(<BoardPage />, "/operations/board?ara=yok-boyle-bir-sey");
    expect(await screen.findByText("Bu süzgece uyan kayıt yok.")).toBeTruthy();
    const empty = screen.getByText("Bu süzgece uyan kayıt yok.").parentElement!;
    fireEvent.click(within(empty).getByRole("button", { name: "Temizle" }));
    await waitFor(() => expect(location).not.toContain("ara="));
  });
});

describe("Sefer kârlılığı (P4b-F1)", { timeout: 30_000 }, () => {
  it("tarih adresten okunur; alt toplam tüm süzülmüş satırlardan", async () => {
    renderAt(<ProfitPage />, "/operations/profit?baslangic=2026-10-01&bitis=2026-10-31");
    await screen.findByText("SF-1");
    expect(calls).toContain("/shipment/reports/profit?from=2026-10-01&to=2026-10-31");
    const totals = screen.getByRole("group", { name: "Süzgeç toplamı" });
    expect(totals.textContent).toContain("Gelir 1.500,00 TL");
    expect(totals.textContent).toContain("Gider 1.500,00 TL");
    expect(totals.textContent).toContain("Kâr 100,00 TL");
    expect(totals.textContent).toContain("1 seferin geliri belirsiz");
  });

  it("'Zarar edenler' çipi süzer; alt toplam süzgece uyar ve adrese yazılır", async () => {
    renderAt(<ProfitPage />, "/operations/profit");
    const chips = await screen.findByRole("group", { name: "Sonuç" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Zarar edenler 1" }));
    await waitFor(() => expect(location).toContain("sonuc=LOSS"));
    expect(screen.queryByText("SF-1")).toBeNull();
    const totals = screen.getByRole("group", { name: "Süzgeç toplamı" });
    expect(totals.textContent).toContain("Kâr -300,00 TL");
  });

  it("boş kârlılık listesinde açıklama", async () => {
    profitRows = [];
    renderAt(<ProfitPage />, "/operations/profit");
    expect(await screen.findByText("Bu tarih aralığında sefer yok.")).toBeTruthy();
  });
});
