// @vitest-environment jsdom
import { ThemeProvider } from "@mui/material";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { ApiError, apiGet, apiRequest, apiUpload } from "../../api/client";
import { Me, useAuthStore } from "../../auth/authStore";
import { theme } from "../../theme";
import { isDriverOnly } from "./access";
import { SelfAdvancesPage, validAmount } from "./SelfAdvancesPage";
import { SelfAssetsPage } from "./SelfAssetsPage";
import { SelfDocumentsPage } from "./SelfDocumentsPage";
import { SelfEarningsPage } from "./SelfEarningsPage";
import { canCancelLeave, SelfLeavesPage } from "./SelfLeavesPage";
import { SelfServiceLayout } from "./SelfServiceLayout";
import { documentState, SelfSummaryPage } from "./SelfSummaryPage";
import { mapUrl, SelfTripDetailPage, SelfTripsPage } from "./SelfTripsPage";
import { ShellSwitch } from "./ShellSwitch";
import type {
  DriverAccountSummary,
  DriverSelf,
  DriverTripDetail,
  DriverTripListItem,
  MyAdvanceRequest,
  MyLeaveRequest,
} from "./types";

// MUI seçim/diyalog akışları jsdom'da yavaş: varsayılan 5 sn yetmeyebilir.
vi.setConfig({ testTimeout: 30_000 });

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
  apiUpload: vi.fn(),
}));

const driverMe: Me = {
  id: "u1",
  email: "surucu@acme.test",
  fullName: "Veli Sürücü",
  tenant: "acme",
  permissions: ["DRIVER_APP"],
  roles: ["Sürücü"],
  landingPath: "/hesabim",
  twoFactorEnabled: false,
  linkedDriverId: "d1",
};

const profile: DriverSelf = {
  id: "d1",
  code: "D-01",
  fullName: "Veli Sürücü",
  phone: "0555 000 00 00",
  licenseClass: "CE",
  status: "ACTIVE",
  branchId: "b1",
  branchName: "Merkez",
  companyId: "c1",
  companyName: "Acme Lojistik",
  nationalIdMasked: "123******01",
  hasAddress: true,
  currentVehiclePlate: "34 ABC 123",
  documents: [
    { code: "LICENSE", name: null, expiresOn: "2000-01-01" },
    { code: "SRC", name: null, expiresOn: null },
  ],
};

const trip: DriverTripListItem = {
  id: "s1",
  number: "SF-0001",
  status: "QUOTED",
  confirmed: false,
  origin: "İstanbul",
  destination: "Ankara",
  plannedPickup: "2026-11-22T06:00:00Z",
  plannedDelivery: "2026-11-23T06:00:00Z",
  vehiclePlate: "34 ABC 123",
};

const advance = (over: Partial<MyAdvanceRequest>): MyAdvanceRequest => ({
  id: "a1",
  requestNo: "AV-000001",
  kind: "TRIP",
  shipmentId: null,
  shipmentNumber: null,
  amount: 1500,
  currency: "TRY",
  reason: null,
  status: "SUBMITTED",
  rejectReason: null,
  channel: "DRIVER_WEB",
  requestedAt: "2026-11-21T08:00:00Z",
  decidedAt: null,
  paidAt: null,
  ...over,
});

const leave = (over: Partial<MyLeaveRequest>): MyLeaveRequest => ({
  id: "l1",
  leaveType: "PAID",
  startDate: "2099-01-10",
  endDate: "2099-01-12",
  days: 3,
  reason: null,
  status: "SUBMITTED",
  rejectReason: null,
  channel: "DRIVER_WEB",
  requestedAt: "2026-11-21T08:00:00Z",
  decidedAt: null,
  ...over,
});

const page = <T,>(content: T[], totalPages = 1) => ({
  content,
  page: 0,
  size: content.length,
  totalElements: content.length,
  totalPages,
});

let responses: Record<string, unknown>;

function notLinked() {
  return new ApiError(403, {
    code: "DRIVER_NOT_LINKED",
    message: "Hesap sürücüye bağlı değil.",
    details: [],
    traceId: null,
  });
}

