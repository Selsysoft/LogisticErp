// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let extraRows: RebillCost[] = [];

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
      if (path.endsWith("/invoice/preview")) {
        return {
          shipmentId: "s1",
          currency: "TRY",
          lines: [
            {
              kind: "FREIGHT",
              description: "Navlun",
              net: { amount: "1000", currency: "TRY" },
              vat: { amount: "200", currency: "TRY" },
              total: { amount: "1200", currency: "TRY" },
            },
            {
              kind: "REBILL",
              description: "Köprü geçişi",
              tripCostId: "r1",
              net: { amount: "50", currency: "TRY" },
              vat: { amount: "10", currency: "TRY" },
              total: { amount: "60", currency: "TRY" },
            },
          ],
          net: { amount: "1050", currency: "TRY" },
          vat: { amount: "210", currency: "TRY" },
          withholding: { amount: "0", currency: "TRY" },
          total: { amount: "1260", currency: "TRY" },
        };
      }
      return {};
    },
  };
});

import i18n from "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { IssueInvoiceDialog } from "./InvoiceDialogs";
import { RebillablesPage, rebillListParams, useRebillFilters } from "./RebillablesPage";
import { issueInvoiceBody, rebillBody, rebillFields } from "./rebill";
import { RebillCost, Shipment } from "./types";
import { facetOption } from "../../components/filters/facetTestUtils";

const t = i18n.t.bind(i18n);

function row(id: string, extra: Partial<RebillCost> = {}): RebillCost {
  return {
    id,
    source: "TRIP_COST",
    shipmentId: "s1",
    shipmentNumber: "SF-1",
    shipmentStatus: "DELIVERED",
    accountId: "a1",
    accountName: "Müşteri AŞ",
    branchId: "b1",
    branchName: "Merkez",
    vehicleId: "v1",
    plate: "34AB01",
    kind: "TOLL",
    description: `Gider ${id}`,
    money: { amount: "100.00", currency: "TRY" },
    tlAmount: "100.00",
    paidOn: "2026-10-01",
    pendingDays: 50,
    invoiceable: true,
    ...extra,
  };
}

function respond(path: string): unknown {
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "a1", label: "Müşteri AŞ" }],
      taxRates: [{ id: "k20", label: "%20" }],
    };
  }
  if (path.startsWith("/shipment/rebill-costs/facets?")) {
    return [
      {
        field: "account",
        values: [{ value: "a1", label: "Müşteri AŞ", count: 2 }],
        truncated: false,
      },
      { field: "vehicle", values: [{ value: "v1", label: "34AB01", count: 2 }], truncated: false },
      { field: "branch", values: [{ value: "b1", label: "Merkez", count: 2 }], truncated: false },
    ];
  }
  if (path.startsWith("/shipment/rebill-costs/summary")) {
    return { count: 2, totals: [{ currency: "TRY", amount: "200.00" }], totalTl: "200.00" };
  }
  if (path.startsWith("/shipment/rebill-costs?shipmentId=")) {
    // Fatura adayları: başka müşteriye yansıtılacak gider bu faturaya eklenemez.
    return {
      content: [
        row("r1"),
        row("r2", { pendingDays: 3 }),
        row("r3", { accountId: "a2", accountName: "Başka AŞ", invoiceable: false }),
      ],
      page: 0,
      size: 100,
      totalElements: 3,
      totalPages: 1,
    };
  }
  if (path.startsWith("/shipment/rebill-costs?")) {
    return {
      content: [row("r1"), row("r2", { pendingDays: 3 }), ...extraRows],
      page: 0,
      size: 20,
      totalElements: 2 + extraRows.length,
      totalPages: 1,
    };
  }
  throw new Error(`yanıt yok ${path}`);
}

function wrap(node: React.ReactNode, entry = "/operations/rebill") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  extraRows = [];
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

