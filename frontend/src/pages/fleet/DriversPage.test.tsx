// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// Paralel koşuda (tüm paket) çekmece + süzgeç çizimi 1 sn varsayılanı aşabilir.
configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const downloads: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiDownload: async (path: string, name: string, body?: unknown) => {
      downloads.push(`${path}|${name}|${body === undefined ? "" : JSON.stringify(body)}`);
    },
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { DriverDetailPage, DriversPage } from "./DriversPage";
import { facetRegion } from "../../components/filters/facetTestUtils";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

const DRIVER = {
  id: "d1",
  code: "S1",
  fullName: "Ali Veli",
  phone: null,
  licenseClass: "E",
  status: "ACTIVE",
  accountId: "a1",
  branchId: "b1",
  hireDate: "2026-01-05",
  nationality: "TR",
  nationalIdMasked: "100******46",
  hasAddress: true,
  missingDocumentTypes: ["TACHOGRAPH_CARD", "SGK_ENTRY"],
  activity: "ON_TRIP",
  currentVehicleId: "v1",
  currentVehiclePlate: "34ABC01",
  pendingAdvanceRequests: 2,
  pendingExpenseApprovals: 0,
  pendingLeaveRequests: 1,
  drivingDays: 12,
  missing: [{ code: "DRIVER_NATIONAL_ID_MISSING", severity: "WARNING" }] as {
    code: string;
    severity: "WARNING" | "CRITICAL";
  }[],
};

const TYPES = [
  { id: "t1", code: "TACHOGRAPH_CARD", name: "Takograf kartı", hasExpiry: true },
  { id: "t2", code: "SGK_ENTRY", name: "SGK girişi", hasExpiry: false },
];