beforeEach(() => {
  useAuthStore.setState({ status: "authenticated", me: driverMe });
  const summary: DriverAccountSummary = {
    balances: [{ currency: "TRY", amount: 2500 }],
    openRequests: 1,
    recentRequests: [],
  };
  responses = {
    "/driver/me": profile,
    "/driver/account-summary": summary,
    "/driver/trips/list": page([trip]),
    "/driver/advance-requests": [],
    "/driver/leave-requests": [],
    "/driver/asset-requests": [],
  };
  vi.mocked(apiGet).mockImplementation(async (path: string) => {
    const key = path.split("?")[0];
    const value = responses[key];
    if (value instanceof Error) throw value;
    if (value === undefined) throw new Error(`beklenmeyen istek: ${path}`);
    return value;
  });
  vi.mocked(apiRequest).mockReset();
});

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

function Where() {
  const location = useLocation();
  return <div data-testid="where">{location.pathname + location.search}</div>;
}

function renderAt(path: string, routes: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ThemeProvider theme={theme}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[path]}>
          <Routes>{routes}</Routes>
          <Where />
        </MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

const selfRoutes = (
  <>
    <Route path="/hesabim" element={<SelfServiceLayout />}>
      <Route index element={<SelfSummaryPage />} />
      <Route path="seferler" element={<SelfTripsPage />} />
      <Route path="seferler/:id" element={<SelfTripDetailPage />} />
      <Route path="avanslar" element={<SelfAdvancesPage />} />
      <Route path="kazanclarim" element={<SelfEarningsPage />} />
      <Route path="zimmetim" element={<SelfAssetsPage />} />
      <Route path="evraklarim" element={<SelfDocumentsPage />} />
      <Route path="izinler" element={<SelfLeavesPage />} />
      <Route path="ayarlar" element={<div>ayarlar sayfası</div>} />
    </Route>
    <Route element={<ShellSwitch />}>
      <Route path="/" element={<div>açılış</div>} />
      <Route path="/dashboard" element={<div>ofis ana sayfa</div>} />
      <Route path="/fleet" element={<div>filo</div>} />
      <Route path="/account" element={<div>hesap ayarları sayfası</div>} />
      <Route path="*" element={<div>bulunamadı</div>} />
    </Route>
  </>
);

const where = () => screen.getByTestId("where").textContent;

describe("sürücü-yalnız kullanıcı", () => {
  it("yalnız DRIVER_APP izni olan kullanıcıdır (bağlı olsun olmasın)", () => {
    expect(isDriverOnly(driverMe)).toBe(true);
    expect(isDriverOnly({ ...driverMe, linkedDriverId: null })).toBe(true);
    expect(isDriverOnly({ ...driverMe, permissions: ["DRIVER_APP", "FLEET_VIEW"] })).toBe(false);
    expect(isDriverOnly({ ...driverMe, permissions: [] })).toBe(false);
    expect(isDriverOnly(null)).toBe(false);
  });
});

describe("ShellSwitch: ofis kabuğu sürücüye hiçbir adreste görünmez", () => {
  it.each(["/dashboard", "/fleet", "/olmayan/yol"])("%s Hesabım'a döner", async (path) => {
    renderAt(path, selfRoutes);
    await waitFor(() => expect(where()).toBe("/hesabim"));
    expect(screen.queryByRole("navigation", { name: "Ana menü" })).toBeNull();
    expect(screen.getByRole("heading", { level: 1, name: "Hesabım" })).toBeTruthy();
  });

  it("/account aynı adreste yalın kabukta açılır; Ayarlar sekmesi seçili", async () => {
    renderAt("/account", selfRoutes);
    expect(await screen.findByText("hesap ayarları sayfası")).toBeTruthy();
    expect(where()).toBe("/account");
    expect(screen.queryByRole("navigation", { name: "Ana menü" })).toBeNull();
    expect(screen.getByRole("tab", { name: "Ayarlar" }).getAttribute("aria-selected")).toBe("true");
  });

  it("/ açılış yönlendirmesine bırakılır", () => {
    renderAt("/", selfRoutes);
    expect(screen.getByText("açılış")).toBeTruthy();
  });

  it("ofis kullanıcısında AppShell çizilir", async () => {
    useAuthStore.setState({ me: { ...driverMe, permissions: ["FLEET_VIEW"] } });
    renderAt("/fleet", selfRoutes);
    expect(await screen.findByText("filo")).toBeTruthy();
    expect(where()).toBe("/fleet");
    expect(document.getElementById("user-menu-button")).toBeTruthy();
  });
});

