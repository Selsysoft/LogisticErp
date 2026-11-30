// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
const downloads: string[] = [];

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/finance/reports/aging")) {
      return [];
    }
    if (path.startsWith("/finance/reports/collection-performance")) {
      return {
        days: 30,
        rows: [
          {
            accountId: "a1",
            accountCode: "120.01",
            accountName: "Alfa AŞ",
            currency: "TRY",
            invoiced: 1000,
            collected: 400,
            closingBalance: 600,
            avgTermDays: 30,
            avgCollectionDays: 41.5,
            avgDelayDays: 11.5,
            lateCount: 2,
            onTimePercent: 80,
            dso: 18.2,
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/position-summary")) {
      return {
        rows: [
          {
            currency: "EUR",
            cash: 10,
            receivable: 50,
            payable: 20,
            net: 40,
            rate: 35,
            netTl: 1400,
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/currency-position")) {
      return [{ currency: "USD", cash: "5", receivable: "7", payable: "3", net: "9" }];
    }
    if (path.startsWith("/finance/reports/fx-differences")) {
      return {
        rows: [
          {
            transactionId: "t1",
            accountName: "Beta Ltd",
            currency: "EUR",
            documentNo: "FT-9",
            transactionDate: "2026-11-02",
            amount: "100",
            transactionRate: "30",
            tlAmount: "3000",
            currentRate: "35",
            currentTl: "3500",
            difference: "500",
            effect: "GAIN",
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/expense-distribution")) {
      return {
        rows: [
          {
            expenseItemId: "e1",
            itemName: "Kira",
            companyName: "Ece Lojistik",
            branchName: "Gebze",
            netTl: 1000,
            vatTl: 200,
            totalTl: 1200,
            previousNetTl: 800,
            differenceTl: 200,
            revenueRatioPercent: 4.5,
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/intercompany")) {
      return {
        rows: [
          {
            companyId: "c1",
            companyName: "Ece A",
            counterpartyId: "c2",
            counterpartyName: "Ece B",
            currency: "TRY",
            companyBalance: 500,
            counterpartyBalance: -450,
            difference: 50,
            reconciled: false,
          },
        ],
      };
    }
    if (path.startsWith("/finance/reports/all-expenses")) {
      return {
        rows: [
          {
            id: "x1",
            date: "2026-11-03",
            source: "TRIP_COST",
            category: "Köprü",
            description: "Osmangazi",
            companyName: "Ece A",
            branchName: "Gebze",
            netTl: 100,
            vatTl: 20,
            totalTl: 120,
          },
        ],
        totalTl: 120,
      };
    }
    if (path.startsWith("/finance/reports/consistency")) {
      return {
        totalIssues: 3,
        sampleLimit: 20,
        rules: [
          {
            code: "ORPHAN_SOURCE",
            title: "Kaynağı silinmiş hareket",
            count: 3,
            samples: [
              {
                table: "account_transaction",
                id: "s1",
                sourceType: "MANUAL",
                sourceId: "src-1",
                date: "2026-11-01",
                amount: "10",
                currency: "TRY",
              },
            ],
          },
          { code: "UNAUDITED_SOURCE_TYPE", title: "Denetlenmeyen tür", count: 0, samples: [] },
        ],
      };
    }
    throw new Error(`yanıt yok ${path}`);
  },
  apiDownload: async (path: string) => {
    downloads.push(path);
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { FinanceExtReportPage } from "./FinanceExtReportPage";
import { FINANCE_EXT_REPORTS } from "./financeExt/financeExtReportDefs";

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

function renderPage(url = "/") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <FinanceExtReportPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  downloads.length = 0;
});
afterEach(cleanup);

const def = (id: string) => FINANCE_EXT_REPORTS.find((item) => item.id === id)!;

describe("Finans analiz raporu tanımları (R.51, R.56, R.58, R.59, R.88, Tüm masraflar)", () => {
  it("her rapor kararlı sütun kimlikleriyle tanımlı ve mali sütunlar FINANCIAL_VIEW'e bağlı", () => {
    const expected: Record<string, string[]> = {
      collectionPerformance: ["accountName", "invoiced", "collected", "dso", "onTimePercent"],
      positionSummary: ["currency", "cash", "receivable", "payable", "net", "rate", "netTl"],
      currencyPosition: ["currency", "cash", "receivable", "payable", "net"],
      fxDifferences: ["accountName", "documentNo", "transactionRate", "currentRate", "difference"],
      expenseDistribution: [
        "itemName",
        "companyName",
        "branchName",
        "netTl",
        "revenueRatioPercent",
      ],
      intercompany: ["companyName", "counterpartyName", "companyBalance", "difference"],
      allExpenses: ["date", "source", "category", "netTl", "vatTl", "totalTl"],
      consistency: ["code", "title", "count"],
    };
    Object.entries(expected).forEach(([id, ids]) => {
      const columnIds = def(id).columns.map((column) => column.id);
      ids.forEach((columnId) => expect(columnIds, `${id}.${columnId}`).toContain(columnId));
      expect(new Set(columnIds).size).toBe(columnIds.length);
    });
    ["collectionPerformance", "expenseDistribution", "allExpenses"].forEach((id) => {
      def(id)
        .columns.filter((column) => column.kind === "money")
        .forEach((column) => expect(column.financial, `${id}.${column.id}`).toBe(true));
    });
  });

  it("tutarlılık denetimi yalnız yönetici (FINANCE_MANAGE) izniyle görünür", async () => {
    expect(def("consistency").permissions).toEqual(["FINANCE_VIEW", "FINANCE_MANAGE"]);
    login(["FINANCE_VIEW", "FINANCIAL_VIEW"]);
    renderPage();
    fireEvent.mouseDown(await screen.findByRole("combobox", { name: "Rapor" }));
    expect(await screen.findByRole("option", { name: "Tahsilat performansı ve DSO" })).toBeTruthy();
    expect(screen.queryByRole("option", { name: "Finans tutarlılık denetimi" })).toBeNull();
  });

  it("tahsilat performansı satırı, toplamı ve Excel/PDF dışa aktarımı", async () => {
    login(["FINANCE_VIEW", "FINANCIAL_VIEW"]);
    renderPage("/?report=collectionPerformance");
    expect(await screen.findByText("Alfa AŞ", {}, { timeout: 4000 })).toBeTruthy();
    expect(within(screen.getByTestId("report-totals")).getByText("1.000,00")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    await vi.waitFor(() => expect(downloads.length).toBe(2));
    expect(downloads[0]).toContain(
      "/finance/reports/analysis/export?report=COLLECTION_PERFORMANCE&format=xlsx",
    );
    expect(downloads[1]).toContain("format=pdf");
  });

  it("FINANCIAL_VIEW yoksa tutar sütunları çizilmez", async () => {
    login(["FINANCE_VIEW"]);
    renderPage("/?report=expenseDistribution");
    expect(await screen.findByText("Kira", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Şirket" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Net (TL)" })).toBeNull();
  });

  it("yönetici tutarlılık denetimini kural adedi ve tür süzgeciyle görür", async () => {
    login(["FINANCE_VIEW", "FINANCE_MANAGE", "FINANCIAL_VIEW"]);
    renderPage("/?report=consistency");
    expect(await screen.findByText("Kaynağı silinmiş hareket", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Adet" })).toBeTruthy();
  });

  it("R.88 kural satırı açılır ve örnek kayıtları gösterir; örneksiz satırda düğme yok", async () => {
    login(["FINANCE_VIEW", "FINANCE_MANAGE", "FINANCIAL_VIEW"]);
    renderPage("/?report=consistency");
    const toggle = await screen.findByRole(
      "button",
      { name: /ORPHAN_SOURCE.*ayrıntısını göster veya gizle/ },
      { timeout: 4000 },
    );
    expect(toggle.getAttribute("aria-expanded")).toBe("false");
    expect(screen.queryByText("MANUAL")).toBeNull();
    fireEvent.click(toggle);
    expect(await screen.findByText("MANUAL")).toBeTruthy();
    expect(screen.getByText("account_transaction")).toBeTruthy();
    expect(toggle.getAttribute("aria-expanded")).toBe("true");
    // Örneği olmayan kural satırının aç/kapa düğmesi yok.
    expect(screen.queryByRole("button", { name: /UNAUDITED_SOURCE_TYPE.*ayrıntısını/ })).toBeNull();
    fireEvent.click(toggle);
    expect(screen.queryByText("MANUAL")).toBeNull();
  });

  it("şirket kapsamı açık raporlar iş yerini branchIds olarak gönderir; fx ve bilanço dışa aktarılır", () => {
    [
      "aging",
      "cashFlow",
      "ledgerAccounts",
      "collectionPerformance",
      "positionSummary",
      "currencyPosition",
      "fxDifferences",
      "balanceSheet",
      "expenseDistribution",
      "allExpenses",
    ].forEach((id) => expect(def(id).company, id).toBe(true));
    // Kiracı geneli ya da şirkete bağlı olmayan raporlarda şirket seçimi yok.
    ["intercompany", "consistency", "dailyFlow", "documentCalendar"].forEach((id) =>
      expect(def(id).company, id).toBeFalsy(),
    );
    expect(def("fxDifferences").exportParams).toEqual({ report: "FX_DIFFERENCES" });
    expect(def("balanceSheet").exportParams).toEqual({ report: "BALANCE_SHEET" });
    expect(def("balanceSheet").path).toBe("/finance/reports/balance-sheet");
  });

  it("iş yeri seçimi branchIds ve companyId parametresiyle istenir", async () => {
    login(["FINANCE_VIEW", "FINANCIAL_VIEW"]);
    renderPage("/?report=collectionPerformance&branchId=b1&companyId=c1");
    expect(await screen.findByText("Alfa AŞ", {}, { timeout: 4000 })).toBeTruthy();
    const call = calls.find((c) => c.startsWith("/finance/reports/collection-performance"))!;
    expect(call).toContain("branchIds=b1");
    expect(call).toContain("companyId=c1");
    expect(call).not.toContain("branchId=");
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("branchIds=b1");
    expect(downloads[0]).toContain("companyId=c1");
  });

  it("tüm masraflar kaynak süzgecini sorguya koyar", async () => {
    login(["FINANCE_VIEW", "FINANCIAL_VIEW"]);
    renderPage("/?report=allExpenses");
    expect(await screen.findByText("Osmangazi", {}, { timeout: 4000 })).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Kaynak" }));
    fireEvent.click(await screen.findByRole("option", { name: "Sefer gideri" }));
    await vi.waitFor(() =>
      expect(
        calls.some(
          (c) => c.startsWith("/finance/reports/all-expenses") && c.includes("source=TRIP_COST"),
        ),
      ).toBe(true),
    );
  });

  it("diğer raporlar satır döndürür", async () => {
    login(["FINANCE_VIEW", "FINANCE_MANAGE", "FINANCIAL_VIEW"]);
    const cases: [string, string][] = [
      ["positionSummary", "EUR"],
      ["currencyPosition", "USD"],
      ["fxDifferences", "Beta Ltd"],
      ["intercompany", "Ece B"],
    ];
    for (const [id, text] of cases) {
      renderPage(`/?report=${id}`);
      expect(await screen.findByText(text, {}, { timeout: 4000 }), id).toBeTruthy();
      cleanup();
    }
  });
});
