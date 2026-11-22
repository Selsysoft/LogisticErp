// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// İlk çizim (MUI + i18n soğuk yükleme) yavaş makinede 5 sn'yi aşabilir.
vi.setConfig({ testTimeout: 30_000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let respond: (call: Call) => unknown = () => undefined;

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
import { useCompanyStore } from "../../auth/companyStore";
import { FundsPage } from "./FundsPage";
import {
  InstrumentsPage,
  instrumentApiParams,
  newInstrumentSettlementPath,
} from "./InstrumentsPage";
import { InvoicesPage } from "./InvoicesPage";
import { filterUrlKeys, hasActiveFilter } from "./listEmpty";
import { planApiParams } from "./PlansPage";
import { settlementApiParams } from "./SettlementsPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

const BRANCHES = [
  { id: "bA", name: "A Merkez", companyId: "A", companyName: "Alfa", active: true },
];
const FUNDS = [
  {
    id: "f1",
    code: "B-1",
    name: "Ziraat TL",
    kind: "BANK",
    currency: "TRY",
    branchId: "bA",
    companyId: "A",
    bankName: "Ziraat",
    iban: "TR00",
    active: true,
    balance: 100,
  },
  {
    id: "f2",
    code: "K-1",
    name: "Merkez Kasa",
    kind: "CASH",
    currency: "EUR",
    branchId: "bA",
    companyId: "A",
    bankName: null,
    iban: null,
    active: true,
    balance: 5,
  },
];

function common(call: Call) {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/organization/branches")) return page(BRANCHES);
  if (method === "GET" && path.startsWith("/finance/accounts")) {
    return page([{ id: "acc", code: "T-1", name: "Demir Tedarik", type: "SUPPLIER" }]);
  }
  if (method === "GET" && path.startsWith("/finance/funds")) return FUNDS;
  if (method === "GET" && path === "/finance/currencies") return [{ code: "TRY", name: "TL" }];
  return undefined;
}

function renderAt(url: string, element: JSX.Element) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>{element}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "me",
      email: "a@b.c",
      fullName: "A",
      permissions: ["FINANCE_VIEW", "FINANCE_MANAGE", "FINANCE_PAYMENT_CREATE"],
    } as never,
  });
});
afterEach(cleanup);

describe("süzgeç yardımcıları", () => {
  const config = {
    chips: { field: "s", urlKey: "durum", apiParam: "status", label: "" },
    cards: [{ field: "a", urlKey: "cari", apiParam: "accountId", label: "" }],
    dateRange: {
      label: "",
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: "",
      toLabel: "",
    },
    extra: [{ urlKey: "ara", apiParam: "q" }],
  };

  it("adres anahtarları ve etkin süzgeç", () => {
    expect(filterUrlKeys(config)).toEqual(["durum", "cari", "baslangic", "bitis", "ara"]);
    expect(hasActiveFilter(new URLSearchParams("tur=tahsilat"), config)).toBe(false);
    expect(hasActiveFilter(new URLSearchParams("ara=%20"), config)).toBe(false);
    expect(hasActiveFilter(new URLSearchParams("cari=x"), config)).toBe(true);
  });

  it("tekil uç parametresi birden çok seçimde sunucuya gitmez", () => {
    expect(
      settlementApiParams(
        new URLSearchParams("status=POSTED&status=REVERSED&method=BANK"),
      ).toString(),
    ).toBe("method=BANK");
    expect(settlementApiParams(new URLSearchParams("accountId=a")).toString()).toBe("accountId=a");
    expect(
      instrumentApiParams(new URLSearchParams("kind=CHECK&kind=NOTE&status=PORTFOLIO")).toString(),
    ).toBe("status=PORTFOLIO");
    expect(
      planApiParams(
        new URLSearchParams(
          "statuses=DRAFT&statuses=PENDING&accountId=a&search=x&dueFrom=2026-01-01",
        ),
      ).toString(),
    ).toBe("statuses=DRAFT&statuses=PENDING&accountId=a");
    expect(planApiParams(new URLSearchParams("accountId=a&accountId=b")).toString()).toBe("");
  });

  it("çek/senetle ödeme bağlantısı yeni ödeme penceresini açar", () => {
    expect(newInstrumentSettlementPath("PAYMENT")).toBe(
      "/finance/settlements?new=PAYMENT&method=CHECK",
    );
    expect(newInstrumentSettlementPath("COLLECTION")).toBe(
      "/finance/settlements?new=COLLECTION&method=CHECK",
    );
  });
});