const LEDGER = {
  summary: {
    driverId: "d1",
    driverName: "Ali Veli",
    from: "2026-11-01",
    to: "2026-11-23",
    tripCount: 4,
    totalKm: 3200,
    averageKmPerTrip: 800,
    litersPer100Km: 31.5,
    expenseTl: 12000,
    expensePerTripTl: 3000,
  },
  content: [
    {
      id: "e1",
      date: "2026-11-10",
      type: "TRIP",
      description: "SF-1 İstanbul - Ankara",
      reference: null,
      plate: "34ABC01",
      vehicleId: "v1",
      driverId: "d1",
      driverName: "Ali Veli",
      shipmentId: "s1",
      km: 450,
      liters: null,
      amountTl: null,
      expense: false,
      status: "DELIVERED",
    },
    {
      id: "e2",
      date: "2026-11-11",
      type: "PER_DIEM",
      description: "Harcırah",
      reference: null,
      plate: null,
      vehicleId: null,
      driverId: "d1",
      driverName: "Ali Veli",
      shipmentId: null,
      km: null,
      liters: null,
      amountTl: 750,
      expense: true,
      status: null,
    },
  ],
  page: 0,
  size: 10,
  totalElements: 2,
  totalPages: 1,
};

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/drivers?")) {
    return page([
      DRIVER,
      {
        ...DRIVER,
        id: "d2",
        code: "S2",
        fullName: "Ayşe Kaya",
        status: "ON_LEAVE",
        missingDocumentTypes: [],
        activity: "ON_LEAVE",
        currentVehicleId: null,
        currentVehiclePlate: null,
        pendingAdvanceRequests: 0,
        pendingLeaveRequests: 0,
        drivingDays: 0,
      },
    ]);
  }
  if (method === "GET" && path === "/fleet/drivers/d1") return DRIVER;
  if (method === "GET" && path === "/fleet/drivers/d1/vehicles") {
    return [
      {
        id: "a1",
        vehicleId: "v1",
        vehiclePlate: "34ABC01",
        driverId: "d1",
        driverName: "Ali Veli",
        validFrom: "2026-01-01",
        validTo: null,
        note: null,
      },
    ];
  }
  if (method === "GET" && path.startsWith("/fleet/vehicles?")) {
    return page([
      { id: "v1", plate: "34ABC01", kind: "TRACTOR" },
      { id: "v2", plate: "35XYZ02", kind: "TRUCK" },
      { id: "v3", plate: "06DRS03", kind: "TRAILER" },
    ]);
  }
  if (method === "GET" && path === "/fleet/drivers/d1/personal-data") {
    return { driverId: "d1", nationalId: "10000000146", address: "Ankara" };
  }
  if (method === "GET" && path.startsWith("/fleet/drivers/d1/ledger?")) return LEDGER;
  if (method === "GET" && path.startsWith("/fleet/drivers/d2/ledger?")) {
    return { ...LEDGER, summary: { ...LEDGER.summary, totalKm: null, expensePerTripTl: null } };
  }
  if (method === "GET" && path.startsWith("/fleet/drivers/d1/")) return [];
  if (method === "GET" && path.startsWith("/fleet/personnel-document-types")) return TYPES;
  if (method === "GET" && path.startsWith("/organization/branches")) {
    return page([{ id: "b1", name: "Merkez", companyId: "A", active: true }]);
  }
  if (method === "GET" && path === "/fleet/options") {
    return {
      suppliers: [],
      funds: [
        { id: "f1", label: "Kasa TL", kind: "CASH", currency: "TRY", companyId: "A" },
        { id: "f2", label: "Başka şirket kasası", kind: "CASH", currency: "TRY", companyId: "B" },
      ],
    };
  }
  if (method === "GET" && path === "/finance/currencies") {
    return [
      { code: "TRY", name: "Türk lirası" },
      { code: "EUR", name: "Euro" },
    ];
  }
  if (method === "GET" && path.startsWith("/shipment/shipments?")) {
    return page([
      {
        id: "s1",
        number: "SF-1",
        status: "IN_TRANSIT",
        origin: "İstanbul",
        destination: "Ankara",
        plannedPickup: "2026-11-20T08:00:00Z",
        vehiclePlates: ["34ABC01"],
      },
    ]);
  }
  if (method === "GET" && path.startsWith("/shipment/driver-expenses?")) {
    return page([
      {
        id: "e1",
        driverName: "Ali Veli",
        shipmentNumber: null,
        kind: "TOLL",
        money: { amount: 150, currency: "TRY" },
        date: "2026-11-19",
        status: "PENDING",
        receiptNo: "F-9",
      },
    ]);
  }
  if (method === "GET" && path === "/finance/accounts/a1") {
    return { id: "a1", balances: [{ currency: "TRY", balance: 2500, tlBalance: 2500 }] };
  }
  if (method === "GET" && path.startsWith("/finance/accounts/a1/statement")) {
    return {
      currency: "TRY",
      openingBalance: 0,
      lines: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    };
  }
  if (method === "GET") return [];
  if (method === "POST" && path === "/fleet/drivers") return { id: "d9" };
  if (method === "POST" && path === "/fleet/drivers/d9/account")
    return { email: "ayse@sofor.test", status: "INVITED" };
  if (method === "POST" && path.startsWith("/fleet/drivers/d1/")) return { id: "r1" };
  if (method === "POST" && path === "/shipment/driver-expenses") return { id: "e9" };
  if (method === "POST" && path === "/fleet/vehicles/v2/drivers") return {};
  throw new Error(`yanıt yok ${method} ${path}`);
}

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

const address = () => decodeURIComponent(screen.getByTestId("adres").textContent ?? "");
const rows = () => within(screen.getByRole("table")).getAllByRole("row").slice(1);

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/fleet/drivers" element={<DriversPage />} />
          <Route path="/fleet/drivers/:id" element={<DriverDetailPage />} />
        </Routes>
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FLEET_VIEW", "FLEET_EDIT"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [
        {
          id: "A",
          code: "A",
          shortName: "Alfa",
          title: "Alfa",
          defaultCompany: true,
          active: true,
        },
      ],
    },
  });
});

afterEach(cleanup);

