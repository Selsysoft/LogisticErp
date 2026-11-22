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
let invoices: unknown[] = [];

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
import { InvoiceSection } from "./FinanceSections";
import type { Shipment } from "./types";

const money = (amount: string) => ({ amount, currency: "TRY" });
const invoice = (id: string, kind: string, status: string) => ({
  id,
  number: `NF-${id}`,
  invoiceDate: "2026-11-20",
  dueDate: "2026-12-20",
  net: money("500"),
  vat: money("100"),
  withholding: money("0"),
  total: money("600"),
  status,
  kind,
});

function respond(call: Call): unknown {
  if (call.path.endsWith("/invoices")) return invoices;
  if (call.path === "/shipment/options") {
    return {
      customers: [],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [{ id: "kdv20", label: "%20" }],
      acceptedQuoteLines: [],
    };
  }
  if (call.path.includes("/lines")) return [];
  return {};
}

const SHIPMENT = {
  id: "s1",
  status: "CANCELLED",
  total: money("1000"),
} as unknown as Shipment;

function renderSection() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <QueryClientProvider client={client}>
      <InvoiceSection shipment={SHIPMENT} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  invoices = [];
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_INVOICE"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("InvoiceSection — iptal edilmiş sefer (P4b-F4, K-2)", { timeout: 30_000 }, () => {
  it("geçerli fatura yoksa 'İptal bedeli faturası kes'; kesim cancellation-fee ucuna gider", async () => {
    invoices = [invoice("1", "CANCELLATION_FEE", "CANCELLED")];
    renderSection();
    const issue = await screen.findByRole("button", { name: "İptal bedeli faturası kes" });
    expect(screen.queryByRole("button", { name: "İptal bedeli faturasını iptal et" })).toBeNull();
    // Geçmiş: iptal edilen fatura listelenir.
    expect(screen.getByRole("table").textContent).toContain("İptal edildi");

    fireEvent.click(issue);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Net tutar \(TRY\)/), {
      target: { value: "250" },
    });
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /KDV oranı/ }));
    fireEvent.click(screen.getByRole("option", { name: "%20" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "POST")?.path).toBe(
        "/shipment/shipments/s1/cancellation-fee",
      ),
    );
    expect(calls.find((c) => c.method === "POST")?.body).toMatchObject({
      net: "250",
      taxRateId: "kdv20",
    });
  });

  it("geçerli iptal bedeli faturası varsa yalnız 'iptal et' görünür ve /invoices/{id}/cancel'a gider", async () => {
    invoices = [invoice("2", "CANCELLATION_FEE", "ISSUED")];
    renderSection();
    const cancel = await screen.findByRole("button", { name: "İptal bedeli faturasını iptal et" });
    expect(screen.queryByRole("button", { name: "İptal bedeli faturası kes" })).toBeNull();
    fireEvent.click(cancel);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "POST")?.path).toBe("/shipment/invoices/2/cancel"),
    );
  });

  it("mali görme izni yoksa tutar sütunları ve PDF düğmesi çizilmez (sunucu null döner)", async () => {
    invoices = [
      {
        ...invoice("3", "FREIGHT", "ISSUED"),
        net: null,
        vat: null,
        withholding: null,
        total: null,
      },
    ];
    renderSection();
    const table = await screen.findByRole("table");
    expect(table.textContent).toContain("NF-3");
    expect(within(table).queryByRole("columnheader", { name: "Net" })).toBeNull();
    expect(screen.queryByRole("button", { name: /PDF/ })).toBeNull();
  });

  it("mali görme izniyle tutar sütunları ve PDF düğmesi görünür", async () => {
    const me = useAuthStore.getState().me!;
    useAuthStore.setState({ me: { ...me, permissions: [...me.permissions, "FINANCIAL_VIEW"] } });
    invoices = [invoice("4", "FREIGHT", "ISSUED")];
    renderSection();
    const table = await screen.findByRole("table");
    expect(within(table).getByRole("columnheader", { name: "Net" })).toBeTruthy();
    expect(screen.getByRole("button", { name: /PDF/ })).toBeTruthy();
  });

  it("izin yoksa iptal bedeli düğmeleri görünmez", async () => {
    const me = useAuthStore.getState().me!;
    useAuthStore.setState({ me: { ...me, permissions: ["SHIPMENT_VIEW"] } });
    renderSection();
    await screen.findByText(/Sefer iptal edildi/);
    expect(screen.queryByRole("button", { name: /İptal bedeli/ })).toBeNull();
  });
});
