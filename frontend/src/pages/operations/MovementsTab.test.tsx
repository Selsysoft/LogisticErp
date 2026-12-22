// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown; headers?: Record<string, string> };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
    apiRequest: async (
      method: string,
      path: string,
      body?: unknown,
      headers?: Record<string, string>,
    ) => {
      calls.push({ method, path, body, headers });
      return {};
    },
  };
});

import { useAuthStore } from "../../auth/authStore";
import "../../i18n";
import { MovementsTab } from "./MovementsTab";
import { movementsPath, pairRows, ShipmentMovement } from "./movementsApi";
import { Shipment } from "./types";

function movement(partial: Partial<ShipmentMovement>): ShipmentMovement {
  return {
    id: "m",
    type: "COLLECTION",
    subtype: null,
    date: "2026-11-10",
    accountId: "a1",
    accountName: "Müşteri AŞ",
    description: null,
    amount: 100,
    currency: "TRY",
    tlAmount: 100,
    effect: "NONE",
    status: null,
    reversal: false,
    pairId: null,
    source: null,
    sourceId: null,
    ...partial,
  };
}

const ITEMS = [
  movement({
    id: "m1",
    type: "FREIGHT_INVOICE",
    description: "Nakliye faturası",
    amount: 1200,
    tlAmount: 1200,
    effect: "REVENUE",
  }),
  movement({
    id: "m2",
    type: "TRIP_COST",
    description: "Yakıt gideri",
    pairId: "p1",
    amount: 300,
    tlAmount: 300,
    effect: "COST",
  }),
  movement({ id: "m3", type: "COLLECTION", description: "Tahsilat", amount: 500, tlAmount: 500 }),
  movement({
    id: "m4",
    type: "TRIP_COST",
    description: "Yakıt gideri ters",
    pairId: "p1",
    reversal: true,
    amount: -300,
    tlAmount: -300,
    effect: "COST",
  }),
];

let items = ITEMS;

function respond(path: string): unknown {
  if (path.startsWith("/finance/funds")) {
    return [
      { id: "f1", name: "Ana Kasa", currency: "TRY", kind: "CASH", companyId: "c1" },
      { id: "f2", name: "Banka", currency: "EUR", kind: "BANK", companyId: "c1" },
    ];
  }
  if (path.startsWith("/shipment/shipments/s1/movements")) {
    const types = new URL(path, "http://x").searchParams.getAll("types");
    const shown = types.length ? items.filter((i) => types.includes(i.type)) : items;
    return {
      items: shown,
      typeCounts: [
        { type: "FREIGHT_INVOICE", count: 1 },
        { type: "TRIP_COST", count: 2 },
        { type: "COLLECTION", count: 1 },
      ],
      revenueTl: 1200,
      costTl: 0,
      marginTl: 1200,
    };
  }
  throw new Error(`beklenmeyen ${path}`);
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

const SHIPMENT = { id: "s1", status: "DELIVERED" } as unknown as Shipment;

function renderTab() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MovementsTab shipment={SHIPMENT} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  items = ITEMS;
  login(["SHIPMENT_VIEW", "FINANCE_PAYMENT_CREATE"]);
});
afterEach(cleanup);

describe("movementsApi", () => {
  it("ters kayıt çiftini yan yana dizer, çifti olmayanın yerini korur", () => {
    expect(pairRows(ITEMS).map((m) => m.id)).toEqual(["m1", "m2", "m4", "m3"]);
  });

  it("yol: tekrar eden types ve kırpılmış q", () => {
    expect(movementsPath("s1", [], " ")).toBe("/shipment/shipments/s1/movements");
    expect(movementsPath("s1", ["COLLECTION", "PAYMENT"], " yakıt ")).toBe(
      "/shipment/shipments/s1/movements?types=COLLECTION&types=PAYMENT&q=yak%C4%B1t",
    );
  });
});