describe("Hesabım kabuğu", () => {
  it("sekmeler, acil durum notu, sefer uygulaması bağlantısı; sürücüde ofis bağlantısı yok", async () => {
    renderAt("/hesabim", selfRoutes);
    const tabs = screen.getByRole("tablist", { name: "Hesabım bölümleri" });
    expect(
      within(tabs)
        .getAllByRole("tab")
        .map((tab) => tab.textContent),
    ).toEqual([
      "Özet",
      "Seferlerim",
      "Kazançlarım",
      "Zimmetim",
      "Evraklarım",
      "Avanslarım",
      "İzinlerim",
      "Ayarlar",
    ]);
    expect(screen.getByText(/Acil durumda yetkiliyi telefonla arayın/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Sefer uygulaması" }).getAttribute("href")).toBe(
      "/driver",
    );
    expect(screen.queryByRole("link", { name: "Ofis ekranları" })).toBeNull();
    expect(await screen.findByText("2.500,00 TRY")).toBeTruthy();
  });

  it("karma kullanıcıya ofis ekranlarına dönüş bağlantısı gösterir", () => {
    useAuthStore.setState({ me: { ...driverMe, permissions: ["DRIVER_APP", "FLEET_VIEW"] } });
    renderAt("/hesabim", selfRoutes);
    expect(screen.getByRole("link", { name: "Ofis ekranları" }).getAttribute("href")).toBe("/");
  });

  it("bağlı sürücüsü olmayan kullanıcı açıklama görür; Ayarlar yine açılır", async () => {
    responses["/driver/me"] = notLinked();
    renderAt("/hesabim/seferler", selfRoutes);
    expect(await screen.findByText("Hesabınız sürücü kaydına bağlı değil")).toBeTruthy();
    cleanup();
    renderAt("/hesabim/ayarlar", selfRoutes);
    expect(await screen.findByText("ayarlar sayfası")).toBeTruthy();
  });
});

describe("Özet", () => {
  it("kişisel bilgi (maskeli T.C.), belge uyarısı, açık avans ve sıradaki sefer", async () => {
    renderAt("/hesabim", selfRoutes);
    expect(await screen.findByText("123******01")).toBeTruthy();
    expect(screen.getByText("Ehliyet")).toBeTruthy();
    expect(screen.getByText("Süresi doldu")).toBeTruthy();
    expect(screen.getByText("Süresiz")).toBeTruthy();
    expect(screen.getByText("1 talebiniz karar bekliyor.")).toBeTruthy();
    expect(screen.getByRole("link", { name: "SF-0001" }).getAttribute("href")).toBe(
      "/hesabim/seferler/s1",
    );
    // Teklif aşamasındaki sefer PWA'da yok: "Sefer uygulamasında aç" çıkmaz.
    expect(screen.queryByRole("link", { name: "Sefer uygulamasında aç" })).toBeNull();
    expect(screen.getByRole("link", { name: "Avans talep et" }).getAttribute("href")).toBe(
      "/hesabim/avanslar?yeni=1",
    );
  });

  it("belge durumu: geçmiş, 30 gün içinde, süresiz", () => {
    expect(documentState("2026-11-20", "2026-11-21")).toBe("expired");
    expect(documentState("2026-12-21", "2026-11-21")).toBe("soon");
    expect(documentState("2026-12-22", "2026-11-21")).toBe("ok");
    expect(documentState(null, "2026-11-21")).toBe("ok");
  });
});

describe("Seferlerim", () => {
  it("gelecek seferler; kesinleşmemiş etiketi; geçmişe geçiş adrese yazılır", async () => {
    responses["/driver/trips/list"] = page([trip], 3);
    renderAt("/hesabim/seferler", selfRoutes);
    expect(await screen.findByText("Kesinleşmedi")).toBeTruthy();
    expect(vi.mocked(apiGet)).toHaveBeenCalledWith(
      "/driver/trips/list?scope=UPCOMING&page=0&size=10",
    );
    const pager = screen.getByRole("navigation", { name: /sayfa/i });
    fireEvent.click(within(pager).getByRole("button", { name: /2/ }));
    await waitFor(() => expect(where()).toBe("/hesabim/seferler?sayfa=2"));
    fireEvent.click(screen.getByRole("button", { name: "Geçmiş" }));
    await waitFor(() => expect(where()).toBe("/hesabim/seferler?donem=gecmis"));
    expect(vi.mocked(apiGet)).toHaveBeenCalledWith("/driver/trips/list?scope=PAST&page=0&size=10");
  });

  it("liste kartında teslim adresi ve harita bağlantısı (güvenli rel); adressiz sefer uyarılır", async () => {
    const withStop: DriverTripListItem = {
      ...trip,
      id: "s2",
      number: "SF-0002",
      destinationStop: {
        name: "Alıcı Depo",
        address: "Kızılay Cd. 5",
        city: "Ankara",
        district: "Çankaya",
        latitude: 39.9,
        longitude: 32.8,
      },
    };
    responses["/driver/trips/list"] = page([trip, withStop]);
    renderAt("/hesabim/seferler?donem=gecmis", selfRoutes);
    expect(
      await screen.findByText("Teslim adresi: Alıcı Depo, Kızılay Cd. 5, Çankaya / Ankara"),
    ).toBeTruthy();
    expect(screen.getByText("Teslim adresi: Teslim adresi girilmemiş.")).toBeTruthy();
    const map = screen.getByRole("link", { name: "Haritada aç" });
    expect(map.getAttribute("href")).toBe("https://www.openstreetmap.org/?mlat=39.9&mlon=32.8");
    expect(map.getAttribute("rel")).toBe("noopener noreferrer");
    expect(map.getAttribute("target")).toBe("_blank");
  });

  it("boş geçmiş listede açıklama", async () => {
    responses["/driver/trips/list"] = page([]);
    renderAt("/hesabim/seferler?donem=gecmis", selfRoutes);
    expect(await screen.findByText("Tamamlanmış seferiniz yok.")).toBeTruthy();
  });

  it("ayrıntı: koordinatlı durakta harita, koordinatsızda adres, irtibat telefonu", async () => {
    const detail: DriverTripDetail = {
      ...trip,
      status: "PLANNED",
      confirmed: true,
      shipperName: "Gönderici Tekstil",
      consigneeName: "Alıcı Mağazacılık",
      legs: [],
      cargo: [{ description: "Kumaş", weightKg: 5000 }],
      stops: [
        {
          sequenceNo: 1,
          kind: "PICKUP",
          status: "PENDING",
          name: "Depo",
          address: "Organize Sanayi",
          city: "İstanbul",
          district: "Tuzla",
          latitude: 40.8,
          longitude: 29.3,
          plannedAt: null,
          contactName: "Ali",
          contactPhone: "0555 111 22 33",
        },
        {
          sequenceNo: 2,
          kind: "DELIVERY",
          status: "PENDING",
          name: null,
          address: "Kızılay Cd. 5",
          city: "Ankara",
          district: null,
          latitude: null,
          longitude: null,
          plannedAt: null,
          contactName: null,
          contactPhone: null,
        },
      ],
    };
    responses["/driver/trips/s1/detail"] = detail;
    renderAt("/hesabim/seferler/s1", selfRoutes);
    expect(await screen.findByText("Gönderici: Gönderici Tekstil", { exact: false })).toBeTruthy();
    const maps = screen.getAllByRole("link", { name: "Haritada aç" });
    expect(maps).toHaveLength(1);
    expect(maps[0].getAttribute("href")).toBe("https://www.openstreetmap.org/?mlat=40.8&mlon=29.3");
    expect(screen.getByText("Kızılay Cd. 5, Ankara")).toBeTruthy();
    expect(screen.getByRole("link", { name: "0555 111 22 33" }).getAttribute("href")).toBe(
      "tel:05551112233",
    );
    expect(screen.queryByText(/TRY/)).toBeNull();
  });

  it("başkasının seferi: sunucu 404 iletisi görünür", async () => {
    responses["/driver/trips/x/detail"] = new ApiError(404, {
      code: "TRIP_NOT_FOUND",
      message: "Sefer bulunamadı.",
      details: [],
      traceId: null,
    });
    renderAt("/hesabim/seferler/x", selfRoutes);
    expect(await screen.findByText("Sefer bulunamadı.")).toBeTruthy();
  });

  it("harita bağlantısı yalnız iki koordinat doluysa", () => {
    expect(mapUrl({ latitude: null, longitude: 29 })).toBeNull();
    expect(mapUrl({ latitude: 0, longitude: 0 })).toContain("mlat=0&mlon=0");
  });
});

describe("Avanslarım", () => {
  it("talep gönderir: tür, sefer, tutar (virgüllü), açıklama ve istemci anahtarı", async () => {
    responses["/driver/trips/list"] = page([{ ...trip, status: "PLANNED", confirmed: true }]);
    vi.mocked(apiRequest).mockResolvedValue(advance({}));
    renderAt("/hesabim/avanslar?yeni=1", selfRoutes);
    const dialog = await screen.findByRole("dialog", { name: "Avans talep et" });
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: "Sefer" }));
    fireEvent.click(await screen.findByRole("option", { name: /SF-0001/ }));
    fireEvent.change(within(dialog).getByRole("textbox", { name: "Tutar" }), {
      target: { value: "1500,50" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: "Açıklama" }), {
      target: { value: "Yakıt" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Talebi gönder" }));
    await waitFor(() => expect(apiRequest).toHaveBeenCalled());
    const [method, path, body] = vi.mocked(apiRequest).mock.calls[0];
    expect([method, path]).toEqual(["POST", "/driver/advance-requests"]);
    expect(body).toMatchObject({
      kind: "TRIP",
      shipmentId: "s1",
      money: { amount: "1500.50", currency: "TRY" },
      reason: "Yakıt",
    });
    expect((body as { clientId: string }).clientId).toBeTruthy();
    expect(await screen.findByText("Avans talebiniz gönderildi.")).toBeTruthy();
    await waitFor(() => expect(where()).toBe("/hesabim/avanslar"));
  });

  it("geçersiz tutarla gönderilmez", async () => {
    renderAt("/hesabim/avanslar?yeni=1", selfRoutes);
    const dialog = await screen.findByRole("dialog", { name: "Avans talep et" });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Maaş avansı" }));
    expect(within(dialog).queryByRole("combobox", { name: "Sefer" })).toBeNull();
    fireEvent.click(within(dialog).getByRole("button", { name: "Talebi gönder" }));
    expect(await within(dialog).findByText("Sıfırdan büyük bir tutar girin.")).toBeTruthy();
    expect(apiRequest).not.toHaveBeenCalled();
    expect(validAmount("0")).toBe(false);
    expect(validAmount("12,5")).toBe(true);
    expect(validAmount("1.234,5")).toBe(false);
  });

  it("ret nedeni görünür; yalnız gönderilen/finanstaki talep geri çekilir (onayla)", async () => {
    responses["/driver/advance-requests"] = [
      advance({ id: "a1", status: "SENT_TO_FINANCE" }),
      advance({ id: "a2", requestNo: "AV-000002", status: "REJECTED", rejectReason: "Limit" }),
      advance({ id: "a3", requestNo: "AV-000003", status: "PAID", paidAt: "2026-11-21T09:00:00Z" }),
    ];
    vi.mocked(apiRequest).mockResolvedValue(advance({ status: "CANCELLED" }));
    renderAt("/hesabim/avanslar", selfRoutes);
    expect(await screen.findByText("Ret nedeni: Limit")).toBeTruthy();
    expect(screen.getByText("Ödendi")).toBeTruthy();
    const cancels = screen.getAllByRole("button", { name: "Talebi geri çek" });
    expect(cancels).toHaveLength(1);
    fireEvent.click(cancels[0]);
    const confirm = await screen.findByRole("dialog", { name: "Talep geri çekilsin mi?" });
    fireEvent.click(within(confirm).getByRole("button", { name: "Talebi geri çek" }));
    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith("POST", "/driver/advance-requests/a1/cancel"),
    );
  });

  it("boş listede açıklama ve birincil eylem", async () => {
    renderAt("/hesabim/avanslar", selfRoutes);
    expect(await screen.findByText("Avans talebiniz yok.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Avans talep et" })).toBeTruthy();
  });
});

