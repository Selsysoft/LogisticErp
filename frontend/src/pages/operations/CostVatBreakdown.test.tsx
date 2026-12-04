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
      return { id: "new" };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { CostsSection } from "./FinanceSections";
import { Profit, Shipment } from "./types";

const PROFIT: Profit = {
  shipmentId: "s1",
  number: "S-1",
  accountName: "Müşteri",
  status: "DELIVERED",
  revenueTl: 2000,
  costTl: 1300,
  marginTl: 700,
  marginPercent: 35,
  invoiced: false,
  cancellationLoss: false,
  costBreakdown: [
    { kind: "FUEL", costTl: 1000 },
    { kind: "COMMISSION", costTl: 300 },
  ],
};

function respond(path: string): unknown {
  if (path.endsWith("/costs")) return [];
  if (path.endsWith("/profit")) return PROFIT;
  if (path === "/shipment/options")
    return {
      customers: [],
      carriers: [],
      costAccounts: [{ id: "a1", label: "Tedarikçi" }],
      tariffs: [],
      taxRates: [],
      acceptedQuoteLines: [],
    };
  if (path === "/finance/currencies") return [{ code: "TRY", name: "Türk lirası" }];
  return null;
}

const SHIPMENT = {
  id: "s1",
  status: "DELIVERED",
  legs: [
    { id: "l1", sequenceNo: 1, origin: "İstanbul", destination: "Ankara", driverName: "Ali" },
    { id: "l2", sequenceNo: 2, origin: "Ankara", destination: "Sivas", driverName: "Veli" },
  ],
} as unknown as Shipment;

function renderCosts() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <CostsSection shipment={SHIPMENT} />
    </QueryClientProvider>,
  );
}

function chooseOption(label: RegExp, option: string) {
  fireEvent.mouseDown(screen.getByRole("combobox", { name: label }));
  fireEvent.click(within(screen.getByRole("listbox")).getByRole("option", { name: option }));
}

beforeEach(() => {
  calls.length = 0;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FINANCIAL_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});
afterEach(cleanup);
configure({ asyncUtilTimeout: 5000 });

describe("sefer gideri net + KDV ve gider türü kırılımı (P9-B3)", { timeout: 30_000 }, () => {
  it("kâr kartı gider türü kırılımını gösterir", async () => {
    renderCosts();
    const list = await screen.findByRole("list", { name: "Gider kırılımı" });
    expect(within(list).getByText(/Yakıt/)).toBeTruthy();
    expect(within(list).getByText(/Aracı komisyonu/)).toBeTruthy();
  });

  it("gider ekleme net + KDV oranı ve harcırahta cari/etap gönderir", async () => {
    renderCosts();
    fireEvent.click(await screen.findByRole("button", { name: "Gider ekle" }));
    await screen.findByRole("combobox", { name: /Gider türü/ });
    // DA-22: yakıt sefer gideri olarak eklenmez (araç yakıt kaydı tek kaynak).
    fireEvent.mouseDown(screen.getByRole("combobox", { name: /Gider türü/ }));
    expect(within(screen.getByRole("listbox")).queryByRole("option", { name: "Yakıt" })).toBeNull();
    fireEvent.click(
      within(screen.getByRole("listbox")).getByRole("option", { name: "Aracı komisyonu" }),
    );
    fireEvent.change(screen.getByLabelText(/Net tutar/), { target: { value: "300" } });
    fireEvent.change(screen.getByLabelText(/KDV oranı/), { target: { value: "20" } });
    expect(await screen.findByText(/360,00/)).toBeTruthy();
    chooseOption(/Etap/, "2. Ankara → Sivas · Veli");
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/shipment/shipments/s1/costs");
    expect(post?.body).toMatchObject({
      kind: "COMMISSION",
      accountId: null,
      legId: "l2",
      vatRate: "20",
      money: { amount: "300", currency: "TRY" },
    });
  });
});
