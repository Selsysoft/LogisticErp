// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let opportunities: unknown[] = [];
let contracts: unknown[] = [];
let tariffs: unknown[] = [];

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/crm/opportunities?")) return page(opportunities);
    if (path.startsWith("/crm/contracts?")) return page(contracts);
    if (path === "/crm/tariffs") return tariffs;
    if (path === "/crm/tariffs/t1/lines") return [MASKED_TARIFF_LINE];
    if (path === "/crm/quotes/q1") return MASKED_QUOTE;
    if (path === "/crm/quotes/q1/deliveries") return [];
    if (path.startsWith("/files")) return [];
    if (path === "/crm/tax-rates") return [];
    if (path.startsWith("/crm/customers?")) return page(CUSTOMERS);
    if (path === "/finance/currencies") return [{ code: "TRY", name: "Türk lirası" }];
    if (path.startsWith("/organization/")) return { content: [] };
    throw new Error(`yanıt yok ${path}`);
  },
}));

import i18n from "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ContractsPage } from "./ContractsPage";
import { CustomersPage } from "./CustomersPage";
import { OpportunitiesPage } from "./OpportunitiesPage";
import { PriceBreakdownTable } from "./PriceBreakdownTable";
import { QuoteDetailPage } from "./QuotesPage";
import { TariffDetailPage, TariffsPage } from "./TariffsPage";
import { Route, Routes } from "react-router-dom";
import { facetRegion } from "../../components/filters/facetTestUtils";

/** P6-B6: FINANCIAL_VIEW olmadan sunucu tutarları boş gönderir. */
const MASKED_TARIFF_LINE = {
  id: "l1",
  tariffId: "t1",
  kind: "ROUTE",
  origin: "İstanbul",
  destination: "Ankara",
  vehicleType: null,
  unit: "TRIP",
  unitPrice: null,
  minAmount: null,
};

const MASKED_QUOTE = {
  id: "q1",
  number: "TK-1",
  version: 1,
  accountId: "a1",
  companyId: "co1",
  opportunityId: null,
  tariffId: null,
  taxRateId: null,
  currency: "TRY",
  validUntil: "2026-12-31",
  status: "DRAFT",
  net: null,
  vat: null,
  withholding: null,
  total: null,
  notes: null,
  lines: [
    {
      id: "ql1",
      origin: "İzmir",
      destination: "Bursa",
      vehicleType: null,
      weightTon: null,
      pallets: null,
      distanceKm: null,
      description: null,
      net: null,
      vat: null,
      withholding: null,
      total: null,
      breakdown: null,
    },
  ],
};

const CUSTOMERS = [
  {
    id: "a1",
    code: "C1",
    name: "Acme",
    type: "CUSTOMER",
    segment: null,
    tags: [],
    missing: [{ code: "TAX_NUMBER_MISSING", severity: "WARNING" }],
  },
  { id: "a2", code: "C2", name: "Beta", type: "CUSTOMER", segment: null, tags: [] },
];

const OPPORTUNITIES = [
  {
    id: "o1",
    accountId: "a1",
    title: "Ankara hattı",
    stage: "LEAD",
    money: { amount: "100", currency: "TRY" },
    ownerEmail: "ayse@acme.test",
    expectedCloseDate: "2026-12-01",
    lostReason: null,
  },
  {
    id: "o2",
    accountId: "a2",
    title: "İzmir hattı",
    stage: "WON",
    money: { amount: "200", currency: "TRY" },
    ownerEmail: "veli@acme.test",
    expectedCloseDate: null,
    lostReason: null,
  },
];

const CONTRACTS = [
  {
    id: "k1",
    number: "SZ-1",
    accountId: "a1",
    quoteId: null,
    tariffId: "t1",
    startDate: "2026-01-01",
    endDate: "2026-12-31",
    status: "ACTIVE",
    paymentTermDays: null,
    fuelSurchargePercent: null,
    waitingHourlyFee: null,
    specialTerms: null,
    companyId: "co1",
  },
  {
    id: "k2",
    number: "SZ-2",
    accountId: "a2",
    quoteId: null,
    tariffId: null,
    startDate: "2025-01-01",
    endDate: "2025-12-31",
    status: "ENDED",
    paymentTermDays: null,
    fuelSurchargePercent: null,
    waitingHourlyFee: null,
    specialTerms: null,
    companyId: "co1",
  },
];

