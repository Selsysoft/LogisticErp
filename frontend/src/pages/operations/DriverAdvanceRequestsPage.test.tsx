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

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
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

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { DriverRequestsPage } from "./DriverAdvanceRequestsPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

const advance = (id: string, no: string, driver: [string, string], status: string) => ({
  id,
  requestNo: no,
  driverId: driver[0],
  driverCode: driver[0].toUpperCase(),
  driverName: driver[1],
  companyId: "A",
  branchId: "b1",
  branchName: "Merkez",
  kind: "TRIP",
  shipmentId: null,
  shipmentNumber: null,
  amount: 1000,
  currency: "TRY",
  reason: null,
  status,
  rejectReason: null,
  channel: "PHONE",
  requestedAt: "2026-11-20T08:00:00Z",
  requestedByName: null,
  forwardedAt: null,
  forwardedByName: null,
  decidedAt: null,
  decidedByName: null,
  paidAt: null,
  paidByName: null,
  paymentNote: null,
  settlementId: null,
});

const ADVANCES = [
  advance("r1", "AV-000001", ["d1", "Ali Veli"], "SUBMITTED"),
  advance("r2", "AV-000002", ["d2", "Ayşe Kaya"], "SENT_TO_FINANCE"),
  advance("r3", "AV-000003", ["d1", "Ali Veli"], "PAID"),
];

const LEAVES = [
  {
    id: "l1",
    driverId: "d2",
    driverCode: "D2",
    driverName: "Ayşe Kaya",
    companyId: "A",
    branchId: "b1",
    branchName: "Merkez",
    leaveType: "UNPAID",
    startDate: "2026-12-01",
    endDate: "2026-12-02",
    days: 2,
    reason: null,
    status: "SUBMITTED",
    rejectReason: null,
    channel: "DRIVER_WEB",
    requestedAt: "2026-11-20T08:00:00Z",
    requestedByName: null,
    decidedAt: null,
    decidedByName: null,
  },
];

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/advance-requests?")) return page(ADVANCES);
  if (method === "GET" && path.startsWith("/fleet/leave-requests?")) return page(LEAVES);
  if (method === "GET" && path.startsWith("/fleet/drivers?"))
    return page([
      { id: "d1", code: "D1", fullName: "Ali Veli", accountId: "acc1", branchId: "b1" },
    ]);
  if (method === "GET") return [];
  if (method === "POST") return {};
  throw new Error(`yanıt yok ${method} ${path}`);
}

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

const address = () => decodeURIComponent(screen.getByTestId("adres").textContent ?? "");
const rows = () => within(screen.getByRole("table")).getAllByRole("row").slice(1);
const posted = (path: string) => calls.find((c) => c.method === "POST" && c.path === path);

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/operations/driver-requests" element={<DriverRequestsPage />} />
        </Routes>
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function grant(...permissions: string[]) {
  const me = useAuthStore.getState().me!;
  useAuthStore.setState({ me: { ...me, permissions } });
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
      permissions: ["SHIPMENT_VIEW", "FLEET_VIEW", "FLEET_EDIT"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("Operasyon > Sürücü talepleri (P4b-F3a)", { timeout: 30_000 }, () => {
  it("avans listesi: süzgeç çubuğu, durum çipi adrese yazılır ve süzer; sürücü çekmeceye bağlanır", async () => {
    renderAt("/operations/driver-requests");
    await screen.findByRole("table");
    expect(screen.getByRole("tab", { name: "Avans talepleri" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    expect(rows()).toHaveLength(3);
    expect(calls.some((c) => c.path.startsWith("/fleet/advance-requests?page=0&size=200"))).toBe(
      true,
    );
    expect(within(rows()[0]).getByRole("link", { name: "Ali Veli" }).getAttribute("href")).toBe(
      "/fleet/drivers?surucu=d1&sekme=avanslar",
    );
    const chips = screen.getByTestId("avans-talep-suzgec-cipler");
    fireEvent.click(within(chips).getByRole("button", { name: "Yeni talep 1" }));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(address()).toContain("durum=SUBMITTED");
    // Yönetici: yeniyi iletir; finansa iletilmişi reddedemez.
    expect(screen.getByRole("button", { name: "AV-000001 talebini finansa ilet" })).toBeTruthy();
  });

  it("arama adrese yazılır ve listeyi süzer", async () => {
    renderAt("/operations/driver-requests?ara=AV-000002");
    await screen.findByRole("table");
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(within(rows()[0]).getByText("AV-000002")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "AV-000002 talebini reddet" })).toBeNull();
  });

  it("izin listesine geçiş süzgeçleri sıfırlar; izin onaylanır", async () => {
    renderAt("/operations/driver-requests?durum=SUBMITTED");
    await screen.findByRole("table");
    fireEvent.click(screen.getByRole("tab", { name: "İzin talepleri" }));
    await waitFor(() => expect(address()).toBe("?liste=izin"));
    const table = await screen.findByRole("table");
    expect(within(table).getByText("01.12.2026 – 02.12.2026 (2 gün)")).toBeTruthy();
    expect(within(table).getByText("Ücretsiz")).toBeTruthy();
    expect(screen.getByRole("region", { name: "İzin türü" })).toBeTruthy();
    fireEvent.click(
      within(table).getByRole("button", { name: "Ayşe Kaya 01.12.2026 izin talebini onayla" }),
    );
    await waitFor(() => expect(posted("/fleet/leave-requests/l1/approve")).toBeTruthy());
    expect(await screen.findByText("İzin talebi onaylandı.")).toBeTruthy();
  });

  it("yalnız görüntüleme izninde avans listesi yok; hiç izin yoksa açıklama", async () => {
    grant("SHIPMENT_VIEW", "FLEET_VIEW");
    renderAt("/operations/driver-requests?liste=avans");
    await screen.findByRole("table");
    expect(screen.queryByRole("tab", { name: "Avans talepleri" })).toBeNull();
    expect(screen.getByRole("tab", { name: "İzin talepleri" })).toBeTruthy();
    expect(calls.some((c) => c.path.startsWith("/fleet/advance-requests"))).toBe(false);
    cleanup();

    grant("SHIPMENT_VIEW");
    renderAt("/operations/driver-requests");
    expect(await screen.findByText("Sürücü taleplerini görme izniniz yok.")).toBeTruthy();
  });
  it("listeden sürücü seçilerek talep kaydedilir (başlık eylemi)", async () => {
    renderAt("/operations/driver-requests");
    await screen.findByRole("table");
    fireEvent.click(screen.getByRole("button", { name: "Talep kaydet" }));
    const picker = await screen.findByRole("dialog", { name: "Talep için sürücü seçin" });
    const continueButton = within(picker).getByRole("button", { name: "Devam" });
    expect(continueButton).toHaveProperty("disabled", true);
    fireEvent.mouseDown(within(picker).getByRole("combobox", { name: "Sürücü" }));
    fireEvent.click(await screen.findByRole("option", { name: "Ali Veli (D1)" }));
    fireEvent.click(continueButton);
    expect(await screen.findByText("Avans talebi kaydet · Ali Veli")).toBeTruthy();
  });

  it("filo düzenleme izni yoksa talep kaydet görünmez", async () => {
    grant("FINANCE_APPROVE");
    renderAt("/operations/driver-requests");
    await screen.findByRole("table");
    expect(screen.queryByRole("button", { name: "Talep kaydet" })).toBeNull();
  });
});