describe("MovementsTab", () => {
  it("tek listede hareketleri, eşli rozetleri ve toplamı gösterir", async () => {
    renderTab();
    expect(await screen.findByText("Yakıt gideri ters")).toBeTruthy();
    expect(screen.getByText("Yakıt gideri ters")).toBeTruthy();
    expect(screen.getAllByText("İptal").length).toBe(1);
    expect(screen.getAllByText("Eşli kayıt").length).toBe(1);
    expect(screen.getByText(/Gelir: /)).toBeTruthy();
    const rows = screen.getAllByRole("row").slice(1);
    expect(within(rows[1]).getByText("Yakıt gideri")).toBeTruthy();
    expect(within(rows[2]).getByText("Yakıt gideri ters")).toBeTruthy();
  });

  it("tür süzgeci ve arama sunucuya parametre olarak gider", async () => {
    renderTab();
    await screen.findByText("Yakıt gideri ters");
    fireEvent.click(screen.getByRole("button", { name: /Tahsilat \(1\)/ }));
    await waitFor(() => expect(calls.some((c) => c.path.includes("types=COLLECTION"))).toBe(true));
    fireEvent.change(screen.getByLabelText("Hareketlerde ara"), { target: { value: "yakıt" } });
    await waitFor(() => expect(calls.some((c) => c.path.includes("q=yak"))).toBe(true));
  });

  it("süzgece uyan hareket yoksa boş durum gösterir", async () => {
    items = [];
    renderTab();
    expect(await screen.findByText("Bu sefere ait hareket yok.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Hareketlerde ara"), { target: { value: "x" } });
    expect(await screen.findByText("Süzgece uyan hareket yok.")).toBeTruthy();
  });

  it("tahsilat ekle: fon, tarih, tutar, açıklama ile POST eder ve Idempotency-Key taşır", async () => {
    renderTab();
    await screen.findByText("Yakıt gideri ters");
    fireEvent.click(screen.getByRole("button", { name: "Tahsilat ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Kasa/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Ana Kasa (TRY)" }));
    fireEvent.change(within(dialog).getByLabelText(/Tutar/), { target: { value: "250,50" } });
    fireEvent.change(within(dialog).getByLabelText("Açıklama"), { target: { value: "Peşin" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Tahsilatı kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/shipment/shipments/s1/collections");
    expect(post?.body).toMatchObject({
      method: "CASH",
      fundAccountId: "f1",
      money: { amount: "250.50", currency: "TRY" },
      description: "Peşin",
    });
    expect(post?.headers?.["Idempotency-Key"]).toBeTruthy();
  });

  it("FINANCE_PAYMENT_CREATE yoksa tahsilat düğmesi görünmez", async () => {
    login(["SHIPMENT_VIEW"]);
    renderTab();
    await screen.findByText("Yakıt gideri ters");
    expect(screen.queryByRole("button", { name: "Tahsilat ekle" })).toBeNull();
  });

  it("çekmece kompakt görünümünde durumu Türkçeleştirir, TL/USD ve kuru tek ekrana sığdırır", async () => {
    items = [
      movement({
        id: "m10",
        type: "TRIP_COST",
        accountName: null,
        description: null,
        status: "OPEN",
        amount: 63000,
        currency: "RUB",
        tlAmount: 38487.96,
        usdAmount: 763.97,
        usdRate: 50.3788,
        effect: "COST",
      }),
    ];
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <MovementsTab shipment={SHIPMENT} compact />
      </QueryClientProvider>,
    );
    expect(await screen.findByText("Açık")).toBeTruthy();
    expect(screen.getByText("63.000,00 RUB")).toBeTruthy();
    expect(screen.getByText("38.487,96 TL")).toBeTruthy();
    fireEvent.click(screen.getByText("USD görünümü"));
    expect(await screen.findByText("763,97 USD")).toBeTruthy();
    expect(screen.getByText("Kur: 50,3788")).toBeTruthy();
  });
});