describe("Sürücü listesi (DA-2 2.4, 2.9, 2.10)", { timeout: 30_000 }, () => {
  it("listede düz T.C. no yok; talep ve belge simgeleri metinli adla", async () => {
    renderAt("/fleet/drivers");
    const table = await screen.findByRole("table");
    expect(table.textContent).not.toContain("10000000146");

    // Talep simgeleri (karar 7): sayılı ve adlı; talep yoksa simge yok.
    expect(within(table).getByRole("img", { name: "2 bekleyen avans talebi" })).toBeTruthy();
    expect(within(table).getByRole("img", { name: "1 bekleyen izin talebi" })).toBeTruthy();
    expect(within(table).queryByRole("img", { name: /masraf onay/ })).toBeNull();
    // Belge uyarısı tip adlarını çözer.
    await waitFor(() =>
      expect(
        within(table).getByRole("img", {
          name: "Belge uyarısı: Takograf kartı, SGK girişi",
        }),
      ).toBeTruthy(),
    );

    // Durum, eşlenmiş araç ve sürüş günü kolonları; P10-B6 ile puan kolonu (K-7'nin yerine).
    const first = rows()[0];
    expect(within(first).getByText("Yolda")).toBeTruthy();
    expect(within(first).getByRole("link", { name: "34ABC01" }).getAttribute("href")).toBe(
      "/fleet/vehicles?arac=v1",
    );
    expect(table.querySelector("th[data-column-id='drivingDays']")).not.toBeNull();
    expect(within(first).getByText("12")).toBeTruthy();
    expect(table.querySelector("th[data-column-id='score']")?.textContent).toBe("Puan");
    expect(
      within(first).getByRole("button", { name: /performans puanı dökümü$/ }).textContent,
    ).toBe("—");
  });

  it("ay seçimi sürüş gününü o ay için ister; ay adreste", async () => {
    renderAt("/fleet/drivers?ay=2026-01");
    await screen.findByRole("table");
    expect(calls.some((c) => c.path.includes("month=2026-01"))).toBe(true);
    expect(screen.getByRole("combobox", { name: "Ay" }).textContent).toBe("Ocak 2026");
    // Geçersiz ay bu aya düşer.
    cleanup();
    calls.length = 0;
    renderAt("/fleet/drivers?ay=2026-13");
    await screen.findByRole("table");
    expect(calls.some((c) => c.path.includes("month=2026-13"))).toBe(false);
    expect(calls.some((c) => /month=\d{4}-\d{2}/.test(c.path))).toBe(true);
  });

  it("PDF düğmesi sürücü dosya ucuna aramayı taşır", async () => {
    renderAt("/fleet/drivers?ara=Ali");
    await screen.findByRole("table");
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/fleet/drivers/export");
    expect(url.searchParams.get("search")).toBe("Ali");
    expect(url.searchParams.get("format")).toBe("PDF");
    expect(name).toBe("surucu-listesi.pdf");
  });

  it("ekranda süzülen sürücüler dosyaya kimlikle gider", async () => {
    downloads.length = 0;
    renderAt("/fleet/drivers?kayit=ON_LEAVE");
    await screen.findByRole("table");
    await waitFor(() => expect(screen.queryByText("Ali Veli")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, , body] = downloads[0].split("|");
    expect(new URL(path, "http://x").pathname).toBe("/fleet/drivers/export");
    expect(JSON.parse(body).ids).toEqual(["d2"]);
  });

  it("11 haneli arama boşluksuz T.C. no olarak gider", async () => {
    renderAt("/fleet/drivers");
    await screen.findByRole("table");
    fireEvent.change(screen.getByRole("textbox", { name: "Ara" }), {
      target: { value: "100 000 001 46" },
    });
    await waitFor(() =>
      expect(calls.some((c) => c.path.includes("search=10000000146"))).toBe(true),
    );
  });

  it("iş yeri seçilmeden sürücü kaydedilmez; seçilince gövdede gider", async () => {
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Sürücü ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Kod/ }), {
      target: { value: "S3" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Ad soyad/ }), {
      target: { value: "Ayşe Kaya" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /T.C. kimlik no/ }), {
      target: { value: "10000000146" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));

    const branch = within(dialog).getByRole("combobox", { name: /İş yeri/ });
    await waitFor(() => expect(branch.getAttribute("aria-invalid")).toBe("true"));
    expect(calls.some((c) => c.method === "POST")).toBe(false);

    fireEvent.mouseDown(branch);
    fireEvent.click(await screen.findByRole("option", { name: /Merkez/ }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.body).toMatchObject({
      code: "S3",
      fullName: "Ayşe Kaya",
      branchId: "b1",
      nationality: "TR",
      nationalId: "10000000146",
      address: null,
    });
  });

  it("DRIVER_ACCOUNT_MANAGE varsa tek adımda şoför uygulaması hesabı da açılır", async () => {
    grant("FLEET_VIEW", "FLEET_EDIT", "DRIVER_ACCOUNT_MANAGE");
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Sürücü ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Kod/ }), {
      target: { value: "S4" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Ad soyad/ }), {
      target: { value: "Ayşe Hesap" },
    });
    pick(dialog, /İş yeri/, "Merkez");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Kullanıcı e-postası/ }), {
      target: { value: "ayse@sofor.test" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "POST" && c.path === "/fleet/drivers/d9/account")).toBe(
        true,
      ),
    );
  });
});

