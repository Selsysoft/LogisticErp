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
let failApprove = false;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    if (
      failApprove &&
      call.path.endsWith("/approve") &&
      !(call.body as { withoutTrip?: boolean } | undefined)?.withoutTrip
    ) {
      throw new original.ApiError(409, {
        code: "SHIPMENT_NOT_EDITABLE",
        message: "Sefer kapalı.",
        details: [],
        traceId: null,
      });
    }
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
import { DriverExpenseReviewPage } from "./DriverExpenseReviewPage";

const expense = (id: string, status: string, patch: Record<string, unknown> = {}) => ({
  id,
  driverName: "Ali Veli",
  shipmentId: "s1",
  shipmentNumber: "SF-1",
  kind: "FUEL",
  money: { amount: "750.00", currency: "TRY" },
  date: "2026-11-20",
  description: null,
  status,
  reviewNote: null,
  receiptFileId: null,
  driverId: "d1",
  vehicleId: "v1",
  vehiclePlate: "34 AB 1",
  branchId: "b1",
  channel: "DRIVER_PWA",
  receiptNo: "F-1",
  tripCostId: null,
  ...patch,
});

const ROWS = [expense("e1", "PENDING"), expense("e2", "APPROVED", { driverName: "Ayşe Kaya" })];

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/shipment/driver-expenses?")) {
    return { content: ROWS, totalElements: ROWS.length };
  }
  if (method === "POST" && path.endsWith("/approve")) return { ...ROWS[0], status: "APPROVED" };
  if (method === "GET" && path.startsWith("/fleet/drivers")) {
    return { content: [{ id: "d1", code: "S1", fullName: "Ali Veli" }], totalElements: 1 };
  }
  if (method === "GET" && path.startsWith("/finance/currencies")) return [{ code: "TRY" }];
  if (method === "GET" && path.startsWith("/organization/branches")) {
    return { content: [{ id: "b1", name: "Merkez" }], totalElements: 1 };
  }
  if (method === "GET") return { content: [], totalElements: 0 };
  return {};
}

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/operations/driver-expenses" element={<DriverExpenseReviewPage />} />
        </Routes>
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const bodyRows = () => within(screen.getByRole("table")).getAllByRole("row").slice(1);
const approveCalls = () => calls.filter((c) => c.method === "POST" && c.path.endsWith("/approve"));

beforeEach(() => {
  calls.length = 0;
  failApprove = false;
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FLEET_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("Sürücü masrafları (P4b-F4)", { timeout: 30_000 }, () => {
  it("açılışta durum süzgeci 'Onay bekliyor' adrese yazılır; süzgeç çubuğu ve ofisten ekle var", async () => {
    renderAt("/operations/driver-expenses");
    await screen.findByRole("table");
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toContain("durum=PENDING"));
    await waitFor(() => expect(bodyRows()).toHaveLength(1));
    expect(bodyRows()[0].textContent).toContain("Ali Veli");
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Ofisten ekle" })).toBeTruthy();
    // Tüm durumlar yüklenir (durum süzgeci istemcide).
    const list = calls.find((c) => c.path.startsWith("/shipment/driver-expenses?"));
    expect(list?.path).toContain("status=PENDING&status=APPROVED&status=REJECTED");
  });

  it("onay pencere ister: onaysız istek gitmez; Onayla ile POST", async () => {
    renderAt("/operations/driver-expenses?durum=PENDING");
    await screen.findByRole("table");
    fireEvent.click(within(bodyRows()[0]).getByRole("button", { name: "Onayla" }));
    const dialog = await screen.findByRole("dialog", { name: "Masrafı onayla" });
    expect(dialog.textContent).toContain("sürücü carisine alacak");
    expect(approveCalls()).toHaveLength(0);
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    await waitFor(() => expect(approveCalls()).toHaveLength(1));
    expect(approveCalls()[0].path).toBe("/shipment/driver-expenses/e1/approve");
    expect(approveCalls()[0].body).toBeUndefined();
  });

  it("kapalı seferde 409 → 'Sefersiz onayla' işaretlenmeden düğme pasif; işaretleyince withoutTrip", async () => {
    failApprove = true;
    renderAt("/operations/driver-expenses?durum=PENDING");
    await screen.findByRole("table");
    fireEvent.click(within(bodyRows()[0]).getByRole("button", { name: "Onayla" }));
    const dialog = await screen.findByRole("dialog", { name: "Masrafı onayla" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    const option = await within(dialog).findByLabelText("Sefersiz onayla");
    expect(within(dialog).getByRole("button", { name: "Onayla" })).toHaveProperty("disabled", true);
    fireEvent.click(option);
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    await waitFor(() => expect(approveCalls()).toHaveLength(2));
    expect(approveCalls()[1].body).toEqual({ withoutTrip: true });
  });

  it("onaylanmış satırda ayrışık adlı 'Paylaştır' düğmesi var", async () => {
    renderAt("/operations/driver-expenses?durum=APPROVED");
    await screen.findByRole("table");
    await waitFor(() => expect(bodyRows()).toHaveLength(1));
    expect(
      within(bodyRows()[0]).getByRole("button", { name: /Ayşe Kaya .* paylaştır/ }),
    ).toBeTruthy();
  });

  it("durum çipine tıklamak tekli seçer (Onaylandı -> sadece Onaylandı; tekrar tık temizler)", async () => {
    renderAt("/operations/driver-expenses?durum=PENDING");
    await screen.findByRole("table");
    await waitFor(() => expect(bodyRows()).toHaveLength(1));
    expect(bodyRows()[0].textContent).toContain("Ali Veli");

    const chips = screen.getByTestId("surucu-masraf-suzgec-cipler");
    fireEvent.click(within(chips).getByRole("button", { name: "Onaylandı 1" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toBe("?durum=APPROVED"));
    await waitFor(() => expect(bodyRows()).toHaveLength(1));
    expect(bodyRows()[0].textContent).toContain("Ayşe Kaya");

    fireEvent.click(within(chips).getByRole("button", { name: "Onaylandı 1" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toBe(""));
    await waitFor(() => expect(bodyRows()).toHaveLength(2));
  });
});