const tariff = (id: string, code: string, overrides: Record<string, unknown> = {}) => ({
  id,
  code,
  name: `${code} adı`,
  currency: "TRY",
  accountId: null,
  validFrom: "2026-01-01",
  validTo: null,
  active: true,
  fuelSurchargePercent: null,
  waitingHourlyFee: null,
  extraStopFee: null,
  adrPercent: null,
  insurancePercent: null,
  taxRateId: null,
  ...overrides,
});

let location = "";
function LocationProbe() {
  location = useLocation().search;
  return null;
}

function renderAt(element: React.ReactNode, entry: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        {element}
        <LocationProbe />
      </MemoryRouter>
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
  location = "";
  opportunities = OPPORTUNITIES;
  contracts = CONTRACTS;
  tariffs = [tariff("t1", "GENEL"), tariff("t2", "OZEL", { accountId: "a1", active: false })];
  login(["CRM_VIEW", "CRM_EDIT"]);
});

afterEach(cleanup);

describe("Fırsatlar (P4b-F1)", { timeout: 30_000 }, () => {
  it("aşama çipi ve arama adrese yazılır ve listeyi süzer", async () => {
    renderAt(<OpportunitiesPage />, "/crm/opportunities");
    await screen.findByText("Ankara hattı");
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    const chips = screen.getByRole("group", { name: "Aşama" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Kazanıldı 1" }));
    await waitFor(() => expect(location).toContain("asama=WON"));
    expect(screen.queryByText("Ankara hattı")).toBeNull();
    expect(screen.getByText("İzmir hattı")).toBeTruthy();
  });

  it("arama adresten okunur (konu ve müşteri)", async () => {
    renderAt(<OpportunitiesPage />, "/crm/opportunities?ara=acme");
    await screen.findByText("Ankara hattı");
    expect(screen.queryByText("İzmir hattı")).toBeNull();
  });

  it("boş listede açıklama ve 'Fırsat ekle' eylemi", async () => {
    opportunities = [];
    renderAt(<OpportunitiesPage />, "/crm/opportunities");
    expect(await screen.findByText("Henüz fırsat yok.")).toBeTruthy();
    const empty = screen.getByText("Henüz fırsat yok.").parentElement!;
    fireEvent.click(within(empty).getByRole("button", { name: "Fırsat ekle" }));
    expect(await screen.findByRole("dialog")).toBeTruthy();
  });

  it("düzenleme yetkisi yoksa boş listede eylem yok", async () => {
    opportunities = [];
    login(["CRM_VIEW"]);
    renderAt(<OpportunitiesPage />, "/crm/opportunities");
    const empty = (await screen.findByText("Henüz fırsat yok.")).parentElement!;
    expect(within(empty).queryByRole("button")).toBeNull();
  });
});

describe("Sözleşmeler (P4b-F1)", { timeout: 30_000 }, () => {
  it("durum çipi ve tarife kartı süzer; arama adreste", async () => {
    renderAt(<ContractsPage />, "/crm/contracts");
    await screen.findByText("SZ-1");
    const chips = screen.getByRole("group", { name: "Durum" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Bitti 1" }));
    await waitFor(() => expect(location).toContain("durum=ENDED"));
    expect(screen.queryByText("SZ-1")).toBeNull();
    expect(screen.getByText("SZ-2")).toBeTruthy();
  });

  it("arama adresten okunur", async () => {
    renderAt(<ContractsPage />, "/crm/contracts?ara=beta");
    await screen.findByText("SZ-2");
    expect(screen.queryByText("SZ-1")).toBeNull();
  });

  it("boş listede açıklama ve 'Sözleşme ekle' eylemi", async () => {
    contracts = [];
    renderAt(<ContractsPage />, "/crm/contracts");
    const empty = (await screen.findByText("Henüz sözleşme yok.")).parentElement!;
    expect(within(empty).getByRole("button", { name: "Sözleşme ekle" })).toBeTruthy();
  });
});

describe("Tarifeler (P4b-F1)", { timeout: 30_000 }, () => {
  it("arama ve durum süzgeci adreste", async () => {
    renderAt(<TariffsPage />, "/crm/tariffs?ara=ozel");
    await screen.findByText("OZEL");
    expect(screen.queryByText("GENEL")).toBeNull();
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
  });

  it("durum çipi aktif/pasif süzer", async () => {
    renderAt(<TariffsPage />, "/crm/tariffs");
    await screen.findByText("GENEL");
    const chips = screen.getByRole("group", { name: "Durum" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Pasif 1" }));
    await waitFor(() => expect(location).toContain("durum=PASSIVE"));
    expect(screen.queryByText("GENEL")).toBeNull();
  });

  it("boş listede açıklama ve 'Tarife ekle' eylemi", async () => {
    tariffs = [];
    renderAt(<TariffsPage />, "/crm/tariffs");
    const empty = (await screen.findByText("Henüz tarife yok.")).parentElement!;
    expect(within(empty).getByRole("button", { name: "Tarife ekle" })).toBeTruthy();
  });
});

describe("Müşteriler (P4b-F1)", { timeout: 30_000 }, () => {
  it("arama etiketi açık; ?yeni=1 ekleme diyaloğunu açar", async () => {
    renderAt(<CustomersPage />, "/crm/customers?yeni=1");
    expect(await screen.findByRole("dialog")).toBeTruthy();
    expect(screen.getByLabelText("Müşteri ara")).toBeTruthy();
    await waitFor(() => expect(location).not.toContain("yeni="));
  });
});

describe("Müşteri eksik durumu (P5-F4)", { timeout: 30_000 }, () => {
  it("eksiği olan satırda ikon, tam satırda yok; Durum ve Eksik türü süzgeci", async () => {
    renderAt(<CustomersPage />, "/crm/customers");
    const acme = await screen.findByRole("link", { name: "Acme" });
    expect(
      within(acme.closest("tr") as HTMLElement).getByRole("img", {
        name: "1 eksik bilgi: Vergi no yok",
      }),
    ).toBeTruthy();
    const beta = screen.getByRole("link", { name: "Beta" });
    expect(within(beta.closest("tr") as HTMLElement).queryByRole("img")).toBeNull();
    const status = facetRegion("Durum");
    fireEvent.click(await within(status).findByLabelText("Eksik var (1)"));
    await waitFor(() => expect(screen.queryByRole("link", { name: "Beta" })).toBeNull());
    expect(location).toContain("eksik=MISSING");
    expect(within(facetRegion("Eksik türü")).getByLabelText("Vergi no yok (1)")).toBeTruthy();
  });
});

describe("Fiyat kırılımı (P4b-F1)", () => {
  it("elle tutar kaleminde ham MANUAL yerine çeviri", () => {
    render(
      <PriceBreakdownTable
        price={{
          source: "MANUAL",
          tariffId: null,
          tariffCode: null,
          contractId: null,
          tariffLineId: null,
          currency: "TRY",
          components: [{ code: "MANUAL", basis: "MANUAL", amount: 100 }],
          net: 100,
          vatPercent: 20,
          vat: 20,
          withholding: 0,
          total: 120,
        }}
      />,
    );
    expect(screen.getByText("Elle girildi")).toBeTruthy();
    expect(screen.queryByText("MANUAL")).toBeNull();
  });

  it("mali izin yokken (tutarlar boş) tutar sütunu ve toplamlar çizilmez", () => {
    render(
      <PriceBreakdownTable
        price={{
          source: "TARIFF",
          tariffId: null,
          tariffCode: "GENEL",
          contractId: null,
          tariffLineId: null,
          currency: "TRY",
          components: [{ code: "MANUAL", basis: null, amount: null }],
          net: null,
          vatPercent: null,
          vat: null,
          withholding: null,
          total: null,
        }}
      />,
    );
    expect(screen.getByText(i18n.t("crm.component.MANUAL"))).toBeTruthy();
    expect(screen.queryByText(i18n.t("crm.field.amount"))).toBeNull();
    expect(screen.queryByText(new RegExp(`^${i18n.t("crm.field.total")}:`))).toBeNull();
  });
});

describe("Mali maske (P6-B6)", { timeout: 30_000 }, () => {
  it("teklif ayrıntısı tutarsız yanıtla çökmez; tutar sütunları ve toplamlar gizli", async () => {
    login(["CRM_VIEW", "CRM_EDIT"]);
    renderAt(
      <Routes>
        <Route path="/crm/quotes/:id" element={<QuoteDetailPage />} />
      </Routes>,
      "/crm/quotes/q1",
    );
    expect(await screen.findByText("İzmir")).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: i18n.t("crm.field.net") })).toBeNull();
    expect(screen.queryByText(new RegExp(`^${i18n.t("crm.field.total")}:`))).toBeNull();
  });

  it("tarife satırlarında birim fiyat ve asgari tutar sütunu yok", async () => {
    login(["CRM_VIEW"]);
    renderAt(
      <Routes>
        <Route path="/crm/tariffs/:id" element={<TariffDetailPage />} />
      </Routes>,
      "/crm/tariffs/t1",
    );
    expect(await screen.findByText("Ankara")).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: i18n.t("crm.field.unitPrice") })).toBeNull();
  });
});