describe("Sürücü eksik durumu (P5-F4)", { timeout: 30_000 }, () => {
  it("satırda eksik ikonu; Durum süzgeci eksik olanı bırakır", async () => {
    renderAt("/fleet/drivers");
    const table = await screen.findByRole("table");
    expect(
      within(table).getAllByRole("img", { name: "1 eksik bilgi: T.C. kimlik no yok" }).length,
    ).toBeGreaterThan(0);
    const status = facetRegion("Durum");
    fireEvent.click(await within(status).findByLabelText(/Eksik var \(\d+\)/));
    await waitFor(() => expect(address()).toContain("eksik=MISSING"));
    expect(
      within(facetRegion("Eksik türü")).getByLabelText(/T.C. kimlik no yok \(\d+\)/),
    ).toBeTruthy();
  });
});

describe("Sürücü listesi süzgeci ve çekmecesi (P4-UI1b)", { timeout: 30_000 }, () => {
  it("durum çipi ve belge kartı istemcide süzer; süzgeç adreste", async () => {
    renderAt("/fleet/drivers");
    await screen.findByRole("table");
    expect(rows()).toHaveLength(2);
    const chips = screen.getByTestId("surucu-suzgec-cipler");
    // Çipler (karar 6): yolda / müsait / izinde / belge eksik / bekleyen talep.
    expect(within(chips).getByRole("button", { name: "Yolda 1" })).toBeTruthy();
    expect(within(chips).getByRole("button", { name: "Müsait 0" })).toBeTruthy();
    expect(within(chips).getByRole("button", { name: "Belge eksik 1" })).toBeTruthy();
    expect(within(chips).getByRole("button", { name: "Bekleyen talep 1" })).toBeTruthy();
    fireEvent.click(within(chips).getByRole("button", { name: "İzinde 1" }));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(within(rows()[0]).getByText("Ayşe Kaya")).toBeTruthy();
    expect(address()).toContain("durum=ON_LEAVE");
    // Kaskad: eşlenmiş araç kartı durum süzgeciyle sayılır (izindeki sürücünün aracı yok).
    expect(screen.queryByRole("region", { name: "Eşlenmiş araç" })).toBeNull();
    const branch = facetRegion(/İş yeri/);
    await waitFor(() => expect(within(branch).getByLabelText("Merkez (1)")).toBeTruthy());
    // "Ad soyad" kartı kalktı.
    expect(screen.queryByRole("region", { name: "Ad soyad" })).toBeNull();
  });

  it("bekleyen talep çipi ve eşlenmiş araç kartı süzer", async () => {
    renderAt("/fleet/drivers");
    await screen.findByRole("table");
    const vehicle = facetRegion("Eşlenmiş araç");
    fireEvent.click(within(vehicle).getByLabelText("34ABC01 (1)"));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(address()).toContain("plaka=v1");
    fireEvent.click(
      within(screen.getByTestId("surucu-suzgec-cipler")).getByRole("button", {
        name: "Bekleyen talep 1",
      }),
    );
    await waitFor(() => expect(address()).toContain("durum=PENDING"));
    expect(within(rows()[0]).getByText("Ali Veli")).toBeTruthy();
  });

  it("satır tıklaması çekmeceyi açar ve satırı işaretler", async () => {
    renderAt("/fleet/drivers");
    await screen.findByRole("table");
    fireEvent.click(within(rows()[1]).getByText("Ayşe Kaya").closest("td")!.previousSibling!);
    await waitFor(() => expect(address()).toContain("surucu=d2"));
    await waitFor(() => expect(rows()[1].getAttribute("aria-current")).toBe("true"));
  });

  it("ad çekmeceyi açar; eşleme sekmesinden araç değiştirilir (dorse listelenmez)", async () => {
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Ali Veli" }));
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    expect(address()).toContain("surucu=d1");
    fireEvent.click(within(drawer).getByRole("tab", { name: "Eşleme" }));
    await waitFor(() => expect(address()).toContain("sekme=esleme"));
    expect(await within(drawer).findByText("Güncel araç: 34ABC01")).toBeTruthy();
    fireEvent.click(within(drawer).getByRole("button", { name: "Araç değiştir" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Araç/ }));
    expect(screen.queryByRole("option", { name: "06DRS03" })).toBeNull();
    fireEvent.click(await screen.findByRole("option", { name: "35XYZ02" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/fleet/vehicles/v2/drivers"),
      ).toBe(true),
    );
    expect(calls.find((c) => c.path === "/fleet/vehicles/v2/drivers")?.body).toMatchObject({
      driverId: "d1",
      note: null,
    });
  });

  it("belgeler sekmesi personel ve uyum belgelerini birlikte gösterir", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=belgeler");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    expect(await within(drawer).findByRole("heading", { name: "Personel belgeleri" })).toBeTruthy();
    // Personel belgesi ve uyum belgesi (ehliyet, SRC…) ayrı "Belge ekle" düğmeleriyle.
    expect(within(drawer).getAllByRole("button", { name: "Belge ekle" })).toHaveLength(2);
  });
});

