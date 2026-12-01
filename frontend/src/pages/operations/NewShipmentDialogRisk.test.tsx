// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const risk = { summary: null as unknown, created: null as unknown };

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
      if (path === "/shipment/shipments") return risk.created;
      return { leg: null, warnings: [] };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { NewShipmentDialog } from "./NewShipmentDialog";

function respond(path: string): unknown {
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "a1", label: "Müşteri AŞ" }],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [],
      acceptedQuoteLines: [],
    };
  }
  if (path.startsWith("/organization/branches")) {
    return { content: [{ id: "b1", name: "Merkez", companyId: "co1", active: true }] };
  }
  if (path === "/finance/currencies") return [{ code: "TRY", name: "Türk lirası" }];
  if (path.startsWith("/finance/accounts/a1/risk")) return risk.summary;
  throw new Error(`yanıt yok ${path}`);
}

const summary = (extra: Record<string, unknown> = {}) => ({
  accountId: "a1",
  companyId: "co1",
  currency: "TRY",
  amount: null,
  limited: true,
  exceeded: true,
  rateMissing: false,
  missingCurrencies: [],
  checks: [
    {
      scope: "TOTAL",
      companyId: null,
      limit: 1000,
      currentBalance: 900,
      projected: 1400,
      excess: 400,
      exceeded: true,
    },
  ],
  approvalId: null,
  ...extra,
});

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

function renderDialog(onCreated = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <NewShipmentDialog onClose={() => undefined} onCreated={onCreated} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return onCreated;
}

async function pick(dialog: HTMLElement, label: RegExp, option: string) {
  fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: label }));
  fireEvent.click(await screen.findByRole("option", { name: option }));
}

async function fillRequired(dialog: HTMLElement) {
  await pick(dialog, /Müşteri/, "Müşteri AŞ");
  await pick(dialog, /İş yeri/, "Merkez");
  fireEvent.change(within(dialog).getByLabelText(/Çıkış/), { target: { value: "İstanbul" } });
  fireEvent.change(within(dialog).getByLabelText(/Varış/), { target: { value: "Ankara" } });
}

beforeEach(() => {
  calls.length = 0;
  risk.summary = summary();
  risk.created = { id: "s7", legs: [{ id: "l7" }], riskWarning: null };
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
});

afterEach(cleanup);

describe("Yeni sefer formunda risk limiti (K7)", { timeout: 30_000 }, () => {
  it("müşteri ve şirket seçilince aşım uyarısı görünür", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByTestId("risk-limit-notice")).toBeNull();
    await fillRequired(dialog);
    const notice = await within(dialog).findByTestId("risk-limit-notice");
    expect(notice.textContent).toContain("Risk limiti aşılıyor");
    expect(notice.textContent).toContain("yönetici onayına düşer");
    expect(calls.some((c) => c.path.startsWith("/finance/accounts/a1/risk?companyId=co1"))).toBe(
      true,
    );
  });

  it("limit tanımlı değilse hiçbir uyarı çizilmez", async () => {
    risk.summary = summary({ limited: false, exceeded: false, checks: [] });
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillRequired(dialog);
    await waitFor(() => expect(calls.some((c) => c.path.includes("/risk"))).toBe(true));
    expect(within(dialog).queryByTestId("risk-limit-notice")).toBeNull();
  });

  it("kayıt yanıtında riskWarning doluysa uyarı gösterilir, Tamam ile çekmece açılır", async () => {
    risk.summary = summary({ limited: false, exceeded: false, checks: [] });
    risk.created = { id: "s7", legs: [{ id: "l7" }], riskWarning: summary() };
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillRequired(dialog);
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    const notice = await within(dialog).findByTestId("risk-limit-notice");
    expect(notice.textContent).toContain("Risk limiti aşılıyor");
    expect(onCreated).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole("button", { name: "Tamam" }));
    expect(onCreated).toHaveBeenCalledWith("s7", "genel");
  });

  it("riskWarning yoksa doğrudan açılır", async () => {
    risk.summary = summary({ limited: false, exceeded: false, checks: [] });
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillRequired(dialog);
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalledWith("s7", "genel"));
  });
});
