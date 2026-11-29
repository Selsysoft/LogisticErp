// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const duplicate = { on: false };

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/organization/branches")) {
        return {
          content: [
            { id: "b1", name: "Merkez", companyId: "co1", active: true },
            { id: "b2", name: "Başka şirket", companyId: "co2", active: true },
          ],
        };
      }
      throw new Error(`yanıt yok ${path}`);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      if (path.endsWith("/shipments")) {
        if (duplicate.on && !(body as { confirmDuplicate?: boolean }).confirmDuplicate) {
          throw new ApiError(409, {
            code: "DUPLICATE_TRIP_OTHER_BRANCH",
            message: "x",
            details: ["branch=Ankara Şubesi"],
          } as never);
        }
        return { quoteId: "q1", shipments: [{ id: "s9", number: "SF-9", quoteLineId: "ln2" }] };
      }
      if (path.endsWith("/email")) {
        return [
          { id: "d1", recipient: "a@b.co", status: "SENT" },
          { id: "d2", recipient: "c@d.co", status: "FAILED" },
        ];
      }
      return {};
    },
  };
});

import "../../i18n";
import { ApiError } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { parseRecipients, QuoteConvertAction, QuoteEmailAction } from "./QuoteActions";
import { Quote } from "./types";

const money = (amount: string) => ({ amount, currency: "TRY" });
const line = (id: string, origin: string, destination: string) => ({
  id,
  origin,
  destination,
  vehicleType: "TIR",
  weightTon: 20,
  pallets: 10,
  distanceKm: 450,
  description: null,
  net: 1000,
  vat: 200,
  withholding: 0,
  total: 1200,
  breakdown: { components: [] },
});

function quote(status: Quote["status"]): Quote {
  return {
    id: "q1",
    number: "TK-1",
    version: 2,
    accountId: "a1",
    opportunityId: null,
    tariffId: null,
    taxRateId: null,
    currency: "TRY",
    validUntil: "2026-12-31",
    status,
    net: money("2000"),
    vat: money("400"),
    withholding: money("0"),
    total: money("2400"),
    notes: null,
    companyId: "co1",
    lines: [line("ln1", "İstanbul", "Ankara"), line("ln2", "İzmir", "Bursa")],
  } as unknown as Quote;
}