describe("Sürücü detayı", { timeout: 30_000 }, () => {
  it("maskeli değer gösterilir; düz kişisel veri yalnız istekle okunur", async () => {
    renderAt("/fleet/drivers/d1");
    expect(await screen.findByText("100******46")).toBeTruthy();
    expect(screen.getByText("Adres kayıtlı")).toBeTruthy();
    expect(calls.some((c) => c.path.endsWith("/personal-data"))).toBe(false);

    fireEvent.click(screen.getByRole("button", { name: "Kişisel veriyi göster" }));
    expect(await screen.findByText("10000000146")).toBeTruthy();
    expect(screen.getByText("Ankara")).toBeTruthy();
  });
});

function grant(...permissions: string[]) {
  const me = useAuthStore.getState().me!;
  useAuthStore.setState({ me: { ...me, permissions } });
}

async function openMenuItem(driverName: string, item: string) {
  fireEvent.click(await screen.findByRole("button", { name: `${driverName} işlemleri` }));
  fireEvent.click(await screen.findByRole("menuitem", { name: item }));
  return formDialog();
}

/** Form diyaloğu (P4b-F3a: veri gelene kadar aynı başlıklı yükleme penceresi açık durur). */
async function formDialog(name?: string | RegExp) {
  return waitFor(() => {
    const dialog = screen.getByRole("dialog", name ? { name } : undefined);
    if (!dialog.querySelector("form")) throw new Error("diyalog yükleniyor");
    return dialog;
  });
}

function pick(dialog: HTMLElement, label: RegExp, option: string) {
  fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: label }));
  fireEvent.click(screen.getByRole("option", { name: option }));
}

const posted = (path: string) => calls.find((c) => c.method === "POST" && c.path === path);