describe("masraf sahibi alanı (P4-UI2b, 1.40)", () => {
  it("müşteri seçimi yalnız 'müşteriye yansıtılacak'ta listelenir; varsayılan 'bize ait'", () => {
    const [owner, account] = rebillFields(t, [{ id: "a1", label: "Müşteri AŞ" }]);
    expect(owner.defaultValue).toBe("OURS");
    expect(owner.required).toBe(true);
    expect(account.optionsFrom!({ rebill: "OURS" })).toEqual([]);
    expect(account.optionsFrom!({ rebill: "CUSTOMER" })).toEqual([
      { value: "a1", label: "Müşteri AŞ" },
    ]);
    const [optional] = rebillFields(t, [], { optional: true });
    expect(optional.required).toBe(false);
    expect(optional.defaultValue).toBe("");
  });

  it("gövde: boş sahip gönderilmez, müşteri yalnız CUSTOMER'da", () => {
    expect(rebillBody({ rebill: "", rebillAccountId: "" })).toEqual({});
    expect(rebillBody({ rebill: "OURS", rebillAccountId: "a1" })).toEqual({
      rebill: "OURS",
      rebillAccountId: null,
    });
    expect(rebillBody({ rebill: "CUSTOMER", rebillAccountId: "" })).toEqual({
      rebill: "CUSTOMER",
      rebillAccountId: null,
    });
    expect(rebillBody({ rebill: "CUSTOMER", rebillAccountId: "a1" })).toEqual({
      rebill: "CUSTOMER",
      rebillAccountId: "a1",
    });
  });
});

describe("faturaya kalem ekleme gövdesi (P4-UI2b, 1.40)", { timeout: 30_000 }, () => {
  it("ek kalem yoksa rebill alanları gönderilmez; varsa KDV oranıyla", () => {
    expect(issueInvoiceBody({ invoiceDate: "2026-11-21", dueDate: "2026-12-21" }, [])).toEqual({
      invoiceDate: "2026-11-21",
      dueDate: "2026-12-21",
      exchangeRate: null,
    });
    expect(
      issueInvoiceBody(
        {
          invoiceDate: "2026-11-21",
          dueDate: "2026-12-21",
          exchangeRate: "35.1",
          rebillTaxRateId: "",
        },
        ["r1"],
      ),
    ).toEqual({
      invoiceDate: "2026-11-21",
      dueDate: "2026-12-21",
      exchangeRate: "35.1",
      rebillCostIds: ["r1"],
      rebillTaxRateId: null,
    });
  });

  it("fatura diyaloğunda faturalanabilir adaylar seçili gelir; diğerleri pasif ve nedenli", async () => {
    const shipment = {
      id: "s1",
      total: { amount: "1200", currency: "TRY" },
    } as unknown as Shipment;
    const onSaved = vi.fn();
    wrap(<IssueInvoiceDialog shipment={shipment} onClose={() => {}} onSaved={onSaved} />);
    const group = await screen.findByTestId("fatura-ek-kalem");
    const boxes = within(group).getAllByRole("checkbox");
    expect(boxes.map((box) => (box as HTMLInputElement).checked)).toEqual([true, true, false]);
    expect((boxes[2] as HTMLInputElement).disabled).toBe(true);
    expect(within(group).getByText(t("operations.rebill.notInvoiceable"))).toBeTruthy();
    fireEvent.click(boxes[1]);
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    // P9-F2: önizleme kalemleri ve toplam görünür; henüz fatura kesilmemiştir.
    const preview = await screen.findByTestId("fatura-onizleme");
    expect(within(preview).getByText("Köprü geçişi")).toBeTruthy();
    expect(screen.getByTestId("onizleme-toplam").textContent).toContain("1.260,00 TRY");
    expect(onSaved).not.toHaveBeenCalled();
    expect(calls.filter((c) => c.method === "POST").map((c) => c.path)).toEqual([
      "/shipment/shipments/s1/invoice/preview",
    ]);
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    const post = calls.find((c) => c.method === "POST" && c.path.endsWith("/s1/invoice"))!;
    expect(post.path).toBe("/shipment/shipments/s1/invoice");
    expect(post.body).toMatchObject({ rebillCostIds: ["r1"], rebillTaxRateId: null });
    expect(calls.some((c) => c.path.startsWith("/shipment/rebill-costs?shipmentId=s1"))).toBe(true);
  });
});