function renderWith(node: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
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

beforeEach(() => {
  calls.length = 0;
  duplicate.on = false;
  login(["CRM_VIEW", "CRM_EDIT", "SHIPMENT_DISPATCH"]);
});

afterEach(cleanup);

describe("Tekliften sefer (DA-1 1.5)", { timeout: 30_000 }, () => {
  it("yalnız kabul edilmiş teklifte ve sevk izniyle görünür", () => {
    renderWith(<QuoteConvertAction quote={quote("SENT")} />);
    expect(screen.queryByRole("button", { name: "Sefere dönüştür" })).toBeNull();
    cleanup();
    login(["CRM_EDIT"]);
    renderWith(<QuoteConvertAction quote={quote("ACCEPTED")} />);
    expect(screen.queryByRole("button", { name: "Sefere dönüştür" })).toBeNull();
  });

  it("seçili satırlar ve iş yeri ile dönüştürür; açılan sefer çekmece bağlantısıyla listelenir", async () => {
    renderWith(<QuoteConvertAction quote={quote("ACCEPTED")} />);
    fireEvent.click(screen.getByRole("button", { name: "Sefere dönüştür" }));
    const dialog = await screen.findByRole("dialog");

    // İş yeri yalnız teklifin şirketinden.
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /İş yeri/ }));
    const listbox = await screen.findByRole("listbox");
    expect(within(listbox).queryByRole("option", { name: "Başka şirket" })).toBeNull();
    fireEvent.click(within(listbox).getByRole("option", { name: "Merkez" }));

    fireEvent.click(within(dialog).getByRole("checkbox", { name: /İstanbul → Ankara/ }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Sefere dönüştür" }));

    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/crm/quotes/q1/shipments");
    expect(post?.body).toMatchObject({ branchId: "b1", lineIds: ["ln2"] });
    const link = await screen.findByRole("link", { name: "SF-9" });
    expect(link.getAttribute("href")).toBe("/operations/shipments?sefer=s9&sekme=genel");
  });

  it("başka iş yerinde mükerrer sefer uyarısı onaylanınca confirmDuplicate ile yinelenir (P9-F3)", async () => {
    duplicate.on = true;
    renderWith(<QuoteConvertAction quote={quote("ACCEPTED")} />);
    fireEvent.click(screen.getByRole("button", { name: "Sefere dönüştür" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /İş yeri/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Merkez" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Sefere dönüştür" }));

    const warning = await screen.findByText(/Ankara Şubesi.*Yine de kaydetmek/);
    expect(warning).toBeTruthy();
    expect(calls.filter((c) => c.method === "POST")).toHaveLength(1);
    expect(
      (calls.find((c) => c.method === "POST")?.body as { confirmDuplicate: boolean })
        .confirmDuplicate,
    ).toBe(false);

    fireEvent.click(screen.getByRole("button", { name: "Yine de kaydet" }));
    expect(await screen.findByRole("link", { name: "SF-9" })).toBeTruthy();
    const posts = calls.filter((c) => c.method === "POST");
    expect(posts).toHaveLength(2);
    expect(posts[1].body).toMatchObject({ branchId: "b1", confirmDuplicate: true });
  });

  it("mükerrer uyarısında vazgeçilirse ikinci istek gitmez", async () => {
    duplicate.on = true;
    renderWith(<QuoteConvertAction quote={quote("ACCEPTED")} />);
    fireEvent.click(screen.getByRole("button", { name: "Sefere dönüştür" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /İş yeri/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Merkez" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Sefere dönüştür" }));
    await screen.findByText(/Ankara Şubesi/);
    const warningDialog = screen.getByRole("dialog", { name: "Mükerrer sefer uyarısı" });
    fireEvent.click(within(warningDialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByText(/Ankara Şubesi/)).toBeNull());
    expect(calls.filter((c) => c.method === "POST")).toHaveLength(1);
  });

  it("hiç satır seçilmezse gönderilmez", async () => {
    renderWith(<QuoteConvertAction quote={quote("ACCEPTED")} />);
    fireEvent.click(screen.getByRole("button", { name: "Sefere dönüştür" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /İş yeri/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Merkez" }));
    fireEvent.click(within(dialog).getByRole("checkbox", { name: /İstanbul → Ankara/ }));
    fireEvent.click(within(dialog).getByRole("checkbox", { name: /İzmir → Bursa/ }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Sefere dönüştür" }));
    expect(await within(dialog).findByText("En az bir satır seçin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });
});

describe("Teklif e-postası (DA-1 1.4)", { timeout: 30_000 }, () => {
  it("alıcıları ayrıştırır, gönderir ve başarısız alıcıyı bildirir", async () => {
    renderWith(<QuoteEmailAction quote={quote("DRAFT")} />);
    fireEvent.click(screen.getByRole("button", { name: "E-postayla gönder" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/gönderilmiş sayılır/)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/Alıcılar/), {
      target: { value: "a@b.co, c@d.co" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "E-postayla gönder" }));
    await waitFor(() => expect(calls.some((c) => c.path === "/crm/quotes/q1/email")).toBe(true));
    expect(calls.find((c) => c.path === "/crm/quotes/q1/email")?.body).toEqual({
      recipients: ["a@b.co", "c@d.co"],
      subject: null,
      message: null,
    });
    expect(await screen.findByText("1 alıcıya gönderildi, 1 gönderilemedi.")).toBeTruthy();
  });

  it("reddedilmiş teklifte eylem yok; geçersiz adres reddedilir", () => {
    renderWith(<QuoteEmailAction quote={quote("REJECTED")} />);
    expect(screen.queryByRole("button", { name: "E-postayla gönder" })).toBeNull();
    expect(parseRecipients("a@b.co; x")).toBeNull();
    expect(parseRecipients("")).toBeNull();
    expect(
      parseRecipients(Array.from({ length: 11 }, (_, i) => `u${i}@a.co`).join(",")),
    ).toBeNull();
    expect(parseRecipients(" a@b.co ;c@d.co ")).toEqual(["a@b.co", "c@d.co"]);
  });
});
