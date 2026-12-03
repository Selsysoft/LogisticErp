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
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 10_000 });
vi.setConfig({ testTimeout: 30_000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const downloads: string[] = [];
let respond: (call: Call) => unknown = () => ({});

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
    apiDownload: async (path: string) => {
      downloads.push(path);
    },
  };
});

import "../../i18n";
import { ApiError } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { AccountingMappingsSection } from "./AccountingMappingsSection";
import { DailyRatesPage } from "./DailyRatesPage";
import { FinanceLayout } from "./FinanceLayout";
import { JournalExportPage } from "./JournalExportPage";
import { PaymentInstructionsPage } from "./PaymentInstructionsPage";

const COMPANY = "11111111-1111-1111-1111-111111111111";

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
      companies: [
        {
          id: COMPANY,
          shortName: "Alfa",
          active: true,
          defaultCompany: true,
        },
      ],
    } as never,
  });
}

function renderPage(node: React.ReactNode, route = "/") {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[route]}>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  downloads.length = 0;
  respond = () => ({});
});
afterEach(cleanup);

describe("K11 günlük kur: TCMB satış", () => {
  it("alış yanında TCMB satış sütunu gösterilir", async () => {
    login(["FINANCE_VIEW"]);
    respond = (call) => {
      if (call.path === "/finance/currencies") {
        return [
          { code: "TRY", name: "TL" },
          { code: "USD", name: "Dolar" },
        ];
      }
      return {
        date: "2026-12-02",
        currency: "USD",
        tcmbRate: 34.5,
        tcmbRateDate: "2026-12-02",
        tcmbSellingRate: 34.62,
        overrideRate: null,
        effectiveRate: 34.5,
        effectiveSource: "TCMB",
        setBy: null,
        setAt: null,
      };
    };
    renderPage(<DailyRatesPage />);
    expect(await screen.findByRole("columnheader", { name: "TCMB satış" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "TCMB alış" })).toBeTruthy();
    await screen.findByText("34,62");
  });
});

const BANK = {
  id: "b1",
  name: "Ziraat TL",
  kind: "BANK",
  currency: "TRY",
  active: true,
  companyId: COMPANY,
};
const CASH = { ...BANK, id: "k1", name: "Merkez Kasa", kind: "CASH" };