describe("müşteriden tahsil edilecekler süzgeci (P4-UI2b)", { timeout: 30_000 }, () => {
  it("adresteki süzgeç ve arama uç parametrelerine çevrilir; sıralama beyaz listede", () => {
    const config = {
      cards: [
        { field: "account", urlKey: "musteri", apiParam: "accountId", label: "" },
        { field: "vehicle", urlKey: "plaka", apiParam: "vehicleId", label: "" },
        { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: "" },
      ],
      extra: [{ urlKey: "ara", apiParam: "search" }],
    };
    const params = rebillListParams(
      new URLSearchParams("musteri=a1&plaka=v1&ara=SF&sirala=hack,asc&sayfa=2"),
      config,
    );
    expect(params.getAll("accountId")).toEqual(["a1"]);
    expect(params.getAll("vehicleId")).toEqual(["v1"]);
    expect(params.get("search")).toBe("SF");
    expect(params.get("sort")).toBe("paidOn,asc");
    expect(params.get("page")).toBe("2");
    expect(useRebillFilters).toBeTypeOf("function");
  });

  it("liste süzgeçle istenir, bekleyen gün belirgin, kart tıklanınca adrese yazılır", async () => {
    wrap(<RebillablesPage />, "/operations/rebill?plaka=v1");
    expect(await screen.findByText("50 gün")).toBeTruthy();
    expect(screen.getByTestId("tahsil-ozet").textContent).toContain("2 gider");
    const list = calls.find((c) => c.path.startsWith("/shipment/rebill-costs?"))!;
    expect(list.path).toContain("vehicleId=v1");
    expect(list.path).toContain("sort=paidOn%2Casc");
    fireEvent.click(await facetOption(/Müşteri AŞ/));
    await waitFor(() =>
      expect(
        calls.some(
          (c) =>
            c.path.startsWith("/shipment/rebill-costs?") &&
            c.path.includes("accountId=a1") &&
            c.path.includes("vehicleId=v1"),
        ),
      ).toBe(true),
    );
  });
  it("sefersiz müşteri payına listeden yansıtma faturası kesilir", async () => {
    extraRows = [
      row("r9", {
        source: "VEHICLE_EXPENSE",
        shipmentId: null,
        shipmentNumber: null,
        shipmentStatus: null,
        pendingDays: 1,
        shareId: "sh9",
        invoiceMode: "REFLECTION_INVOICE",
      }),
    ];
    wrap(<RebillablesPage />);
    const issue = await screen.findByRole("button", { name: "Yansıtma faturası kes: Gider r9" });
    // Sefere bağlı satırda eylem yok (navlun faturasına eklenir).
    expect(screen.queryByRole("button", { name: "Yansıtma faturası kes: Gider r1" })).toBeNull();
    fireEvent.click(issue);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText("Belge no"), { target: { value: "YF-9" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Faturayı kes" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "POST" && c.path === "/costs/shares/sh9/invoice")).toBe(
        true,
      ),
    );
    const post = calls.find((c) => c.path === "/costs/shares/sh9/invoice");
    expect(post?.body).toMatchObject({ documentNo: "YF-9" });
    expect((post?.body as { date: string }).date).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it("faturası kesilmiş veya kapanmış sefere bağlı müşteri payına yansıtma faturası kesilir", async () => {
    extraRows = [
      row("r10", {
        source: "VEHICLE_EXPENSE",
        shipmentId: "s10",
        shipmentNumber: "SV-2026-000010",
        shipmentStatus: "CLOSED",
        pendingDays: 0,
        shareId: "sh10",
        invoiceMode: "REFLECTION_INVOICE",
        invoiceable: true,
      }),
    ];
    wrap(<RebillablesPage />);
    const issue = await screen.findByRole("button", { name: "Yansıtma faturası kes: Gider r10" });
    fireEvent.click(issue);
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByRole("button", { name: "Faturayı kes" })).toBeTruthy();
  });
});
