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
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let shipmentId: string | null = "sh1";
let existingShares: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return respond(path);
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { CostSharesDialog } from "./CostSharesDialog";

function respond(path: string): unknown {
  if (path.startsWith("/costs/shares")) {
    return {
      sourceType: "VEHICLE_EXPENSE",
      sourceId: "v1",
      companyId: "co",
      branchId: "b1",
      shipmentId,
      tripCostId: null,
      money: { amount: "1000.00", currency: "TRY" },
      tlAmount: "1000.00",
      invoiceMode: shipmentId ? "FREIGHT_INVOICE" : "REFLECTION_INVOICE",
      shares: existingShares,
    };
  }
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "c1", label: "Müşteri A" }],
      carriers: [{ id: "t1", label: "Taşeron T" }],
      costAccounts: [],
      tariffs: [],
      taxRates: [],
      acceptedQuoteLines: [],
    };
  }
  if (path.startsWith("/fleet/drivers")) {
    return {
      content: [{ id: "d1", code: "S1", fullName: "Ali Veli", accountId: "acc-d1" }],
      totalElements: 1,
    };
  }
  if (path === "/shipment/shipments/sh1/costs") {
    return [
      {
        id: "k1",
        kind: "SUBCONTRACTOR",
        accountId: "t1",
        accountName: "Taşeron T",
        money: { amount: "5000", currency: "TRY" },
        status: "OPEN",
        documentNo: "A-1",
        description: null,
      },
      {
        id: "k2",
        kind: "SUBCONTRACTOR",
        accountId: "t1",
        accountName: "Taşeron T",
        money: { amount: "3000", currency: "TRY" },
        status: "POSTED",
        documentNo: "A-2",
        description: null,
      },
    ];
  }
  return {};
}

function renderDialog() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const onClose = vi.fn();
  render(
    <QueryClientProvider client={client}>
      <CostSharesDialog sourceType="VEHICLE_EXPENSE" sourceId="v1" onClose={onClose} />
    </QueryClientProvider>,
  );
  return onClose;
}

const saveButton = () => screen.getByRole("button", { name: "Kaydet" });

function choose(label: string, option: string, scope: HTMLElement = document.body) {
  fireEvent.mouseDown(within(scope).getByRole("combobox", { name: label }));
  fireEvent.click(screen.getByRole("option", { name: option }));
}