describe("K11 ödeme talimat listesi", () => {
  const batch = {
    companyId: COMPANY,
    bankAccountId: "b1",
    bankAccountName: "Ziraat TL",
    bankName: "Ziraat",
    debitIban: "TR12****34",
    currency: "TRY",
    from: null,
    to: null,
    total: 1500,
    missingIbanCount: 1,
    lines: [
      {
        sourceType: "PAYMENT_REQUEST",
        sourceId: "s1",
        payeeName: "Demir Nakliyat",
        holder: null,
        iban: "TR33****99",
        amount: 1000,
        currency: "TRY",
        description: "Kasım navlun",
        referenceNo: null,
        requestedOn: "2026-11-30",
        dueDate: "2026-12-05",
        status: "APPROVED",
        self: false,
      },
      {
        sourceType: "DRIVER_EXPENSE",
        sourceId: "s2",
        payeeName: "Ali Şoför",
        holder: null,
        iban: null,
        amount: 500,
        currency: "TRY",
        description: null,
        referenceNo: null,
        requestedOn: "2026-11-30",
        dueDate: null,
        status: "APPROVED",
        self: false,
      },
    ],
  };

  it("yalnız banka hesabı seçilir; ön izleme, IBAN eksik uyarısı ve indirme isteği", async () => {
    login(["FINANCE_VIEW", "FINANCE_APPROVE"]);
    respond = (call) => {
      if (call.path.startsWith("/finance/funds")) return [BANK, CASH];
      if (call.path.startsWith("/finance/payment-instructions")) return batch;
      return {};
    };
    renderPage(<PaymentInstructionsPage />);
    fireEvent.mouseDown(await screen.findByRole("combobox", { name: /Banka hesabı/ }));
    const options = await screen.findAllByRole("option");
    expect(options.map((option) => option.textContent)).toEqual(["Ziraat TL (TRY)"]);
    fireEvent.click(options[0]);

    await screen.findByText("Demir Nakliyat");
    expect(screen.getByText("TR33****99")).toBeTruthy();
    expect(screen.getByText(/1 satırda alıcı IBAN'ı eksik/)).toBeTruthy();
    expect(screen.getAllByText("IBAN eksik").length).toBeGreaterThan(0);
    expect(calls.some((c) => c.path === "/finance/payment-instructions?bankAccountId=b1")).toBe(
      true,
    );

    fireEvent.click(screen.getByRole("button", { name: "Excel indir" }));
    fireEvent.click(screen.getByRole("button", { name: "CSV indir" }));
    await waitFor(() => expect(downloads.length).toBe(2));
    expect(downloads[0]).toBe(
      "/finance/payment-instructions/export?bankAccountId=b1&format=xlsx&layout=NEUTRAL",
    );
    expect(downloads[1]).toContain("format=csv");
  });

  it("satır yoksa boş durum gösterilir ve indirme kapalıdır", async () => {
    login(["FINANCE_APPROVE"]);
    respond = (call) => {
      if (call.path.startsWith("/finance/funds")) return [BANK];
      if (call.path.startsWith("/finance/payment-instructions")) {
        return { ...batch, lines: [], total: 0, missingIbanCount: 0 };
      }
      return {};
    };
    renderPage(<PaymentInstructionsPage />);
    fireEvent.mouseDown(await screen.findByRole("combobox", { name: /Banka hesabı/ }));
    fireEvent.click((await screen.findAllByRole("option"))[0]);
    await screen.findByText("Bu aralıkta talimat verilecek ödeme yok.");
    expect(
      (screen.getByRole("button", { name: "Excel indir" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });
});

describe("K11 muhasebe hesap eşlemesi", () => {
  const mapping = {
    id: "m1",
    companyId: COMPANY,
    sourceKind: "CUSTOMER_ACCOUNT",
    accountCode: "120.01",
    accountName: "Alıcılar",
  };

  it("listeler, ekler (POST), düzenler (PUT) ve siler (DELETE)", async () => {
    login(["FINANCE_VIEW", "FINANCE_MANAGE"]);
    respond = (call) => {
      if (call.method === "GET") return [mapping];
      return mapping;
    };
    renderPage(<AccountingMappingsSection />);
    await screen.findByText("Müşteri cari hesabı");
    expect(screen.getByText("120.01")).toBeTruthy();
    expect(calls[0].path).toBe(`/finance/accounting/mappings?companyId=${COMPANY}`);

    // Ekle
    fireEvent.click(screen.getByRole("button", { name: "Eşleme ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Kaynak türü/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Gider kalemi" }));
    fireEvent.change(within(dialog).getByLabelText(/Gider kalemi kodu/), {
      target: { value: "mk-001" },
    });
    fireEvent.change(within(dialog).getByLabelText(/Hesap kodu/), { target: { value: "770.01" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")?.body).toEqual({
      companyId: COMPANY,
      sourceKind: "EXPENSE_MK_001",
      accountCode: "770.01",
      accountName: null,
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    // Düzenle
    fireEvent.click(screen.getByRole("button", { name: "Müşteri cari hesabı eşlemesini düzenle" }));
    const edit = await screen.findByRole("dialog");
    fireEvent.change(within(edit).getByLabelText(/Hesap kodu/), { target: { value: "120.02" } });
    fireEvent.click(within(edit).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    const put = calls.find((c) => c.method === "PUT");
    expect(put?.path).toBe("/finance/accounting/mappings/m1");
    expect(put?.body).toMatchObject({ sourceKind: "CUSTOMER_ACCOUNT", accountCode: "120.02" });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    // Sil
    fireEvent.click(screen.getByRole("button", { name: "Müşteri cari hesabı eşlemesini sil" }));
    const confirm = await screen.findByRole("dialog");
    fireEvent.click(within(confirm).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(calls.some((c) => c.method === "DELETE")).toBe(true));
    expect(calls.find((c) => c.method === "DELETE")?.path).toBe("/finance/accounting/mappings/m1");
  });

  it("409 MAPPING_EXISTS Türkçe mesajla gösterilir ve pencere açık kalır", async () => {
    login(["FINANCE_MANAGE"]);
    respond = (call) => {
      if (call.method === "GET") return [];
      throw new ApiError(409, {
        code: "MAPPING_EXISTS",
        message: "exists",
        details: [],
        traceId: "t",
      });
    };
    renderPage(<AccountingMappingsSection />);
    await screen.findByText("Bu şirket için henüz hesap eşlemesi yok.");
    fireEvent.click(screen.getAllByRole("button", { name: "Eşleme ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Kaynak türü/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Banka" }));
    fireEvent.change(within(dialog).getByLabelText(/Hesap kodu/), { target: { value: "102" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await within(dialog).findByText(/zaten bir eşleme var/);
    expect(screen.getByRole("dialog")).toBeTruthy();
  });

  it("doğrulama: boş hesap kodu istek göndermez", async () => {
    login(["FINANCE_MANAGE"]);
    respond = () => [];
    renderPage(<AccountingMappingsSection />);
    fireEvent.click((await screen.findAllByRole("button", { name: "Eşleme ekle" }))[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect((await within(dialog).findAllByText("Bu alan zorunlu.")).length).toBeGreaterThan(0);
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("FINANCE_MANAGE yoksa bölüm çizilmez", () => {
    login(["FINANCE_VIEW"]);
    renderPage(<AccountingMappingsSection />);
    expect(screen.queryByText("Muhasebe hesap eşlemesi")).toBeNull();
    expect(calls.length).toBe(0);
  });
});

describe("K11 yevmiye fişi aktarımı", () => {
  it("özet, dengeli bilgisi, eksik türler ve eşleme bağlantısı; dışa aktarma", async () => {
    login(["FINANCE_MANAGE"]);
    respond = (call) => {
      if (call.path.startsWith("/finance/accounting/journal/summary")) {
        return {
          companyId: COMPANY,
          from: "2026-12-01",
          to: "2026-12-02",
          voucherCount: 3,
          lineCount: 9,
          debitTotal: 1200,
          creditTotal: 1200,
          balanced: true,
          missingKinds: ["VAT_OUT", "EXPENSE_MK_001"],
          warnings: ["1 hareket kurlu değil"],
        };
      }
      return {};
    };
    renderPage(<JournalExportPage />);
    await screen.findByText("Hesap eşlemesi eksik türler");
    expect(screen.getByText("Hesaplanan KDV")).toBeTruthy();
    expect(screen.getByText("Gider: MK_001")).toBeTruthy();
    expect(screen.getByText("Fişler dengeli.")).toBeTruthy();
    expect(screen.getByText("1 hareket kurlu değil")).toBeTruthy();
    expect(within(screen.getByTestId("journal-totals")).getByText("9")).toBeTruthy();
    const link = screen.getByRole("link", { name: "Hesap eşlemesine git" });
    expect(link.getAttribute("href")).toBe("/finance/definitions#muhasebe-esleme");

    fireEvent.click(screen.getByRole("button", { name: "Excel indir" }));
    await waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toMatch(
      new RegExp(
        `^/finance/accounting/journal/export\\?companyId=${COMPANY}&from=\\d{4}-\\d{2}-01&to=\\d{4}-\\d{2}-\\d{2}&format=xlsx&program=NEUTRAL$`,
      ),
    );
  });

  it("dengesiz özet hata uyarısı verir; hareket yoksa boş durum", async () => {
    login(["FINANCE_MANAGE"]);
    respond = () => ({
      companyId: COMPANY,
      from: "2026-12-01",
      to: "2026-12-02",
      voucherCount: 1,
      lineCount: 2,
      debitTotal: 100,
      creditTotal: 90,
      balanced: false,
      missingKinds: [],
      warnings: [],
    });
    renderPage(<JournalExportPage />);
    await screen.findByText(/Borç ve alacak toplamı eşit değil/);
    cleanup();
    respond = () => ({
      companyId: COMPANY,
      from: "",
      to: "",
      voucherCount: 0,
      lineCount: 0,
      debitTotal: 0,
      creditTotal: 0,
      balanced: true,
      missingKinds: [],
      warnings: [],
    });
    renderPage(<JournalExportPage />);
    await screen.findByText("Seçilen dönemde aktarılacak hareket yok.");
  });
});

describe("K11 sekmeler izinle gizlenir", () => {
  const tabNames = async () => (await screen.findAllByRole("tab")).map((tab) => tab.textContent);

  it("izinsiz kullanıcıda Ödeme Talimatı ve Yevmiye Aktarımı sekmesi yok", async () => {
    login(["FINANCE_VIEW"]);
    renderPage(<FinanceLayout />, "/finance");
    const names = await tabNames();
    expect(names).toContain("Günlük Kur");
    expect(names).not.toContain("Ödeme Talimatı");
    expect(names).not.toContain("Yevmiye Aktarımı");
  });

  it("FINANCE_APPROVE ve FINANCE_MANAGE ile sekmeler görünür", async () => {
    login(["FINANCE_VIEW", "FINANCE_APPROVE", "FINANCE_MANAGE"]);
    renderPage(<FinanceLayout />, "/finance");
    const names = await tabNames();
    expect(names).toContain("Ödeme Talimatı");
    expect(names).toContain("Yevmiye Aktarımı");
  });
});
