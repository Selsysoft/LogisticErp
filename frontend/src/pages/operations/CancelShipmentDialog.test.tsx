// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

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
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import {
  buildCancelBody,
  cancellationLoss,
  cancelModeOf,
  CancelShipmentDialog,
  CancelTarget,
  FeeInput,
} from "./CancelShipmentDialog";
import { NextStep, TripCost } from "./types";

const cost = (patch: Partial<TripCost>): TripCost => ({
  id: "c",
  kind: "FUEL",
  accountId: "sup",
  accountName: "Tedarikçi",
  vehicleExpenseId: null,
  money: { amount: "1000", currency: "TRY" },
  tlAmount: 1000,
  description: null,
  postedAt: null,
  status: "OPEN",
  vatAmount: "0",
  withholdingAmount: "0",
  deductionAmount: "0",
  payableAmount: "1000",
  documentNo: null,
  documentType: null,
  costDate: null,
  ...patch,
});

const FUEL = cost({ id: "c1", kind: "FUEL", accountName: "Akaryakıt AŞ" });
const TOLL = cost({
  id: "c2",
  kind: "TOLL",
  accountName: "Otoyol AŞ",
  money: { amount: "100", currency: "EUR" },
  tlAmount: 3500,
});
const POSTED = cost({
  id: "c3",
  kind: "SUBCONTRACTOR",
  accountName: "Taşeron AŞ",
  status: "POSTED",
  postedAt: "2026-11-19T10:00:00Z",
  tlAmount: 2000,
});
const REVERSED = cost({ id: "c4", status: "REVERSED", tlAmount: 9999 });
const COSTS = [FUEL, TOLL, POSTED, REVERSED];

const NO_FEE: FeeInput = { enabled: false, net: "", taxRateId: "", date: "", dueDate: "" };

const step = (patch: Partial<NextStep>): NextStep => ({
  target: "CANCELLED",
  action: "STATUS",
  primary: false,
  allowed: true,
  reasonCode: null,
  reason: null,
  ...patch,
});

function respond(path: string): unknown {
  if (path === "/shipment/shipments/s1/costs") {
    return COSTS;
  }
  if (path === "/shipment/options") {
    return {
      customers: [],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [{ id: "kdv20", label: "%20" }],
      acceptedQuoteLines: [],
    };
  }
  throw new Error(`yanıt yok ${path}`);
}

const TARGET: CancelTarget = {
  id: "s1",
  number: "SF-1",
  status: "IN_TRANSIT",
  nextSteps: [step({ allowed: false }), step({ action: "CANCEL_WITH_COSTS" })],
  net: { currency: "TRY" },
};

function renderDialog(mode: "costs" | "status") {
  const onClose = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <CancelShipmentDialog shipment={TARGET} mode={mode} onClose={onClose} />
    </QueryClientProvider>,
  );
  return onClose;
}