beforeEach(() => {
  calls.length = 0;
  shipmentId = "sh1";
  existingShares = [];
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

describe("CostSharesDialog", { timeout: 30_000 }, () => {
  it("toplam masrafa eşit değilken Kaydet pasif; kalan göstergesi güncellenir", async () => {
    renderDialog();
    await screen.findByText(/Pay yok/);
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    const rows = screen.getAllByTestId("pay-satiri");
    fireEvent.click(within(rows[0]).getByRole("button", { name: "Yüzde" }));
    fireEvent.change(within(rows[0]).getByLabelText("Yüzde (%)"), { target: { value: "40" } });
    expect(screen.getByTestId("pay-kalan").textContent).toContain("Kalan 600,00 TRY");
    expect(saveButton()).toHaveProperty("disabled", true);

    // Kalan satırı (boş değer) farkı alır → toplam eşit, kayıt açılır.
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    expect(screen.getByTestId("pay-kalan").textContent).toContain("Kalan 0,00 TRY");
    expect(saveButton()).toHaveProperty("disabled", false);
  });

  it("taşeron payında kip sorusu cevaplanmadan Kaydet pasif; cevapla PUT gövdesi doğru", async () => {
    renderDialog();
    await screen.findByText(/Pay yok/);
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    const row = screen.getAllByTestId("pay-satiri")[0];
    choose("Taraf", "Taşeron", row);
    choose("Taşeron", "Taşeron T", row);
    expect(within(row).getByRole("radiogroup", { name: /Taşerona yansıtılan pay/ })).toBeTruthy();
    expect(saveButton()).toHaveProperty("disabled", true);

    fireEvent.click(within(row).getByLabelText("Taşeron bakiyesinden düş"));
    expect(saveButton()).toHaveProperty("disabled", true);
    choose("Düşülecek taşeron gideri", "Taşeron T · A-1 · 5.000,00 TRY", row);
    expect(saveButton()).toHaveProperty("disabled", false);

    fireEvent.click(saveButton());
    await waitFor(() => expect(calls.some((call) => call.method === "PUT")).toBe(true));
    const put = calls.find((call) => call.method === "PUT");
    expect(put?.path).toBe("/costs/shares");
    expect(put?.body).toMatchObject({
      sourceType: "VEHICLE_EXPENSE",
      sourceId: "v1",
      shares: [
        { party: "SUBCONTRACTOR", accountId: "t1", carrierMode: "DEDUCT", offsetCostId: "k1" },
      ],
    });
  });

  it("yalnız cariye yazılmamış (OPEN) taşeron gideri bakiyeden düşülebilir", async () => {
    renderDialog();
    await screen.findByText(/Pay yok/);
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    const row = screen.getAllByTestId("pay-satiri")[0];
    choose("Taraf", "Taşeron", row);
    choose("Taşeron", "Taşeron T", row);
    fireEvent.click(within(row).getByLabelText("Taşeron bakiyesinden düş"));
    fireEvent.mouseDown(within(row).getByRole("combobox", { name: "Düşülecek taşeron gideri" }));
    expect(screen.getByRole("option", { name: /A-1/ })).toBeTruthy();
    expect(screen.queryByRole("option", { name: /A-2/ })).toBeNull();
  });

  it("faturalanmış müşteri payı kilitli; yansıtma faturalı taşeron payı düzenlenebilir", async () => {
    const share = (id: string, party: string, accountId: string, amount: string) => ({
      id,
      sourceType: "VEHICLE_EXPENSE",
      sourceId: "v1",
      party,
      accountId,
      accountName: null,
      basis: "AMOUNT",
      percent: null,
      money: { amount, currency: "TRY" },
      tlAmount: amount,
      carrierMode: party === "SUBCONTRACTOR" ? "SEPARATE" : null,
      offsetCostId: null,
      status: "INVOICED",
      accountDocumentId: party === "SUBCONTRACTOR" ? "doc1" : null,
      shareDate: "2026-11-21",
    });
    existingShares = [
      share("s1", "CUSTOMER", "c1", "600"),
      share("s2", "SUBCONTRACTOR", "t1", "400"),
    ];
    renderDialog();
    const rows = await screen.findAllByTestId("pay-satiri");
    expect(rows).toHaveLength(2);
    expect(
      within(rows[0]).getByRole("combobox", { name: "Taraf" }).getAttribute("aria-disabled"),
    ).toBe("true");
    expect(
      within(rows[1]).getByRole("combobox", { name: "Taraf" }).getAttribute("aria-disabled"),
    ).toBeNull();
    expect(within(rows[1]).getByText(/yansıtma faturası iptal edilip yenisi kesilir/)).toBeTruthy();
  });

  it("sefersiz masrafta bakiyeden düşme seçilemez; ayrı satır seçilebilir", async () => {
    shipmentId = null;
    renderDialog();
    await screen.findByText(/yansıtma faturası kesilir/);
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    const row = screen.getAllByTestId("pay-satiri")[0];
    choose("Taraf", "Taşeron", row);
    expect(within(row).getByLabelText("Taşeron bakiyesinden düş")).toHaveProperty("disabled", true);
    expect(within(row).getByLabelText("Ayrı satır olarak göster")).toHaveProperty(
      "disabled",
      false,
    );
  });

  it("satırı kaldırma düğmesi ayrışık adlıdır", async () => {
    renderDialog();
    await screen.findByText(/Pay yok/);
    fireEvent.click(screen.getByRole("button", { name: "Pay ekle" }));
    fireEvent.click(screen.getByRole("button", { name: "1. payı kaldır" }));
    expect(screen.queryAllByTestId("pay-satiri")).toHaveLength(0);
    expect(saveButton()).toHaveProperty("disabled", false);
  });
  it("sefersiz masrafta kesilmiş yansıtma faturası pencereden iptal edilir", async () => {
    shipmentId = null;
    existingShares = [
      {
        id: "s1",
        sourceType: "VEHICLE_EXPENSE",
        sourceId: "v1",
        party: "CUSTOMER",
        accountId: "c1",
        accountName: "Müşteri A",
        basis: "PERCENT",
        percent: "100",
        money: { amount: "1000.00", currency: "TRY" },
        tlAmount: "1000.00",
        carrierMode: null,
        offsetCostId: null,
        status: "INVOICED",
        accountDocumentId: "doc1",
        shareDate: "2026-11-21",
      },
    ];
    renderDialog();
    fireEvent.click(
      await screen.findByRole("button", { name: "Yansıtma faturasını iptal et: Müşteri A" }),
    );
    const dialogs = await screen.findAllByRole("dialog");
    const confirm = dialogs[dialogs.length - 1];
    fireEvent.click(within(confirm).getByRole("button", { name: "Faturayı iptal et" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/costs/shares/s1/invoice/cancel"),
      ).toBe(true),
    );
  });
});