describe("İzinlerim", () => {
  it("bitiş başlangıçtan önceyse gönderilmez; geçerli talep gönderilir", async () => {
    vi.mocked(apiRequest).mockResolvedValue(leave({}));
    renderAt("/hesabim/izinler?yeni=1", selfRoutes);
    const dialog = await screen.findByRole("dialog", { name: "İzin talep et" });
    const start = within(dialog).getByRole("textbox", { name: /Başlangıç/ });
    const end = within(dialog).getByRole("textbox", { name: /Bitiş/ });
    fireEvent.change(start, { target: { value: "12.01.2099" } });
    fireEvent.change(end, { target: { value: "14.01.2099" } });
    // Başlangıç bitişin ötesine alınırsa bitiş alanı hatalı görünür ve gönderilmez.
    fireEvent.change(start, { target: { value: "15.01.2099" } });
    expect(await within(dialog).findByText("Bitiş başlangıçtan önce olamaz.")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Talebi gönder" }));
    expect(apiRequest).not.toHaveBeenCalled();
    fireEvent.change(end, { target: { value: "16.01.2099" } });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Ücretsiz izin" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Talebi gönder" }));
    await waitFor(() => expect(apiRequest).toHaveBeenCalled());
    const [method, path, body] = vi.mocked(apiRequest).mock.calls[0];
    expect([method, path]).toEqual(["POST", "/driver/leave-requests"]);
    expect(body).toMatchObject({
      leaveType: "UNPAID",
      startDate: "2099-01-15",
      endDate: "2099-01-16",
    });
    expect(await screen.findByText("İzin talebiniz gönderildi.")).toBeTruthy();
  });

  it("liste: aralık, gün, ret nedeni; geri çekme kuralı", async () => {
    responses["/driver/leave-requests"] = [
      leave({ id: "l1" }),
      leave({ id: "l2", status: "REJECTED", rejectReason: "Yoğun dönem" }),
    ];
    renderAt("/hesabim/izinler", selfRoutes);
    expect(await screen.findByText("Ret nedeni: Yoğun dönem")).toBeTruthy();
    expect(screen.getAllByText("10.01.2099 – 12.01.2099")).toHaveLength(2);
    expect(screen.getAllByRole("button", { name: "Talebi geri çek" })).toHaveLength(1);
    expect(
      canCancelLeave(leave({ status: "APPROVED", startDate: "2026-11-22" }), "2026-11-21"),
    ).toBe(true);
    expect(
      canCancelLeave(leave({ status: "APPROVED", startDate: "2026-11-21" }), "2026-11-21"),
    ).toBe(false);
    expect(canCancelLeave(leave({ status: "CANCELLED" }), "2026-11-21")).toBe(false);
  });
});