beforeEach(() => {
  calls.length = 0;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "SHIPMENT_INVOICE"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("İptal akışı seçimi", () => {
  it("fatura yetkisiyle giderli iptal, yoksa izinli durum iptali, ikisi de yoksa null", () => {
    const steps = [step({}), step({ action: "CANCEL_WITH_COSTS" })];
    expect(cancelModeOf(steps, true, true)).toBe("costs");
    expect(cancelModeOf(steps, true, false)).toBe("status");
    const onRoad = [step({ allowed: false }), step({ action: "CANCEL_WITH_COSTS" })];
    expect(cancelModeOf(onRoad, true, false)).toBeNull();
    expect(cancelModeOf(onRoad, false, true)).toBe("costs");
    expect(cancelModeOf([step({})], false, true)).toBeNull();
  });
});

describe("Zarar özeti ve gönderim gövdesi", () => {
  it("değişmeyen + onaylanan (düzeltilmiş, kurla orantılı) gider − TL iptal bedeli", () => {
    const decisions = { c2: { approved: true, amount: "50" } };
    // 1000 (yakıt) + 3500 × 50/100 (geçiş) + 2000 (işlenmiş); ters kayıt sayılmaz.
    expect(cancellationLoss(COSTS, decisions, NO_FEE, "TRY")).toEqual({
      loss: 4750,
      feeExcluded: false,
    });
    const fee = { ...NO_FEE, enabled: true, net: "1.250,50" };
    expect(cancellationLoss(COSTS, decisions, fee, "TRY").loss).toBe(3499.5);
    const rejected = { c1: { approved: false, amount: "1000" } };
    expect(cancellationLoss(COSTS, rejected, NO_FEE, "TRY").loss).toBe(5500);
    // Döviz iptal bedeli fatura günü kuruyla düşülür; özete katılmaz.
    expect(cancellationLoss(COSTS, {}, fee, "EUR")).toEqual({ loss: 6500, feeExcluded: true });
  });

  it("değişmeyen tutar gönderilmez, reddedilen ayrı listede, iptal bedeli sayıya çevrilir", () => {
    const body = buildCancelBody({
      reason: "  Müşteri vazgeçti ",
      date: "2026-11-20",
      dueDate: "2026-12-20",
      costs: COSTS,
      decisions: {
        c1: { approved: true, amount: "1000" },
        c2: { approved: false, amount: "100" },
      },
      fee: {
        enabled: true,
        net: "500",
        taxRateId: "kdv20",
        date: "2026-11-20",
        dueDate: "2026-11-30",
      },
    });
    expect(body).toEqual({
      reason: "Müşteri vazgeçti",
      date: "2026-11-20",
      dueDate: "2026-12-20",
      approvedCosts: [{ costId: "c1" }],
      discardedCostIds: ["c2"],
      fee: { net: 500, taxRateId: "kdv20", date: "2026-11-20", dueDate: "2026-11-30" },
    });
  });
});

describe("İptal diyaloğu", { timeout: 30_000 }, () => {
  it("açık giderleri onaylatır, tutarı düzeltir, iptal bedeliyle cancel-with-costs gönderir", async () => {
    const onClose = renderDialog("costs");
    const dialog = await screen.findByRole("dialog", { name: "SF-1 · Seferi iptal et" });
    const open = await within(dialog).findByRole("table", { name: "Onay bekleyen açık giderler" });
    expect(within(open).getByText("Yakıt · Akaryakıt AŞ")).toBeTruthy();
    const locked = within(dialog).getByRole("table", {
      name: "Değişmeyen giderler (zarara sayılır)",
    });
    expect(within(locked).getByText("Taşeron · Taşeron AŞ")).toBeTruthy();
    expect(within(locked).getByText("Cariye işlendi")).toBeTruthy();
    // Başlangıç: 1000 + 3500 + 2000.
    expect(within(dialog).getByRole("status").textContent).toContain("6.500,00 TL zarar");

    fireEvent.change(within(dialog).getByLabelText("Geçiş · Otoyol AŞ gerçekleşen net tutar"), {
      target: { value: "40" },
    });
    fireEvent.click(within(dialog).getByLabelText("Yakıt · Akaryakıt AŞ giderini onayla"));
    expect(within(dialog).getByText("Onaylanmadı: gider iptal edilecek.")).toBeTruthy();
    // 3500 × 40/100 + 2000.
    expect(within(dialog).getByRole("status").textContent).toContain("3.400,00 TL zarar");

    fireEvent.click(within(dialog).getByLabelText("Müşteriye iptal bedeli faturası kes"));
    fireEvent.change(within(dialog).getByLabelText(/İptal bedeli net \(TRY\)/), {
      target: { value: "400" },
    });
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /KDV oranı/ }));
    fireEvent.click(await screen.findByRole("option", { name: "%20" }));
    expect(within(dialog).getByRole("status").textContent).toContain("3.000,00 TL zarar");

    // Neden boşken gönderilmez.
    fireEvent.click(within(dialog).getByRole("button", { name: "Seferi iptal et" }));
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText(/^İptal nedeni/), {
      target: { value: "Müşteri vazgeçti" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Seferi iptal et" }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/shipment/shipments/s1/cancel-with-costs");
    expect(post.body).toMatchObject({
      reason: "Müşteri vazgeçti",
      approvedCosts: [{ costId: "c2", amount: 40 }],
      discardedCostIds: ["c1"],
      fee: { net: 400, taxRateId: "kdv20" },
    });
  });

  it("geçersiz düzeltilmiş tutarda gönderim yapılmaz", async () => {
    renderDialog("costs");
    const dialog = await screen.findByRole("dialog");
    await within(dialog).findByRole("table", { name: "Onay bekleyen açık giderler" });
    fireEvent.change(within(dialog).getByLabelText(/^İptal nedeni/), { target: { value: "x" } });
    fireEvent.change(within(dialog).getByLabelText("Yakıt · Akaryakıt AŞ gerçekleşen net tutar"), {
      target: { value: "0" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Seferi iptal et" }));
    expect(await within(dialog).findByText("Sıfırdan büyük geçerli bir tutar girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("durum akışı yalnız nedenle durum ucunu çağırır, gider okunmaz", async () => {
    const onClose = renderDialog("status");
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByText("Onay bekleyen açık giderler")).toBeNull();
    fireEvent.change(within(dialog).getByLabelText(/^İptal nedeni/), {
      target: { value: "Vazgeçildi" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Seferi iptal et" }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(calls).toContainEqual({
      method: "POST",
      path: "/shipment/shipments/s1/status",
      body: { status: "CANCELLED", message: "Vazgeçildi" },
    });
    expect(calls.some((c) => c.path.endsWith("/costs"))).toBe(false);
  });
});