describe("Sürücü satırı ⋮ menüsü (P4b-F2, karar 8)", { timeout: 30_000 }, () => {
  it("öğeler izne göre görünür; menü satırı açmaz", async () => {
    grant("FLEET_VIEW");
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Ali Veli işlemleri" }));
    const menu = await screen.findByRole("menu");
    expect(
      within(menu)
        .getAllByRole("menuitem")
        .map((i) => i.textContent),
    ).toEqual(["Araç eşlemesi"]);
    expect(address()).not.toContain("surucu=");
    cleanup();

    grant(
      "FLEET_VIEW",
      "FLEET_EDIT",
      "FINANCE_PAYMENT_CREATE",
      "SHIPMENT_DISPATCH",
      "FINANCE_VIEW",
      "FINANCE_EMPLOYEE_VIEW",
    );
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Ali Veli işlemleri" }));
    const full = await screen.findByRole("menu");
    expect(
      within(full)
        .getAllByRole("menuitem")
        .map((i) => i.textContent),
    ).toEqual([
      "Avans öde",
      "Avans talebi kaydet",
      "Masraf gir",
      "Maaş / prim / harcırah ödemesi",
      "Belge yükle",
      "İzin kaydet",
      "Cari ekstre",
      "Araç eşlemesi",
    ]);
    fireEvent.click(within(full).getByRole("menuitem", { name: "Cari ekstre" }));
    await waitFor(() => expect(address()).toContain("surucu=d1"));
    expect(address()).toContain("sekme=ekstre");
  });

  it("avans talebi telefon kanalıyla sürücü adına kaydedilir", async () => {
    renderAt("/fleet/drivers");
    const dialog = await openMenuItem("Ali Veli", "Avans talebi kaydet");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "1500" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Neden/ }), {
      target: { value: "Yakıt" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/advance-requests")).toBeTruthy());
    expect(posted("/fleet/drivers/d1/advance-requests")?.body).toEqual({
      kind: "TRIP",
      money: { amount: "1500", currency: "TRY" },
      reason: "Yakıt",
      channel: "PHONE",
    });
    // Diyalog tıklamaları satıra kabarcıklanıp çekmeceyi açmaz.
    expect(address()).not.toContain("surucu=");
  });

  it("prim ödemesi sürücünün şirketinin kasasından, fon para birimiyle; maaş türü sunulmaz", async () => {
    grant("FLEET_VIEW", "FINANCE_PAYMENT_CREATE");
    renderAt("/fleet/drivers");
    const dialog = await openMenuItem("Ali Veli", "Maaş / prim / harcırah ödemesi");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Ödeme türü/ }));
    expect(screen.queryByRole("option", { name: "Maaş (elden)" })).toBeNull();
    fireEvent.keyDown(screen.getByRole("listbox"), { key: "Escape" });
    pick(dialog, /Ödeme türü/, "Prim");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Banka\/Kasa/ }));
    expect(screen.queryByRole("option", { name: "Başka şirket kasası" })).toBeNull();
    fireEvent.click(screen.getByRole("option", { name: "Kasa TL" }));
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "30000" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/payments")).toBeTruthy());
    expect(posted("/fleet/drivers/d1/payments")?.body).toMatchObject({
      kind: "BONUS",
      money: { amount: "30000", currency: "TRY" },
      fundAccountId: "f1",
      note: null,
    });
  });

  it("avans öde iş yerini sürücüden alır", async () => {
    grant("FLEET_VIEW", "FINANCE_PAYMENT_CREATE");
    renderAt("/fleet/drivers");
    const dialog = await openMenuItem("Ali Veli", "Avans öde");
    expect(within(dialog).queryByRole("combobox", { name: /İş yeri/ })).toBeNull();
    // DA-20b P4: avans türü zorunlu.
    pick(dialog, /Avans türü/, "Maaşa mahsuben avans");
    pick(dialog, /Banka\/Kasa/, "Kasa TL");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "500" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/advances")).toBeTruthy());
    expect(posted("/fleet/drivers/d1/advances")?.body).toMatchObject({
      branchId: "b1",
      fundAccountId: "f1",
      money: { amount: "500", currency: "TRY" },
      kind: "SALARY",
      shipmentId: null,
    });
  });

  it("izin kaydı ve ofisten masraf girişi mevcut uçlara gider", async () => {
    grant("FLEET_VIEW", "FLEET_EDIT", "SHIPMENT_DISPATCH");
    renderAt("/fleet/drivers");
    let dialog = await openMenuItem("Ali Veli", "İzin kaydet");
    pick(dialog, /İzin türü/, "Ücretsiz");
    pick(dialog, /Kanal/, "Ofis");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/leave-requests")).toBeTruthy());
    expect(posted("/fleet/drivers/d1/leave-requests")?.body).toMatchObject({
      leaveType: "UNPAID",
      channel: "OFFICE",
      reason: null,
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    dialog = await openMenuItem("Ali Veli", "Masraf gir");
    pick(dialog, /Gider türü/, "Geçiş");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "120" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Fiş no/ }), {
      target: { value: "F-1" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posted("/shipment/driver-expenses")).toBeTruthy());
    expect(posted("/shipment/driver-expenses")?.body).toMatchObject({
      driverId: "d1",
      vehicleId: "v1",
      kind: "TOLL",
      money: { amount: "120", currency: "TRY" },
      receiptNo: "F-1",
      channel: "PHONE",
    });
  });
});

