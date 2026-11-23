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
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { CostsSection } from "./FinanceSections";
import { Shipment, TripCost } from "./types";

function cost(id: string, status: TripCost["status"], extra: Partial<TripCost> = {}): TripCost {
  return {
    id,
    kind: "FUEL",
    accountId: "a1",
    accountName: id === "c1" ? "Petrol A" : "Petrol B",
    vehicleExpenseId: null,
    money: { amount: "100", currency: "TRY" },
    tlAmount: 100,
    description: null,
    postedAt: null,
    status,
    vatAmount: "0",
    withholdingAmount: "0",
    deductionAmount: "0",
    payableAmount: "100",
    documentNo: null,
    documentType: null,
    costDate: "2026-11-10",
    ...extra,
  };
}

let costs: TripCost[] = [];

function respond(path: string): unknown {
  if (path.endsWith("/costs")) return costs;
  if (path.endsWith("/profit")) return null;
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

function renderCosts() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <CostsSection shipment={SHIPMENT} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  costs = [cost("c1", "OPEN"), cost("c2", "POSTED", { postedAt: "2026-11-11T08:00:00Z" })];
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "SHIPMENT_INVOICE"]);
});
afterEach(cleanup);

// Tam koşuda (yük altında) ilk çizim 1 sn'yi aşabiliyor.
configure({ asyncUtilTimeout: 5000 });

describe("sefer gideri onay / ters kayıt (D-22)", { timeout: 30_000 }, () => {
  it("OPEN satırda Onayla ve Reddet, POSTED satırda Ters kayıt görünür; ad ayrışıktır", async () => {
    renderCosts();
    expect(await screen.findByRole("button", { name: /Petrol A onayla/ })).toBeTruthy();
    expect(screen.getByRole("button", { name: /Petrol A reddet/ })).toBeTruthy();
    expect(screen.getByRole("button", { name: /Petrol B için ters kayıt/ })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Petrol B onayla/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /Petrol A için ters kayıt/ })).toBeNull();
  });

  it("onay diyaloğu tarih + vade ile /approve çağırır", async () => {
    renderCosts();
    fireEvent.click(await screen.findByRole("button", { name: /Petrol A onayla/ }));
    const dialog = await screen.findByRole("dialog", { name: "Gideri onayla" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/shipment/costs/c1/approve");
    expect(post?.body).toMatchObject({
      date: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      dueDate: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
    });
  });

  it("vade onay tarihinden önceyse gönderilmez ve hata gösterilir", async () => {
    renderCosts();
    fireEvent.click(await screen.findByRole("button", { name: /Petrol A onayla/ }));
    const dialog = await screen.findByRole("dialog", { name: "Gideri onayla" });
    fireEvent.change(within(dialog).getByLabelText(/^Vade/), { target: { value: "01.01.2020" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    expect(await screen.findByText("Vade, onay tarihinden önce olamaz")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("POSTED satırda ters kayıt: gerekçe zorunlu, /reverse tarih + gerekçe gönderir", async () => {
    renderCosts();
    fireEvent.click(await screen.findByRole("button", { name: /Petrol B için ters kayıt/ }));
    const dialog = await screen.findByRole("dialog", { name: "Ters kayıt" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Ters kayıt oluştur" }));
    await waitFor(() =>
      expect(within(dialog).getAllByText("Bu alan zorunlu.").length).toBeGreaterThan(0),
    );
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText(/Gerekçe/), {
      target: { value: "Yanlış fatura" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Ters kayıt oluştur" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/shipment/costs/c2/reverse");
    expect(post?.body).toMatchObject({ reason: "Yanlış fatura" });
  });

  it("OPEN satırı reddetme aynı uca gerekçeyle gider", async () => {
    renderCosts();
    fireEvent.click(await screen.findByRole("button", { name: /Petrol A reddet/ }));
    const dialog = await screen.findByRole("dialog", { name: "Gideri reddet" });
    fireEvent.change(within(dialog).getByLabelText(/Gerekçe/), { target: { value: "Hatalı" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Reddet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")?.path).toBe("/shipment/costs/c1/reverse");
  });

  it("SHIPMENT_INVOICE yoksa düğmeler görünmez", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
    renderCosts();
    await screen.findByText("Petrol A");
    expect(screen.queryByRole("button", { name: /onayla|reddet|ters kayıt/i })).toBeNull();
  });
});
