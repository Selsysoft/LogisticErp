// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const downloads: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ShipmentsPage } from "./ShipmentsPage";
import { facetOption } from "../../components/filters/facetTestUtils";

/** P4-B1b: alt toplam yalnız mali veri izninde gelir; test bunu açıp kapatır. */
let withTotals = true;
const TOTALS = { revenueTl: 12500.5, costTl: 8000, marginTl: 4500.5, unpricedShipments: 2 };

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  ...(withTotals ? { totals: TOTALS } : {}),
});

const STEP_LOAD = {
  target: "LOADED",
  action: "STATUS",
  primary: true,
  allowed: true,
  reasonCode: null,
  reason: null,
};
const STEP_CANCEL = { ...STEP_LOAD, target: "CANCELLED", primary: false };

const ROW = {
  id: "s1",
  number: "SF-1",
  accountId: "a1",
  accountName: "Müşteri",
  status: "PLANNED",
  origin: "İstanbul",
  destination: "Ankara",
  plannedPickup: "2026-11-21T08:00:00Z",
  plannedDelivery: "2026-11-22T08:00:00Z",
  net: { amount: "100", currency: "TRY" },
  total: { amount: "120", currency: "TRY" },
  vehiclePlates: ["34AB01"],
  trailerPlates: ["34DR02"],
  driverNames: ["Ali Veli"],
  tonnage: 12.5,
  vehicleType: "Tır",
  carrierPlates: [],
  missing: [{ code: "POD_MISSING", severity: "WARNING" }] as {
    code: string;
    severity: "WARNING" | "CRITICAL";
  }[],
  nextSteps: [STEP_LOAD, STEP_CANCEL, { ...STEP_CANCEL, action: "CANCEL_WITH_COSTS" }],
};
const QUOTED_ROW = {
  ...ROW,
  id: "s2",
  number: "SF-2",
  status: "QUOTED",
  vehiclePlates: [],
  trailerPlates: [],
  driverNames: [],
  tonnage: null,
  nextSteps: [
    {
      target: "PLANNED",
      action: "STATUS",
      primary: true,
      allowed: false,
      reasonCode: "LEGS_NOT_ASSIGNED",
      reason: "Tüm etaplar atanmadan sefer planlanamaz.",
    },
  ],
};

/** Yola çıkış müşteriye e-posta gönderir: satırdan onayla ilerler. */
const LOADED_ROW = {
  ...ROW,
  id: "s3",
  number: "SF-3",
  status: "LOADED",
  vehiclePlates: [],
  trailerPlates: [],
  driverNames: [],
  tonnage: null,
  nextSteps: [{ ...STEP_LOAD, target: "IN_TRANSIT" }],
};

/** P6-F1: fatura durumu testi faturalı ve faturasız (teslim edilmiş) satır ekler. */
let extraRows: (typeof ROW)[] = [];

const PLATES = Array.from({ length: 10 }, (_, i) => ({
  value: `v${i + 1}`,
  label: `34AB${String(i + 1).padStart(2, "0")}`,
  count: 1,
}));

function facets() {
  return [
    {
      field: "statusGroup",
      truncated: false,
      values: [
        { value: "PLANNED", label: "Planlandı", count: 4 },
        { value: "IN_TRANSIT", label: "Yolda", count: 2 },
        { value: "NOT_DELIVERED", label: "Teslim edilmedi", count: 6 },
        { value: "DELIVERED", label: "Teslim edildi", count: 1 },
        { value: "CANCELLED", label: "İptal", count: 0 },
      ],
    },
    { field: "account", truncated: false, values: [{ value: "a1", label: "Müşteri", count: 2 }] },
    { field: "plate", truncated: false, values: PLATES },
    { field: "driver", truncated: false, values: [{ value: "d1", label: "Ali Veli", count: 1 }] },
    { field: "branch", truncated: false, values: [{ value: "b1", label: "Merkez", count: 2 }] },
    {
      field: "ownership",
      truncated: false,
      values: [
        { value: "OWN", label: "Özmal", count: 2 },
        { value: "SUBCONTRACTED", label: "Taşeron", count: 0 },
      ],
    },
    {
      field: "source",
      truncated: false,
      values: [
        { value: "QUOTE", label: "Tekliften", count: 0 },
        { value: "MANUAL", label: "Elle", count: 2 },
      ],
    },
    {
      field: "createdBy",
      truncated: false,
      values: [{ value: "ayse@acme.test", label: "Ayşe Yılmaz", count: 3 }],
    },
    {
      field: "carrierPlate",
      truncated: false,
      values: [{ value: "06TS123", label: "06TS123", count: 1 }],
    },
    {
      field: "deliveryIssue",
      truncated: false,
      values: [
        { value: "SHORT", label: "SHORT", count: 2 },
        { value: "DAMAGED", label: "DAMAGED", count: 1 },
      ],
    },
  ];
}