describe("Çek ve Senet", () => {
  it("boş listede açıklama ve çek/senetle ödeme/tahsilat düğmeleri", async () => {
    respond = (call) => (call.path.startsWith("/finance/instruments") ? page([]) : common(call));
    renderAt("/finance/instruments", <InstrumentsPage />);
    expect(
      await screen.findByText("Henüz çek ya da senet yok.", undefined, { timeout: 5_000 }),
    ).toBeTruthy();
    const links = screen.getAllByRole("link", { name: "Çek/Senet ile ödeme" });
    expect(links[0].getAttribute("href")).toBe("/finance/settlements?new=PAYMENT&method=CHECK");
    expect(screen.getAllByRole("link", { name: "Çek/Senet ile tahsilat" }).length).toBeGreaterThan(
      0,
    );
  });
});

describe("Banka ve Kasa", () => {
  it("arama adresten süzer; pasifleştirme onaysız gitmez", async () => {
    respond = (call) => (call.method === "PATCH" || call.method === "PUT" ? {} : common(call));
    renderAt("/finance/funds?ara=ziraat", <FundsPage />);
    expect(await screen.findByRole("link", { name: "Ziraat TL" }, { timeout: 5_000 })).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Merkez Kasa" })).toBeNull();
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Pasifleştir" }));
    const dialog = await screen.findByRole("dialog", { name: "Hesap pasifleştirilsin mi?" });
    expect(within(dialog).getByText(/Ziraat TL pasifleşince/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(calls.some((c) => c.method !== "GET")).toBe(false);

    fireEvent.click(screen.getByRole("button", { name: "Pasifleştir" }));
    const again = await screen.findByRole("dialog", { name: "Hesap pasifleştirilsin mi?" });
    fireEvent.click(within(again).getByRole("button", { name: "Pasifleştir" }));
    await waitFor(() => expect(calls.some((c) => c.method !== "GET")).toBe(true));
  });

  it("süzgeçle eşleşme yoksa 'Süzgeci temizle' aramayı siler", async () => {
    respond = common;
    renderAt("/finance/funds?ara=yok-boyle-hesap", <FundsPage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "Süzgeci temizle" }, { timeout: 5_000 }),
    );
    expect(
      await screen.findByRole("link", { name: "Merkez Kasa" }, { timeout: 5_000 }),
    ).toBeTruthy();
  });
});

describe("Faturalar", () => {
  it("iptal onay ister; Vazgeç istek göndermez", async () => {
    respond = (call) => {
      if (call.path.startsWith("/finance/purchase-invoices") && call.method === "GET") {
        return page([
          {
            id: "inv1",
            accountId: "acc",
            branchId: "bA",
            number: "F-77",
            invoiceDate: "2026-11-01",
            dueDate: "2026-11-30",
            net: { amount: 100, currency: "TRY" },
            vat: { amount: 20, currency: "TRY" },
            total: { amount: 120, currency: "TRY" },
            status: "OPEN",
            description: null,
            companyId: "A",
          },
        ]);
      }
      if (call.method === "POST") return {};
      return common(call);
    };
    renderAt("/finance/invoices", <InvoicesPage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "F-77 İptal et" }, { timeout: 5_000 }),
    );
    const dialog = await screen.findByRole("dialog", { name: "Fatura iptal edilsin mi?" });
    expect(within(dialog).getByText(/F-77 numaralı/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(calls.some((c) => c.method === "POST")).toBe(false);

    fireEvent.click(screen.getByRole("button", { name: "F-77 İptal et" }));
    const again = await screen.findByRole("dialog", { name: "Fatura iptal edilsin mi?" });
    fireEvent.click(within(again).getByRole("button", { name: "Faturayı iptal et" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "POST")?.path).toBe(
        "/finance/purchase-invoices/inv1/cancel",
      ),
    );
  });
});