describe("Sürücü kartı sekmeleri (P4b-F2)", { timeout: 30_000 }, () => {
  it("genel özet: güncel araç, sürüş günü, bekleyen talepler; cari bakiye yalnız izinle", async () => {
    renderAt("/fleet/drivers?surucu=d1");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    const summary = await within(drawer).findByLabelText("Sürücü özeti");
    expect(within(summary).getByRole("link", { name: "34ABC01" })).toBeTruthy();
    expect(
      within(summary).getByText("2 bekleyen avans talebi · 1 bekleyen izin talebi"),
    ).toBeTruthy();
    expect(within(summary).queryByText("Cari bakiye")).toBeNull();
    // Ekstre sekmesi FINANCE_EMPLOYEE_VIEW olmadan yok; seferler SHIPMENT_VIEW olmadan yok.
    expect(within(drawer).queryByRole("tab", { name: "Ekstre" })).toBeNull();
    expect(within(drawer).queryByRole("tab", { name: "Seferler" })).toBeNull();
  });

  it("döküm sekmesi başlık özetini, satırları ve süzgeci sunucuya iletir", async () => {
    grant("FLEET_VIEW", "FINANCIAL_VIEW");
    renderAt("/fleet/drivers?surucu=d1&sekme=dokum");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    const summary = await within(drawer).findByLabelText("Sürücü dökümü özeti");
    expect(within(summary).getByText("3.200,00")).toBeTruthy();
    expect(within(summary).getByText("31,50")).toBeTruthy();
    expect(within(summary).getByText("12.000,00 TL")).toBeTruthy();
    expect(within(summary).getByText("3.000,00 TL")).toBeTruthy();
    expect(
      await within(drawer).findByRole("link", { name: "SF-1 İstanbul - Ankara" }),
    ).toBeTruthy();
    expect(within(drawer).getByText("750,00 TL")).toBeTruthy();
    expect(within(drawer).getByRole("tab", { name: "Döküm" })).toBeTruthy();
    expect(within(drawer).queryByRole("tab", { name: "Seferler" })).toBeNull();

    fireEvent.mouseDown(within(drawer).getByRole("combobox", { name: "Tür" }));
    fireEvent.click(await screen.findByRole("option", { name: "Yalnız giderler" }));
    await waitFor(() =>
      expect(calls.some((c) => c.path.includes("/fleet/drivers/d1/ledger?type=EXPENSE"))).toBe(
        true,
      ),
    );
  });

  it("döküm: FINANCIAL_VIEW yoksa masraf özeti ve tutar sütunu yok", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=dokum");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    const summary = await within(drawer).findByLabelText("Sürücü dökümü özeti");
    expect(within(summary).queryByText("Masraf")).toBeNull();
    expect(within(summary).queryByText("Sefer başına masraf")).toBeNull();
    expect(within(summary).getByText("Tüketim (L/100 km)")).toBeTruthy();
    expect(within(drawer).queryByRole("columnheader", { name: "Tutar" })).toBeNull();
  });

  it("ekstre sürücünün cari kaydıyla dolar", async () => {
    grant("FLEET_VIEW", "SHIPMENT_VIEW", "FINANCE_VIEW", "FINANCE_EMPLOYEE_VIEW");
    renderAt("/fleet/drivers?surucu=d1&sekme=ekstre");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    expect(await within(drawer).findByText("Bu aralıkta hareket yok.")).toBeTruthy();
    expect(
      calls.some((c) => c.path.startsWith("/finance/accounts/a1/statement?currency=TRY")),
    ).toBe(true);
    fireEvent.click(within(drawer).getByRole("tab", { name: "Genel" }));
    expect(await within(drawer).findByText("2.500,00 TRY")).toBeTruthy();
  });

  it("izni olmayan sekme adreste olsa da genel sekme açılır", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=ekstre");
    const drawer = await screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
    expect(within(drawer).getByRole("tab", { name: "Genel" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    expect(calls.some((c) => c.path.includes("/statement"))).toBe(false);
  });
});

describe("Sürücü listesi döküm sütunları (P7-F3)", { timeout: 30_000 }, () => {
  it("km, tüketim ve sefer başına masraf sütunları dökümden dolar", async () => {
    grant("FLEET_VIEW", "FINANCIAL_VIEW");
    renderAt("/fleet/drivers");
    expect(await screen.findByRole("columnheader", { name: "Km" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "L/100 km" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Sefer başı masraf" })).toBeTruthy();
    expect(await screen.findByText("3.200,00")).toBeTruthy();
    expect(await screen.findByText("3.000,00 TL")).toBeTruthy();
    expect(calls.some((c) => c.path.startsWith("/fleet/drivers/d2/ledger?"))).toBe(true);
  });

  it("FINANCIAL_VIEW yoksa masraf sütunu yok", async () => {
    renderAt("/fleet/drivers");
    expect(await screen.findByRole("columnheader", { name: "Km" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Sefer başı masraf" })).toBeNull();
  });
});