function respond(path: string): unknown {
  if (path.startsWith("/shipment/shipments/facets")) {
    const query = new URLSearchParams(path.split("?")[1] ?? "");
    if (query.get("facet") === "plate") {
      return [
        {
          field: "plate",
          truncated: false,
          values: [{ value: "v99", label: `${query.get("q")}ZZ99`, count: 3 }],
        },
      ];
    }
    return facets();
  }
  if (path.startsWith("/shipment/shipments?")) {
    return page(path.includes("vehicleId=v99") ? [] : [ROW, QUOTED_ROW, LOADED_ROW, ...extraRows]);
  }
  if (path === "/shipment/shipments/s1/costs") {
    return [];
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
  if (path.startsWith("/organization/branches")) {
    return { content: [{ id: "b1", name: "Merkez", companyId: "co1", active: true }] };
  }
  if (path === "/finance/currencies") {
    return [{ code: "TRY", name: "Türk lirası" }];
  }
  if (path.startsWith("/fleet/vehicles?")) {
    return { content: [] };
  }
  if (path === "/shipment/shipments/s1") {
    return {
      ...ROW,
      legs: [
        {
          id: "l1",
          sequenceNo: 1,
          origin: "İstanbul",
          destination: "Ankara",
          vehiclePlate: "34AB01",
          trailerPlate: "34DR02",
          driverName: "Ali Veli",
          carrierAccountId: null,
          carrierName: null,
          carrierPlate: null,
          carrierTrailerPlate: null,
          carrierDriverName: null,
          actualKm: 452,
        },
      ],
      cargo: [
        {
          id: "c1",
          description: "Demir",
          quantity: 10,
          grossWeightKg: 20000,
          tareWeightKg: 7500,
          weightKg: 12500,
          receiptNo: "F-1",
        },
      ],
    };
  }
  throw new Error(`yanıt yok ${path}`);
}

let location = "";
function LocationProbe() {
  location = useLocation().search;
  return null;
}

function renderPage(entry = "/operations") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <ShipmentsPage />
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

const listCalls = () => calls.filter((c) => c.path.startsWith("/shipment/shipments?"));
const lastList = () => new URLSearchParams(listCalls().at(-1)!.path.split("?")[1]);

beforeEach(() => {
  calls.length = 0;
  location = "";
  withTotals = true;
  extraRows = [];
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
});

afterEach(cleanup);

describe("Sefer listesi (DA-1 1.14)", { timeout: 30_000 }, () => {
  it("Excel düğmesi sefer listesi süzgecini dosya ucuna taşır (sayfalama yok)", async () => {
    renderPage("/operations?durum=IN_TRANSIT&plaka=v1&ara=SF&sayfa=2");
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/shipment/shipments/export");
    expect(url.searchParams.getAll("statusGroup")).toEqual(["IN_TRANSIT"]);
    expect(url.searchParams.getAll("vehicleId")).toEqual(["v1"]);
    expect(url.searchParams.get("search")).toBe("SF");
    expect(url.searchParams.get("page")).toBeNull();
    expect(url.searchParams.get("format")).toBe("XLSX");
    expect(name).toBe("sefer-listesi.xlsx");
  });

  it("araç/dorse, sürücü ve tonaj kolonları kararlı kimlikle; varsayılan sıralama", async () => {
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(within(table).getByText("34AB01 / 34DR02")).toBeTruthy();
    expect(within(table).getByText("Ali Veli")).toBeTruthy();
    expect(within(table).getByText("12,5")).toBeTruthy();
    expect(table.querySelector("th[data-column-id='vehicle']")?.textContent).toBe("Araç");
    expect(table.querySelector("th[data-column-id='driver']")?.textContent).toBe("Sürücü");
    expect(table.querySelector("th[data-column-id='tonnage']")?.textContent).toBe("Tonaj (t)");
    expect(lastList().get("sort")).toBe("plannedPickup,desc");
    // Eski filo listeleri artık istenmez; değerler facets ucundan gelir.
    expect(calls.some((c) => c.path.startsWith("/fleet/"))).toBe(false);
  });

  it("durum çipleri adedi gösterir ve tıklanınca süzer, adres güncellenir", async () => {
    renderPage();
    const chips = await screen.findByRole("group", { name: "Durum" });
    const transit = await within(chips).findByRole("button", { name: "Yolda 2" });
    expect(transit.getAttribute("aria-pressed")).toBe("false");
    fireEvent.click(transit);
    await waitFor(() => expect(lastList().getAll("statusGroup")).toEqual(["IN_TRANSIT"]));
    expect(location).toContain("durum=IN_TRANSIT");
    fireEvent.click(within(chips).getByRole("button", { name: "Planlandı / teklif 4" }));
    await waitFor(() =>
      expect(lastList().getAll("statusGroup")).toEqual(["IN_TRANSIT", "PLANNED"]),
    );
    expect(
      within(chips).getByRole("button", { name: "Yolda 2" }).getAttribute("aria-pressed"),
    ).toBe("true");
  });

  it("plaka kartında 8'den çok değerde arama sunucuya q ile gider, seçim listeyi süzer", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /^Plaka( \(\d+\))? / }));
    const search = await screen.findByLabelText("Plaka içinde ara");
    expect(screen.queryByLabelText("Müşteri içinde ara")).toBeNull();
    fireEvent.change(search, { target: { value: "06" } });
    await waitFor(() =>
      expect(calls.some((c) => c.path.includes("facet=plate") && c.path.includes("q=06"))).toBe(
        true,
      ),
    );
    fireEvent.click(await facetOption("06ZZ99 (3)"));
    await waitFor(() => expect(lastList().getAll("vehicleId")).toEqual(["v99"]));
    expect(location).toContain("plaka=v99");
  });

  it("adresteki süzgeç sorguya geçer; özet gösterilir ve Temizle hepsini kaldırır", async () => {
    renderPage(
      "/operations?durum=IN_TRANSIT&plaka=v1&baslangic=2026-11-01&ara=SF&sayfa=2&sirala=number,asc",
    );
    await screen.findByRole("table", { name: "Seferler" });
    const params = lastList();
    expect(params.getAll("statusGroup")).toEqual(["IN_TRANSIT"]);
    expect(params.getAll("vehicleId")).toEqual(["v1"]);
    expect(params.get("from")).toBe("2026-11-01");
    expect(params.get("search")).toBe("SF");
    expect(params.get("page")).toBe("2");
    expect(params.get("sort")).toBe("number,asc");
    const summary = screen.getByRole("group", { name: "Etkin süzgeçler" });
    expect(await within(summary).findByText("Plaka: 34AB01")).toBeTruthy();
    fireEvent.click(within(summary).getByRole("button", { name: "Temizle" }));
    await waitFor(() => {
      const cleared = lastList();
      expect(cleared.getAll("statusGroup")).toEqual([]);
      expect(cleared.get("vehicleId")).toBeNull();
      expect(cleared.get("from")).toBeNull();
      expect(cleared.get("search")).toBeNull();
      expect(cleared.get("page")).toBe("0");
    });
    expect(location).toBe("?sirala=number%2Casc");
  });

  it("satırda yalnız birincil adım; izin verilmeyen adım pasif ve nedeni erişilebilir", async () => {
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    const blocked = screen.getByRole("button", { name: "Planlandı yap" }) as HTMLButtonElement;
    expect(blocked.disabled).toBe(true);
    const description = document.getElementById(blocked.getAttribute("aria-describedby")!);
    expect(description?.textContent).toContain("Tüm etaplar atanmadan sefer planlanamaz.");
    // İptal birincil değil: satırda düğme yok, menüde.
    expect(screen.queryByRole("button", { name: /Seferi iptal et/ })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "SF-1 · Yüklendi yap" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/shipment/shipments/s1/status",
        body: { status: "LOADED" },
      }),
    );
  });

  it("müşteriye e-posta giden adım (yola çıkış) sefer numaralı onayla ilerler", async () => {
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(screen.getByRole("button", { name: "SF-3 · Yola çıkar" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/SF-3 seferi için/)).toBeTruthy();
    expect(calls.some((c) => c.path === "/shipment/shipments/s3/status")).toBe(false);
    fireEvent.click(within(dialog).getByRole("button", { name: "Yola çıkar" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/shipment/shipments/s3/status",
        body: { status: "IN_TRANSIT" },
      }),
    );
  });

  it("yeni sefer düğmesi sade formu açar", async () => {
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(screen.getByRole("button", { name: "Yeni sefer" }));
    const dialog = await screen.findByRole("dialog");
    expect(await within(dialog).findByRole("button", { name: "Gelişmiş alanlar" })).toBeTruthy();
  });

  it("işlem menüsü çekmece parametresini yazar; satır açılınca etap ve yük kalemleri", async () => {
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(screen.getByRole("button", { name: "SF-1 işlemleri" }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Değişiklik günlüğü" }));
    await waitFor(() => expect(location).toContain("sefer=s1&sekme=gunluk"));
    fireEvent.click(screen.getByRole("button", { name: "SF-1 işlemleri" }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Hareketler" }));
    await waitFor(() => expect(location).toContain("sefer=s1&sekme=hareketler"));

    fireEvent.click(screen.getByRole("button", { name: "SF-1 etap ve yük kalemlerini göster" }));
    const legs = await screen.findByRole("table", { name: "SF-1 Etaplar" });
    expect(within(legs).getByText("452")).toBeTruthy();
    const cargo = screen.getByRole("table", { name: "SF-1 Yük kalemleri" });
    expect(within(cargo).getByText("Demir")).toBeTruthy();
    expect(within(cargo).getByText("12500")).toBeTruthy();
    expect(
      screen
        .getByRole("button", { name: "SF-1 etap ve yük kalemlerini gizle" })
        .getAttribute("aria-expanded"),
    ).toBe("true");
  });

  it("sevk yetkisi olmayan kullanıcıda adım düğmesi ve yeni sefer yok", async () => {
    login(["SHIPMENT_VIEW"]);
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    expect(screen.queryByRole("button", { name: /Yüklendi yap/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Yeni sefer" })).toBeNull();
  });
});

describe("Sefer listesi P4-UI2a (1.14 kalanı, D-15)", { timeout: 30_000 }, () => {
  it("taşeron plakası süzer; kaynak ve açan kullanıcı kartı yok; araç çubuğu tek satır", async () => {
    renderPage("/operations?tasplaka=06TS123");
    await screen.findByRole("table", { name: "Seferler" });
    expect(lastList().getAll("carrierPlate")).toEqual(["06TS123"]);
    await screen.findByRole("button", { name: /^Müşteri( \(\d+\))? / });
    expect(screen.queryByRole("button", { name: /^Açan kullanıcı/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /^Kaynak/ })).toBeNull();
    const toolbar = screen.getByTestId("sefer-suzgec-arac-cubugu");
    expect(within(toolbar).getByLabelText("Ara")).toBeTruthy();
    expect(within(toolbar).getByRole("combobox", { name: "Fatura durumu" })).toBeTruthy();
    expect(within(toolbar).getByRole("button", { name: /Excel/ })).toBeTruthy();
    expect(screen.getByPlaceholderText(/fatura\/irsaliye no, taşeron plakası/)).toBeTruthy();
    expect(screen.getByLabelText("Ara")).toBeTruthy();
  });

  it("araç tipi kolonu ve süzgecin tamamına ait alt toplam satırı", async () => {
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(table.querySelector("th[data-column-id='vehicleType']")?.textContent).toBe("Araç tipi");
    expect(within(table).getAllByText("Tır").length).toBe(3);
    const totals = within(table).getByRole("group", { name: "Süzgeç toplamı" });
    expect(totals.textContent).toContain(
      "Gelir 12.500,50 TL · Gider 8.000,00 TL · Marj 4.500,50 TL",
    );
    expect(totals.textContent).toContain("2 seferin kuru yok");
  });

  it("mali veri izni yoksa (totals alanı yok) alt toplam çizilmez", async () => {
    withTotals = false;
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(within(table).queryByRole("group", { name: "Süzgeç toplamı" })).toBeNull();
  });

  it("fatura yetkisinde menüdeki iptal giderli iptal diyaloğunu açar", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "SHIPMENT_INVOICE"]);
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(screen.getByRole("button", { name: "SF-1 işlemleri" }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Seferi iptal et" }));
    const dialog = await screen.findByRole("dialog", { name: "SF-1 · Seferi iptal et" });
    expect(await within(dialog).findByText("Onay bekleyen açık gider yok.")).toBeTruthy();
    expect(within(dialog).getByLabelText("Müşteriye iptal bedeli faturası kes")).toBeTruthy();
  });
});

describe("Sefer listesi P4b-F1", { timeout: 30_000 }, () => {
  it("kısa başlık ve kırılmayan hücreler", async () => {
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    const header = table.querySelector("th[data-column-id='plannedPickup']") as HTMLElement;
    expect(header.textContent).toBe("Yükleme");
    expect(getComputedStyle(header).whiteSpace).toBe("nowrap");
  });

  it("?asama= tek durumla süzer (ana sayfa kutucuğu); çip kaldırınca adresten silinir", async () => {
    renderPage("/operations?asama=DELIVERED");
    await screen.findByRole("table", { name: "Seferler" });
    expect(lastList().get("status")).toBe("DELIVERED");
    const facetCall = calls.filter((c) => c.path.startsWith("/shipment/shipments/facets")).at(-1)!;
    expect(facetCall.path).toContain("status=DELIVERED");
    fireEvent.click(screen.getByRole("button", { name: "Aşama süzgecini kaldır: Teslim edildi" }));
    await waitFor(() => expect(location).not.toContain("asama="));
  });

  it("?yeni=1 yeni sefer diyaloğunu açar ve parametreyi siler", async () => {
    renderPage("/operations?yeni=1");
    expect(await screen.findByRole("dialog", { name: "Yeni sefer" })).toBeTruthy();
    await waitFor(() => expect(location).not.toContain("yeni="));
  });

  it("?yeni=1 sevk yetkisi olmadan diyalog açmaz", async () => {
    login(["SHIPMENT_VIEW"]);
    renderPage("/operations?yeni=1");
    await screen.findByRole("table", { name: "Seferler" });
    expect(screen.queryByRole("dialog", { name: "Yeni sefer" })).toBeNull();
  });

  it("boş listede açıklama ve 'Yeni sefer' eylemi; süzgeçte 'Temizle'", async () => {
    renderPage("/operations?plaka=v99");
    expect(await screen.findByText("Bu süzgece uyan kayıt yok.")).toBeTruthy();
    const cell = screen.getByText("Bu süzgece uyan kayıt yok.").closest("td")!;
    fireEvent.click(within(cell).getByRole("button", { name: "Temizle" }));
    await waitFor(() => expect(location).not.toContain("plaka="));
  });
});

describe("Sefer eksik durumu (P5-F4)", { timeout: 30_000 }, () => {
  it("eksiği olan satırda ikon + tooltip metni; Durum ve Eksik türü sunucu süzgeci olarak gider", async () => {
    renderPage("/operations?eksik=MISSING&eksikTuru=POD_MISSING");
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(
      within(table).getAllByRole("img", { name: "1 eksik bilgi: Teslim belgesi yok" }).length,
    ).toBeGreaterThan(0);
    expect(lastList().get("completeness")).toBe("MISSING");
    expect(lastList().getAll("missingCode")).toEqual(["POD_MISSING"]);
    expect(table.querySelector("th[data-column-id='completeness']")?.textContent).toBe("Eksik");
  });
});

describe("Sefer listesi P5-F2b yeni katman", { timeout: 30_000 }, () => {
  it("sayfa başlığı + kırıntı, süzgeç kutusu, tablo kutusu; kaydırma kabı konumlu", async () => {
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(screen.getByRole("heading", { level: 1, name: "Seferler" })).toBeTruthy();
    const crumbs = screen.getByRole("navigation", { name: "Kırıntı yolu" });
    expect(within(crumbs).queryByRole("link")).toBeNull();
    expect(within(crumbs).getByText("Operasyon")).toBeTruthy();
    const filters = screen.getByRole("region", { name: "Süzgeç" });
    expect(within(filters).getByLabelText("Ara")).toBeTruthy();
    expect(within(filters).getByTestId("facet-filter-bar")).toBeTruthy();
    expect(within(filters).queryByRole("table")).toBeNull();
    // Önceki taşma düzeltmesi: gizli başlık metinleri kaydırma kabına göre konumlanır.
    const scroller = screen.getByRole("region", { name: "Seferler" });
    expect(scroller.contains(table)).toBe(true);
    expect(getComputedStyle(scroller).position).toBe("relative");
  });
});

describe("Sefer listesi fatura durumu (P6-F1)", { timeout: 30_000 }, () => {
  it("fatura durumu sütunu ve süzgeci (sunucuya invoiceState gider)", async () => {
    extraRows = [
      { ...ROW, id: "s4", number: "SF-4", status: "INVOICED", nextSteps: [] },
      { ...ROW, id: "s5", number: "SF-5", status: "DELIVERED", nextSteps: [] },
    ];
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(table.querySelector("th[data-column-id='invoiceStatus']")?.textContent).toBe(
      "Fatura durumu",
    );
    // "Faturalandı" hem sefer durumu çipinde hem fatura durumu sütununda.
    expect(within(table).getAllByText("Faturalandı").length).toBe(2);
    expect(within(table).getByText("Faturalanmadı")).toBeTruthy();
    expect(within(table).getAllByText("Teslim bekleniyor").length).toBe(3);

    const filters = screen.getByRole("region", { name: "Süzgeç" });
    fireEvent.mouseDown(within(filters).getByRole("combobox", { name: "Fatura durumu" }));
    fireEvent.click(await screen.findByRole("option", { name: "Faturalanmadı" }));
    await waitFor(() => expect(location).toContain("fatura=faturasiz"));
    await waitFor(() => expect(lastList().get("invoiceState")).toBe("UNINVOICED"));
    expect(lastList().has("fatura")).toBe(false);
    expect(lastList().has("invoiceStatus")).toBe(false);
    // Süzgeç adetleri de aynı süzgeçle istenir.
    await waitFor(() => {
      const facetCall = calls
        .filter((c) => c.path.startsWith("/shipment/shipments/facets"))
        .at(-1)!;
      expect(new URLSearchParams(facetCall.path.split("?")[1]).get("invoiceState")).toBe(
        "UNINVOICED",
      );
    });

    // Dosya ekrandaki fatura durumu süzgecini taşır (sunucu tüm sayfalara uygular).
    downloads.length = 0;
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const url = new URL(downloads[0].split("|")[0], "http://x");
    expect(url.searchParams.get("invoiceState")).toBe("UNINVOICED");
  });

  it("adresteki fatura=faturali liste isteğine invoiceState=INVOICED olarak gider", async () => {
    renderPage("/operations?fatura=faturali");
    await screen.findByRole("table", { name: "Seferler" });
    await waitFor(() => expect(lastList().get("invoiceState")).toBe("INVOICED"));
  });
});

describe("Sefer listesi eksik/hasarlı teslim (P16, 1.33)", { timeout: 30_000 }, () => {
  it("yalnız sorunlu teslimde rozet; sorunsuzda rozet yok", async () => {
    extraRows = [
      { ...ROW, id: "s6", number: "SF-6", deliveryIssue: "SHORT_AND_DAMAGED", nextSteps: [] },
      { ...ROW, id: "s7", number: "SF-7", deliveryIssue: "NONE", nextSteps: [] },
    ] as unknown as typeof extraRows;
    renderPage();
    const table = await screen.findByRole("table", { name: "Seferler" });
    expect(table.querySelector("th[data-column-id='deliveryIssue']")?.textContent).toBe(
      "Teslim sorunu",
    );
    const chips = within(table).getAllByTestId("delivery-issue-chip");
    expect(chips).toHaveLength(1);
    expect(chips[0].textContent).toBe("Eksik ve hasarlı");
  });

  it("adresteki teslim= değerleri liste, süzgeç adedi ve dışa aktarıma deliveryIssue olarak gider", async () => {
    downloads.length = 0;
    renderPage("/operations?teslim=SHORT&teslim=DAMAGED");
    await screen.findByRole("table", { name: "Seferler" });
    await waitFor(() => expect(lastList().getAll("deliveryIssue")).toEqual(["SHORT", "DAMAGED"]));
    expect(lastList().has("teslim")).toBe(false);
    await waitFor(() => {
      const facetCall = calls
        .filter((c) => c.path.startsWith("/shipment/shipments/facets"))
        .at(-1)!;
      expect(new URLSearchParams(facetCall.path.split("?")[1]).getAll("deliveryIssue")).toEqual([
        "SHORT",
        "DAMAGED",
      ]);
    });
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const url = new URL(downloads[0].split("|")[0], "http://x");
    expect(url.searchParams.getAll("deliveryIssue")).toEqual(["SHORT", "DAMAGED"]);
  });

  it("Teslim durumu kartı değerleri Türkçe etiketle gösterir ve seçim adrese teslim= yazar", async () => {
    renderPage();
    await screen.findByRole("table", { name: "Seferler" });
    fireEvent.click(await facetOption(/^Eksik/));
    await waitFor(() => expect(location).toContain("teslim=SHORT"));
    await waitFor(() => expect(lastList().getAll("deliveryIssue")).toEqual(["SHORT"]));
  });
});