describe("Kazançlarım ve Zimmetim", () => {
  const line = {
    currency: "TRY",
    officialSalary: 20000,
    cashSalary: 5000,
    perDiem: 1200,
    bonus: 300,
    other: 0,
    deductions: 100,
    advancesPaid: 2000,
    openAdvance: 1500,
    openDebt: 0,
    paid: 23000,
    remaining: 1400,
  };

  it("dönem ve kalemler para birimi kutusunda; dönem seçilince uç tarihle çağrılır", async () => {
    responses["/driver/earnings"] = {
      driverId: "d1",
      driverName: "Veli Sürücü",
      from: "2026-11-01",
      to: "2026-11-30",
      lines: [line],
    };
    renderAt("/hesabim/kazanclarim", selfRoutes);
    expect(await screen.findByText("Resmi maaş")).toBeTruthy();
    expect(screen.getByText("20.000,00 TRY")).toBeTruthy();
    expect(screen.getByText("Kalan")).toBeTruthy();
    expect(screen.getByText(/Dönem: 01\.11\.2026/)).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Kazançlarım" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    fireEvent.change(screen.getByLabelText("Başlangıç"), { target: { value: "2026-10-01" } });
    await waitFor(() =>
      expect(vi.mocked(apiGet)).toHaveBeenCalledWith("/driver/earnings?from=2026-10-01"),
    );
  });

  it("kazanç yoksa boş durum", async () => {
    responses["/driver/earnings"] = {
      driverId: "d1",
      driverName: "Veli",
      from: "2026-11-01",
      to: "2026-11-30",
      lines: [],
    };
    renderAt("/hesabim/kazanclarim", selfRoutes);
    expect(await screen.findByText("Bu dönemde kazanç kaydınız yok.")).toBeTruthy();
  });

  it("zimmetler: ad, durum, seri no; boşsa açıklama", async () => {
    responses["/driver/assets"] = [
      {
        id: "z1",
        assetName: "Tablet",
        assetCategory: "Elektronik",
        serialNo: "SN-77",
        quantity: 1,
        assignedOn: "2026-10-01",
        closedOn: null,
        status: "ACTIVE",
        notes: null,
        receivedAt: null,
      },
    ];
    const first = renderAt("/hesabim/zimmetim", selfRoutes);
    expect(await screen.findByText("Tablet")).toBeTruthy();
    expect(screen.getByText("Üzerinizde")).toBeTruthy();
    expect(screen.getByText(/Seri no: SN-77/)).toBeTruthy();
    first.unmount();
    responses["/driver/assets"] = [];
    renderAt("/hesabim/zimmetim", selfRoutes);
    expect(await screen.findByText("Üzerinizde zimmetli eşya yok.")).toBeTruthy();
  });

  const tablet = {
    id: "z1",
    assetName: "Tablet",
    assetCategory: null,
    serialNo: null,
    quantity: 1,
    assignedOn: "2026-10-01",
    closedOn: null,
    status: "ACTIVE",
    notes: null,
    receivedAt: null,
  };

  it("teslim aldım: dosya seçilmeden onaylanmaz, dosyayla gönderilir", async () => {
    responses["/driver/assets"] = [tablet];
    vi.mocked(apiUpload).mockResolvedValue({});
    renderAt("/hesabim/zimmetim", selfRoutes);
    fireEvent.click(await screen.findByRole("button", { name: "Teslim aldım" }));
    const confirm = screen.getByRole("button", { name: "Onayla" }) as HTMLButtonElement;
    expect(confirm.disabled).toBe(true);
    const file = new File(["x"], "teslim.jpg", { type: "image/jpeg" });
    fireEvent.change(screen.getByTestId("receive-file"), { target: { files: [file] } });
    expect(confirm.disabled).toBe(false);
    fireEvent.click(confirm);
    await waitFor(() => expect(vi.mocked(apiUpload)).toHaveBeenCalledTimes(1));
    const [path, form] = vi.mocked(apiUpload).mock.calls[0];
    expect(path).toBe("/driver/assets/z1/receive");
    expect((form as FormData).get("file")).toBeTruthy();
  });

  it("zimmet talebi: bildirilen kesinti onaydan önce görünür; açık talepte yeni talep yok", async () => {
    responses["/driver/assets"] = [{ ...tablet, receivedAt: "2026-10-02T08:00:00Z" }];
    responses["/driver/asset-requests"] = [
      {
        id: "r1",
        assignmentId: "z1",
        assetName: "Tablet",
        driverId: "d1",
        driverName: "Veli",
        kind: "LOSS",
        note: "Kayboldu",
        fileId: null,
        status: "QUOTED",
        deduction: { amount: "750.00", currency: "TRY" },
        chargeDriver: true,
        outcome: null,
        decisionNote: null,
        createdAt: "2026-12-01T08:00:00Z",
        quotedAt: "2026-12-02T08:00:00Z",
        decidedAt: null,
      },
    ];
    renderAt("/hesabim/zimmetim", selfRoutes);
    expect(await screen.findByText(/Bildirilen kesinti: 750,00 TRY/)).toBeTruthy();
    expect(screen.getByText(/Teslim aldığınızı onayladınız/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Teslim aldım" })).toBeNull();
    expect(screen.queryByRole("button", { name: "İade / hasar / kayıp bildir" })).toBeNull();
  });

  const licenseRow = {
    source: "COMPLIANCE",
    code: "LICENSE",
    name: null,
    personnelTypeId: null,
    hasExpiry: true,
    required: false,
    warningDays: 30,
    documentId: "doc1",
    number: "E-1",
    issuedOn: "2020-01-01",
    expiresOn: "2027-01-10",
    state: "EXPIRING",
    latest: {
      id: "s1",
      driverId: "d1",
      driverName: "Veli",
      source: "COMPLIANCE",
      code: "LICENSE",
      name: null,
      number: "E-0",
      issuedOn: null,
      expiresOn: null,
      note: null,
      status: "REJECTED",
      decisionNote: "Arka yüz yok",
      createdAt: "2026-12-01T08:00:00Z",
      decidedAt: "2026-12-02T08:00:00Z",
      fileIds: ["f1"],
    },
  };

  it("evraklarım: süre durumu, red gerekçesi; yenileme dosyasız gönderilmez", async () => {
    responses["/driver/documents"] = [licenseRow];
    vi.mocked(apiUpload).mockResolvedValue({});
    renderAt("/hesabim/evraklarim", selfRoutes);
    expect(await screen.findByText("Ehliyet")).toBeTruthy();
    expect(screen.getByText("Süresi yaklaşıyor")).toBeTruthy();
    // Kişisel evrak paylaşılmaz (SFR-F09-003, §18).
    expect(screen.queryByRole("button", { name: "Paylaş" })).toBeNull();
    expect(screen.getByText("Arka yüz yok")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Yenisini yükle" }));
    const send = screen.getByRole("button", { name: "Gönder" }) as HTMLButtonElement;
    expect(send.disabled).toBe(true);
    fireEvent.change(screen.getByTestId("document-files"), {
      target: { files: [new File(["%PDF"], "e.pdf", { type: "application/pdf" })] },
    });
    fireEvent.change(screen.getByRole("textbox", { name: "Belge no" }), {
      target: { value: "E-2" },
    });
    fireEvent.click(send);
    await waitFor(() => expect(vi.mocked(apiUpload)).toHaveBeenCalledTimes(1));
    const [path, form] = vi.mocked(apiUpload).mock.calls[0];
    expect(path).toBe("/driver/documents/submissions");
    expect((form as FormData).get("complianceType")).toBe("LICENSE");
    expect((form as FormData).get("number")).toBe("E-2");
    expect((form as FormData).getAll("file")).toHaveLength(1);
  });

  it("evraklarım: incelemedeki başvuruda yeniden yükleme düğmesi yok", async () => {
    responses["/driver/documents"] = [
      { ...licenseRow, latest: { ...licenseRow.latest, status: "SUBMITTED", decisionNote: null } },
    ];
    renderAt("/hesabim/evraklarim", selfRoutes);
    expect(await screen.findByText(/Yüklendi, incelemede/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Yenisini yükle" })).toBeNull();
  });

  it("zimmet talebi gönderimi tür ve açıklamayla gider", async () => {
    responses["/driver/assets"] = [tablet];
    vi.mocked(apiUpload).mockResolvedValue({});
    renderAt("/hesabim/zimmetim", selfRoutes);
    fireEvent.click(await screen.findByRole("button", { name: "İade / hasar / kayıp bildir" }));
    fireEvent.click(screen.getByRole("radio", { name: "Hasar" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Açıklama" }), {
      target: { value: "Ekran kırık" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gönder" }));
    await waitFor(() => expect(vi.mocked(apiUpload)).toHaveBeenCalledTimes(1));
    const [path, form] = vi.mocked(apiUpload).mock.calls[0];
    expect(path).toBe("/driver/assets/z1/requests");
    expect((form as FormData).get("kind")).toBe("DAMAGE");
    expect((form as FormData).get("note")).toBe("Ekran kırık");
    expect((form as FormData).get("clientId")).toBeTruthy();
  });
});
