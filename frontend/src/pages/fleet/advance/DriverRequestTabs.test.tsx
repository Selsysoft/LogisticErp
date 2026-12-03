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
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { useCompanyStore } from "../../../auth/companyStore";
import { DriversPage } from "../DriversPage";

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
  hireDate: null,
  nationality: "TR",
  nationalIdMasked: null,
  hasAddress: false,
  missingDocumentTypes: [],
  activity: "AVAILABLE",
  currentVehicleId: null,
  currentVehiclePlate: null,
  pendingAdvanceRequests: 1,
  pendingExpenseApprovals: 0,
  pendingLeaveRequests: 1,
  drivingDays: 0,
};

const base = {
  driverId: "d1",
  driverCode: "S1",
  driverName: "Ali Veli",
  companyId: "A",
  branchId: "b1",
  branchName: "Merkez",
  shipmentId: null,
  shipmentNumber: null,
  currency: "TRY",
  requestedByName: null,
  forwardedAt: null,
  forwardedByName: null,
  decidedAt: null,
  decidedByName: null,
  paidAt: null,
  paidByName: null,
  paymentNote: null,
  settlementId: null,
  rejectReason: null,
  requestedAt: "2026-11-20T08:00:00Z",
};

const ADVANCES = [
  {
    ...base,
    id: "r1",
    requestNo: "AV-000001",
    kind: "TRIP",
    amount: 1500,
    reason: "Yakıt",
    status: "SUBMITTED",
    channel: "PHONE",
  },
  {
    ...base,
    id: "r2",
    requestNo: "AV-000002",
    kind: "SALARY",
    amount: 4000,
    reason: null,
    status: "APPROVED",
    channel: "DRIVER_WEB",
  },
  {
    ...base,
    id: "r3",
    requestNo: "AV-000003",
    kind: "TRIP",
    amount: 900,
    reason: null,
    status: "REJECTED",
    rejectReason: "Açık avans var",
    channel: "DRIVER_PWA",
  },
  {
    ...base,
    id: "r4",
    requestNo: "AV-000004",
    kind: "TRIP",
    amount: 700,
    reason: null,
    status: "PAID",
    paidByName: "Finans Uzmanı",
    channel: "OFFICE",
  },
];

const LEAVES = [
  {
    id: "l1",
    driverId: "d1",
    driverCode: "S1",
    driverName: "Ali Veli",
    companyId: "A",
    branchId: "b1",
    branchName: "Merkez",
    leaveType: "PAID",
    startDate: "2026-12-01",
    endDate: "2026-12-03",
    days: 3,
    reason: "Aile",
    status: "SUBMITTED",
    rejectReason: null,
    channel: "PHONE",
    requestedAt: "2026-11-20T08:00:00Z",
    requestedByName: "Yönetici",
    decidedAt: null,
    decidedByName: null,
  },
];

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/drivers?")) return page([DRIVER]);
  if (method === "GET" && path === "/fleet/drivers/d1") return DRIVER;
  if (method === "GET" && path === "/fleet/drivers/d1/advance-requests") return ADVANCES;
  if (method === "GET" && path === "/fleet/drivers/d1/leave-requests") return LEAVES;
  if (method === "GET" && path === "/fleet/drivers/d1/deductions") return [];
  if (method === "GET" && path === "/fleet/advance-requests/r4/events") {
    return [
      {
        action: "SUBMITTED",
        fromStatus: null,
        toStatus: "SUBMITTED",
        note: null,
        userName: "Yönetici",
        at: "2026-11-20T08:00:00Z",
      },
      {
        action: "PAID",
        fromStatus: "SUBMITTED",
        toStatus: "PAID",
        note: null,
        userName: "Finans Uzmanı",
        at: "2026-11-20T09:00:00Z",
      },
    ];
  }
  if (method === "GET" && path === "/fleet/advance-settings") {
    return [{ companyId: "A", companyName: "Alfa", autoLimit: 2000, currency: "TRY" }];
  }
  if (method === "GET" && path.startsWith("/organization/branches")) {
    return page([{ id: "b1", name: "Merkez", companyId: "A", active: true }]);
  }
  if (method === "GET" && path === "/fleet/options") {
    return {
      suppliers: [],
      funds: [
        { id: "f1", label: "Kasa TL", kind: "CASH", currency: "TRY", companyId: "A" },
        { id: "f2", label: "Kasa EUR", kind: "CASH", currency: "EUR", companyId: "A" },
        { id: "f3", label: "Başka şirket kasası", kind: "CASH", currency: "TRY", companyId: "B" },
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
        vehiclePlates: [],
      },
      {
        id: "s2",
        number: "SF-2",
        status: "CANCELLED",
        origin: "İzmir",
        destination: "Bursa",
        plannedPickup: "2026-11-10T08:00:00Z",
        vehiclePlates: [],
      },
    ]);
  }
  if (method === "GET") return [];
  if (method === "POST") return { id: "x" };
  throw new Error(`yanıt yok ${method} ${path}`);
}

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/fleet/drivers" element={<DriversPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function grant(...permissions: string[]) {
  const me = useAuthStore.getState().me!;
  useAuthStore.setState({ me: { ...me, permissions } });
}

