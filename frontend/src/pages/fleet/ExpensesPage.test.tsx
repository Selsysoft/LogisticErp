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
let expenses: unknown[] = [];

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
import { ExpensesPage } from "./ExpensesPage";

const page = (content: unknown[]) => ({ content, totalElements: content.length });

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/expenses?")) return page(expenses);
  if (method === "GET" && path.startsWith("/fleet/vehicles?")) {
    return page([{ id: "v1", plate: "34 AB 1", branchId: "b1" }]);
  }
  if (method === "GET" && path.startsWith("/fleet/drivers")) {
    return page([
      { id: "d1", code: "S1", fullName: "Ali Veli", accountId: "a1", currentVehicleId: "v1" },
    ]);
  }
  if (method === "GET" && path === "/fleet/options") return { suppliers: [], funds: [] };
  if (method === "GET" && path === "/finance/currencies") return [{ code: "TRY", name: "TL" }];
  if (method === "GET" && path.startsWith("/organization/branches")) {
    return page([{ id: "b1", name: "Merkez", companyId: null, active: true }]);
  }
  if (method === "GET" && path.includes("/current-assignment")) {
    return { driverId: null, driverName: null };
  }
  if (method === "GET" && path.startsWith("/fleet/expense-items")) {
    return [
      {
        id: "ei-1",
        name: "Yangın tüpü",
        expenseKind: "EQUIPMENT",
        assetTracked: true,
        assetCategory: "Güvenlik ekipmanı",
        active: true,
      },
    ];
  }
  if (method === "GET" && path.startsWith("/fleet/assets/vehicle-history")) {
    return [
      {
        id: "prev-1",
        assetId: "asset-prev",
        assetName: "Yangın tüpü",
        vehicleId: "v1",
        vehiclePlate: "34 AB 1",
        driverId: "d1",
        driverName: "Ali Veli",
        quantity: 1,
        assignedOn: "2026-11-10",
        status: "ACTIVE",
      },
    ];
  }
  if (method === "GET") return page([]);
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
          <Route path="/fleet/expenses" element={<ExpensesPage />} />
        </Routes>
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  expenses = [];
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
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("Araç masrafları (P4b-F4)", { timeout: 30_000 }, () => {
  it("boş listede açıklama ve 'Gider ekle'; tek düğme tür menüsünü açar (yeni türler dahil)", async () => {
    renderAt("/fleet/expenses");
    await screen.findByText("Henüz araç masrafı yok.");
    const buttons = screen.getAllByRole("button", { name: "Gider ekle" });
    expect(buttons.length).toBeGreaterThanOrEqual(1);
    fireEvent.click(buttons[0]);
    const menu = await screen.findByRole("menu", { name: "Gider türü seçin" });
    for (const kind of ["Yakıt", "Geçiş ücreti", "Trafik cezası", "Yıkama", "Otopark"]) {
      expect(within(menu).getByRole("menuitem", { name: kind })).toBeTruthy();
    }
  });

  it("?yeni=1&surucu= sözleşmesi: menü açılır; seçilen türde sürücü ve 'Sürücü ödedi' hazır", async () => {
    renderAt("/fleet/expenses?yeni=1&surucu=d1");
    const menu = await screen.findByRole("menu", { name: "Gider türü seçin" });
    fireEvent.click(within(menu).getByRole("menuitem", { name: "Geçiş ücreti" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Geçiş ücreti gideri")).toBeTruthy();
    await waitFor(() =>
      // 2026-12-02: sürücü alanı aramalı (Autocomplete); seçili ad girişin değeridir.
      expect(
        (within(dialog).getByRole("combobox", { name: "Sürücü" }) as HTMLInputElement).value,
      ).toContain("Ali Veli"),
    );
    expect(within(dialog).getByRole("combobox", { name: /Kim ödedi/ }).textContent).toContain(
      "Sürücü ödedi",
    );
    expect(
      (within(dialog).getByRole("combobox", { name: /Araç/ }) as HTMLInputElement).value,
    ).toContain("34 AB 1");
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).not.toContain("yeni"));
  });

  it("ters kayıt tarihli onay penceresi ister; onaysız istek gitmez", async () => {
    expenses = [
      {
        id: "x1",
        vehicleId: "v1",
        kind: "TOLL",
        expenseDate: "2026-11-20",
        odometerKm: null,
        description: null,
        money: { amount: "100.00", currency: "TRY" },
        tlAmount: 100,
        liters: null,
        station: null,
        tirePosition: null,
        nextDueDate: null,
        nextDueKm: null,
        branchId: "b1",
        paidBy: "DRIVER",
        driverId: "d1",
        receiptNo: "F-9",
      },
    ];
    renderAt("/fleet/expenses");
    const table = await screen.findByRole("table");
    await waitFor(() => expect(table.textContent).toContain("Sürücü ödedi"));
    expect(table.textContent).toContain("F-9");
    fireEvent.click(within(table).getByRole("button", { name: /ters kayıt$/ }));
    const dialog = await screen.findByRole("dialog");
    expect(dialog.textContent).toContain("Masrafı ters kayıtla kapat");
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.click(within(dialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "POST")?.path).toBe("/fleet/expenses/x1/reverse"),
    );
  });

  it("FINANCIAL_VIEW yoksa tutar sütunu hiç çizilmez; izin varsa çizilir (P5-F3)", async () => {
    const row = {
      id: "x2",
      vehicleId: "v1",
      kind: "TOLL",
      expenseDate: "2026-11-20",
      odometerKm: null,
      description: null,
      money: null,
      tlAmount: null,
      branchId: "b1",
      paidBy: "SUPPLIER",
      driverId: null,
      receiptNo: "F-1",
    };
    expenses = [row];
    const first = renderAt("/fleet/expenses");
    const table = await screen.findByRole("table");
    await waitFor(() => expect(table.textContent).toContain("F-1"));
    expect(within(table).queryByRole("columnheader", { name: "Tutar" })).toBeNull();
    first.unmount();
    expenses = [{ ...row, money: { amount: "100.00", currency: "TRY" }, tlAmount: 100 }];
    useAuthStore.setState({
      me: { ...useAuthStore.getState().me!, permissions: ["FLEET_VIEW", "FINANCIAL_VIEW"] },
    });
    renderAt("/fleet/expenses");
    const second = await screen.findByRole("table");
    await waitFor(() =>
      expect(within(second).getByRole("columnheader", { name: "Tutar" })).toBeTruthy(),
    );
  });

  it("iki gruplu gider menüsü, zimmetli ekipman alımı ve Zimmet rozeti çalışır", async () => {
    expenses = [
      {
        id: "x3",
        vehicleId: "v1",
        kind: "EQUIPMENT",
        expenseDate: "2026-12-15",
        odometerKm: null,
        description: "6 kg KKT Yangın söndürücü",
        money: { amount: "1250.00", currency: "TRY" },
        tlAmount: 1250,
        branchId: "b1",
        paidBy: "DRIVER",
        driverId: "d1",
        receiptNo: "YS-01",
        fleetAssetId: "asset-1",
        fleetAssetAssignmentId: "assign-1",
      },
    ];
    renderAt("/fleet/expenses");
    const table = await screen.findByRole("table");
    await waitFor(() => expect(table.textContent).toContain("Demirbaş / Ekipman"));
    expect(within(table).getByText("Zimmet")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Gider ekle" }));
    const menu = await screen.findByRole("menu", { name: "Gider türü seçin" });
    expect(within(menu).getByText("Operasyon & bakım giderleri")).toBeTruthy();
    expect(within(menu).getByText("Demirbaş / ekipman (zimmetli alım)")).toBeTruthy();
    for (const kind of ["Yedek parça", "Muayene / Vize", "Sarf malzeme", "Demirbaş / Ekipman"]) {
      expect(within(menu).getByRole("menuitem", { name: kind })).toBeTruthy();
    }

    fireEvent.click(within(menu).getByRole("menuitem", { name: /Yangın tüpü/ }));
    const dialog = await screen.findByRole("dialog");
    const checkbox = within(dialog).getByLabelText(
      "Araca zimmet / demirbaş olarak ekle",
    ) as HTMLInputElement;
    expect(checkbox.checked).toBe(true);
    expect(
      (within(dialog).getByLabelText("Ekipman / demirbaş adı") as HTMLInputElement).value,
    ).toBe("Yangın tüpü");
    const warning = await within(dialog).findByTestId("mukerrer-zimmet-uyari");
    expect(warning.textContent).toContain("Yangın tüpü");
    expect(warning.textContent).toContain("Ali Veli");
  });
});