const posted = (path: string) => calls.find((c) => c.method === "POST" && c.path === path);

function pick(dialog: HTMLElement, label: RegExp, option: string) {
  fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: label }));
  fireEvent.click(screen.getByRole("option", { name: option }));
}

/** Form diyaloğu (P4b-F3a: veri gelene kadar aynı başlıklı yükleme penceresi açık durur). */
async function formDialog(name?: string | RegExp) {
  return waitFor(() => {
    const dialog = screen.getByRole("dialog", name ? { name } : undefined);
    if (!dialog.querySelector("form")) throw new Error("diyalog yükleniyor");
    return dialog;
  });
}

async function drawer() {
  return screen.findByRole("region", { name: "S1 · Ali Veli · Aktif" });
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

describe("Sürücü çekmecesi Avanslar sekmesi (P4b-F3a)", { timeout: 30_000 }, () => {
  it("avans okuma izni yoksa sekme yok, izin sekmesi FLEET_VIEW ile var", async () => {
    grant("FLEET_VIEW");
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    expect(within(region).queryByRole("tab", { name: "Avanslar" })).toBeNull();
    expect(within(region).getByRole("tab", { name: "İzinler" })).toBeTruthy();
    expect(within(region).getByRole("tab", { name: "Genel" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    expect(calls.some((c) => c.path.includes("/advance-requests"))).toBe(false);
  });

  it("talepler durum, ret nedeni, kanal ve ödeyenle; yönetici ilet/reddet görür, öde görmez", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    const table = await within(region).findByRole("table");
    expect(within(table).getByText("Yeni talep")).toBeTruthy();
    expect(within(table).getByText("Açık avans var")).toBeTruthy();
    expect(within(table).getByText("Ödeyen: Finans Uzmanı")).toBeTruthy();
    expect(within(table).getByText("Telefon")).toBeTruthy();
    expect(within(table).getByText("Sürücü (web)")).toBeTruthy();
    expect(
      within(table).getByRole("button", { name: "AV-000001 talebini finansa ilet" }),
    ).toBeTruthy();
    expect(within(table).getByRole("button", { name: "AV-000001 talebini reddet" })).toBeTruthy();
    // Finansa iletilmiş/onaylı talebi yalnız finans reddeder; ödeme izni yok.
    expect(within(table).queryByRole("button", { name: "AV-000002 talebini reddet" })).toBeNull();
    expect(within(table).queryByRole("button", { name: /talebini (doğrudan )?öde$/ })).toBeNull();
    expect(within(region).queryByRole("button", { name: "Avans öde" })).toBeNull();

    fireEvent.click(within(table).getByRole("button", { name: "AV-000001 talebini finansa ilet" }));
    await waitFor(() => expect(posted("/fleet/advance-requests/r1/forward")).toBeTruthy());
    expect(await within(region).findByText("AV-000001 finansa iletildi.")).toBeTruthy();
  });

  it("finans: onaylıyı öder, yeniyi doğrudan öder; fon talebin şirketi ve para biriminden", async () => {
    grant("FLEET_VIEW", "FINANCE_APPROVE", "FINANCE_PAYMENT_CREATE");
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    const table = await within(region).findByRole("table");
    expect(within(table).queryByRole("button", { name: /finansa ilet/ })).toBeNull();
    expect(within(table).getByRole("button", { name: "AV-000001 talebini onayla" })).toBeTruthy();
    expect(within(table).getByRole("button", { name: "AV-000002 talebini reddet" })).toBeTruthy();

    fireEvent.click(within(table).getByRole("button", { name: "AV-000002 talebini öde" }));
    const dialog = await formDialog(/Avans öde · AV-000002/);
    expect(within(dialog).getByText(/İş yeri: Merkez/)).toBeTruthy();
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Banka\/Kasa/ }));
    expect(screen.queryByRole("option", { name: "Kasa EUR" })).toBeNull();
    expect(screen.queryByRole("option", { name: "Başka şirket kasası" })).toBeNull();
    fireEvent.click(screen.getByRole("option", { name: "Kasa TL" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(posted("/fleet/advance-requests/r2/pay")).toBeTruthy());
    expect(posted("/fleet/advance-requests/r2/pay")?.body).toMatchObject({
      fundAccountId: "f1",
      note: null,
    });
    expect(await screen.findByText("Avans ödendi.")).toBeTruthy();
  });

  it("doğrudan ödemede şirket eşiği gösterilir", async () => {
    grant("FLEET_VIEW", "FINANCE_PAYMENT_CREATE");
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    fireEvent.click(
      await within(region).findByRole("button", { name: "AV-000001 talebini doğrudan öde" }),
    );
    const dialog = await formDialog(/Doğrudan öde · AV-000001/);
    expect(await within(dialog).findByText(/eşiği 2\.000,00 TRY/)).toBeTruthy();
    expect(within(dialog).getByRole("button", { name: "Doğrudan öde" })).toBeTruthy();
  });

  it("ret nedeni zorunlu ve gövdede gider", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    fireEvent.click(
      await within(region).findByRole("button", { name: "AV-000001 talebini reddet" }),
    );
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Reddet" }));
    expect(await within(dialog).findByText("Bu alan zorunlu.")).toBeTruthy();
    expect(posted("/fleet/advance-requests/r1/reject")).toBeUndefined();
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Ret nedeni/ }), {
      target: { value: "Bütçe yok" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Reddet" }));
    await waitFor(() => expect(posted("/fleet/advance-requests/r1/reject")).toBeTruthy());
    expect(posted("/fleet/advance-requests/r1/reject")?.body).toEqual({ reason: "Bütçe yok" });
  });

  it("geçmiş olayları listeler", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    fireEvent.click(
      await within(region).findByRole("button", { name: "AV-000004 talebinin geçmişi" }),
    );
    const dialog = await screen.findByRole("dialog", { name: "Talep geçmişi · AV-000004" });
    expect(await within(dialog).findByText("Ödendi · Finans Uzmanı")).toBeTruthy();
  });

  it("talep kaydı: sefer isteğe bağlı (iptal hariç), kanal telefon, başarı bildirimi", async () => {
    grant("FLEET_VIEW", "FLEET_EDIT", "SHIPMENT_VIEW");
    renderAt("/fleet/drivers?surucu=d1&sekme=avanslar");
    const region = await drawer();
    fireEvent.click(await within(region).findByRole("button", { name: "Avans talebi kaydet" }));
    const dialog = await formDialog(/Avans talebi kaydet · Ali Veli/);
    fireEvent.mouseDown(await within(dialog).findByRole("combobox", { name: /Sefer/ }));
    expect(screen.queryByRole("option", { name: /SF-2/ })).toBeNull();
    fireEvent.click(screen.getByRole("option", { name: "SF-1 · İstanbul → Ankara" }));
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "1000" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/advance-requests")).toBeTruthy());
    expect(posted("/fleet/drivers/d1/advance-requests")?.body).toEqual({
      kind: "TRIP",
      shipmentId: "s1",
      money: { amount: "1000", currency: "TRY" },
      reason: null,
      channel: "PHONE",
    });
    expect(await screen.findByText("Avans talebi kaydedildi.")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
  });
});

describe("Sürücü çekmecesi İzinler sekmesi (P4b-F3a)", { timeout: 30_000 }, () => {
  it("izin talebini onaylar; yalnız görüntüleme izninde eylem yok", async () => {
    renderAt("/fleet/drivers?surucu=d1&sekme=izinler");
    const region = await drawer();
    const table = await within(region).findByRole("table");
    expect(within(table).getByText("01.12.2026 – 03.12.2026 (3 gün)")).toBeTruthy();
    fireEvent.click(
      within(table).getByRole("button", { name: "Ali Veli 01.12.2026 izin talebini onayla" }),
    );
    await waitFor(() => expect(posted("/fleet/leave-requests/l1/approve")).toBeTruthy());
    cleanup();

    grant("FLEET_VIEW");
    renderAt("/fleet/drivers?surucu=d1&sekme=izinler");
    const readOnly = await within(await drawer()).findByRole("table");
    expect(within(readOnly).queryByRole("button", { name: /izin talebini/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "İzin kaydet" })).toBeNull();
  });

  it("⋮ menüsündeki avans öde diyaloğu iş yerini kilitli gösterir", async () => {
    grant("FLEET_VIEW", "FINANCE_PAYMENT_CREATE");
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Ali Veli işlemleri" }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Avans öde" }));
    const dialog = await formDialog("Avans öde · Ali Veli");
    expect(await within(dialog).findByText(/İş yeri: Merkez \(sürücünün iş yeri/)).toBeTruthy();
    pick(dialog, /Avans türü/, "Şirket adına harcama avansı");
    pick(dialog, /Banka\/Kasa/, "Kasa TL");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Tutar/ }), {
      target: { value: "250" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(posted("/fleet/drivers/d1/advances")).toBeTruthy());
    expect(await screen.findByText("Avans ödendi.")).toBeTruthy();
  });
});
