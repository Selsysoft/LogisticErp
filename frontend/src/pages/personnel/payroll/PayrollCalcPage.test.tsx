// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { ApiError } from "../../../api/client";
import { RequirePermission } from "../../../auth/guards";
import { useAuthStore } from "../../../auth/authStore";
import { PayrollCalcPage } from "./PayrollCalcPage";

vi.setConfig({ testTimeout: 30000 });

interface Call {
  method: string;
  path: string;
  body?: unknown;
  headers?: Record<string, string>;
}
const calls: Call[] = [];
let rows: Record<string, unknown>[] = [];
let accrueGate: Promise<void> = Promise.resolve();
let payFailures: unknown[] = [];

const BASE = {
  position: "Sürücü",
  branchId: "b1",
  period: "2026-11",
  currency: null,
  officialAccrualId: null,
  cashAccrualId: null,
  official: null,
  cash: null,
  leaveDays: 0,
  deduction: 0,
  carry: 0,
  advanceOffset: 0,
  debtOffset: 0,
  bonus: 0,
  paid: 0,
  remaining: 0,
  openAdvance: 0,
  openDebt: 0,
  driver: false,
  officialStatus: "NOT_ACCRUED",
  cashStatus: "NOT_ACCRUED",
  status: "NOT_ACCRUED",
};
const ALI = { ...BASE, personnelId: "p1", fullName: "Ali Veli" };
const ZEYNEP = { ...BASE, personnelId: "p2", fullName: "Zeynep Kaya" };
const NODEF = { ...BASE, personnelId: "p4", fullName: "Can Tanımsız" };
const MEHMET = {
  ...BASE,
  personnelId: "p3",
  fullName: "Mehmet Kaya",
  driver: true,
  currency: "TRY",
  officialAccrualId: "acc-o",
  cashAccrualId: "acc-c",
  official: 20000,
  cash: 5000,
  leaveDays: 2,
  deduction: 300,
  remaining: 24700,
  openAdvance: 800,
  openDebt: 500,
  officialStatus: "OPEN",
  cashStatus: "OPEN",
  status: "ACCRUED",
};

const DEFINITIONS = [
  { personnelId: "p1", fullName: "Ali Veli", officialNet: 20000, cashNet: 5000, currency: "TRY" },
  { personnelId: "p2", fullName: "Zeynep Kaya", officialNet: 18000, cashNet: 2000.5 },
  { personnelId: "p3", fullName: "Mehmet Kaya", officialNet: 20000, cashNet: 5000 },
  { personnelId: "p4", fullName: "Can Tanımsız", officialNet: null, cashNet: null },
];
const FUNDS = [
  { id: "f1", name: "Merkez Kasa", kind: "CASH", currency: "TRY", companyId: "c1", active: true },
  { id: "f2", name: "Döviz Bankası", kind: "BANK", currency: "USD", companyId: "c1", active: true },
  { id: "f3", name: "Kapalı Kasa", kind: "CASH", currency: "TRY", companyId: "c1", active: false },
];

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.startsWith("/personnel/payroll?")) return rows;
    if (path.startsWith("/personnel/salary-definitions?")) {
      return { content: DEFINITIONS, page: 0, size: 500, totalElements: 4, totalPages: 1 };
    }
    if (path.startsWith("/finance/funds")) return FUNDS;
    if (path.startsWith("/organization/branches")) {
      return { content: [{ id: "b1", companyId: "c1", name: "Merkez" }], totalElements: 1 };
    }
    if (path === "/personnel/p3") return { id: "p3", driverId: "d3" };
    if (path.startsWith("/personnel/payroll/offset-hints?")) {
      return path.includes("personnelId=p3")
        ? HINTS
        : { period: "2026-11", advances: [], standingDeductions: [] };
    }
    if (path.startsWith("/fleet/advance-requests?")) {
      return {
        content: [
          {
            id: "a1",
            requestNo: "AV-7",
            amount: 800,
            currency: "TRY",
            paidAt: "2026-11-05T10:00:00Z",
            status: "PAID",
          },
        ],
        totalElements: 1,
      };
    }
    throw new Error(`beklenmeyen GET ${path}`);
  },
  apiRequest: async (
    method: string,
    path: string,
    body?: unknown,
    headers?: Record<string, string>,
  ) => {
    calls.push({ method, path, body, headers });
    if (path === "/personnel/payroll/accruals") {
      await accrueGate;
      return [];
    }
    if (path === "/personnel/payroll/payments") {
      const failure = payFailures.shift();
      if (failure) throw failure;
      return { id: "pay-1", paidAmount: 4100, currency: "TRY", status: "POSTED" };
    }
    throw new Error(`beklenmeyen ${method} ${path}`);
  },
  apiUpload: async (path: string) => {
    calls.push({ method: "UPLOAD", path });
    return { id: "file-1" };
  },
}));

function setPermissions(permissions: string[]) {
  useAuthStore.setState({
    me: {
      id: "u",
      permissions,
      companies: [{ id: "c1", shortName: "Alfa" }],
      branches: [],
    } as never,
  });
}

function renderPage(ui = <PayrollCalcPage />) {
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={["/personnel/payroll?donem=2026-11"]}>{ui}</MemoryRouter>
    </QueryClientProvider>,
  );
}

/** K9: AV-7 taksitli; bu dönem 300 vadeli. Nafaka bilgisi (hesaba girmez). */
const HINTS = {
  period: "2026-11",
  advances: [
    {
      advanceId: "a1",
      requestNo: "AV-7",
      currency: "TRY",
      amount: "800",
      open: "800",
      planned: true,
      suggested: "300",
      nextPeriod: "2026-11",
    },
  ],
  standingDeductions: [
    {
      id: "s1",
      personnelId: "p3",
      kind: "ALIMONY",
      monthlyAmount: "1500",
      currency: "TRY",
      fileNo: "2025/77",
      description: null,
      startPeriod: null,
      endPeriod: null,
      active: true,
      updatedBy: null,
      updatedAt: null,
    },
  ],
};

const posts = (path: string) => calls.filter((c) => c.method === "POST" && c.path === path);

beforeEach(() => {
  calls.length = 0;
  rows = [ALI, ZEYNEP, MEHMET, NODEF];
  accrueGate = Promise.resolve();
  payFailures = [];
  setPermissions(["PAYROLL_VIEW", "PAYROLL_MANAGE", "PERSONNEL_VIEW"]);
});
afterEach(cleanup);

describe("Maaş hesapla ve ödeme (P8-F2)", () => {
  it("dönem listesini Ana/Ek ödeme sütunlarıyla gösterir; brüt/SGK/vergi yok", async () => {
    renderPage();
    expect(await screen.findByRole("heading", { level: 1, name: "Maaş hesapla" })).toBeTruthy();
    const table = await screen.findByRole("table");
    const headers = within(table)
      .getAllByRole("columnheader")
      .map((cell) => cell.textContent);
    expect(headers).toEqual(
      expect.arrayContaining([
        "Personel",
        "Ana ödeme",
        "Ek ödeme",
        "Kesinti",
        "Avans mahsubu",
        "Prim",
        "Ödenen",
        "Kalan",
        "Durum",
      ]),
    );
    expect(headers.join(" ")).not.toMatch(/Brüt|SGK|Vergi/);
    expect((await screen.findAllByText("20.000,00 TRY")).length).toBeGreaterThan(0);
    expect(screen.getByText("2 gün izin")).toBeTruthy();
    expect(screen.getAllByText("Hesaplanmadı").length).toBeGreaterThan(0);
    expect(calls.some((c) => c.path === "/personnel/payroll?period=2026-11")).toBe(true);
  });

  it("durum süzgeci sayılarla listeyi daraltır; arama sunucuya gider", async () => {
    renderPage();
    await screen.findByText("Mehmet Kaya");
    fireEvent.click(screen.getByRole("button", { name: "Ödenmedi (1)" }));
    expect(screen.queryByText("Ali Veli")).toBeNull();
    expect(screen.getByText("Mehmet Kaya")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Personel ara"), { target: { value: "meh" } });
    await waitFor(() =>
      expect(calls.some((c) => c.path === "/personnel/payroll?period=2026-11&search=meh")).toBe(
        true,
      ),
    );
  });

  it("Maaş hesapla: seçim sayısı ve toplam anında; Gönder çift tıklamada tek istek", async () => {
    let release = () => {};
    accrueGate = new Promise<void>((resolve) => (release = resolve));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Maaş hesapla" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş hesapla" });
    const ali = await within(dialog).findByRole("checkbox", { name: "Ali Veli seç" });
    expect(within(dialog).queryByRole("checkbox", { name: "Mehmet Kaya seç" })).toBeNull();
    expect(
      (within(dialog).getByRole("checkbox", { name: "Can Tanımsız seç" }) as HTMLInputElement)
        .disabled,
    ).toBe(true);
    expect(within(dialog).getByText("Maaş tanımı yok")).toBeTruthy();
    expect(within(dialog).getByText("0 personel seçili")).toBeTruthy();

    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Tümünü seç" }));
    expect(within(dialog).getByText("2 personel seçili")).toBeTruthy();
    expect(within(dialog).getByTestId("accrue-total-official").textContent).toBe("38.000,00");
    expect(within(dialog).getByTestId("accrue-total-cash").textContent).toBe("7.000,50");
    expect(within(dialog).getByTestId("accrue-total").textContent).toBe("45.000,50");

    fireEvent.click(ali);
    expect(within(dialog).getByText("1 personel seçili")).toBeTruthy();
    expect(within(dialog).getByTestId("accrue-total").textContent).toBe("20.000,50");

    const submit = within(dialog).getByRole("button", { name: "Gönder" });
    fireEvent.click(submit);
    fireEvent.click(submit);
    await waitFor(() => expect((submit as HTMLButtonElement).disabled).toBe(true));
    expect(posts("/personnel/payroll/accruals")).toHaveLength(1);
    expect(posts("/personnel/payroll/accruals")[0].body).toEqual({
      period: "2026-11",
      personnelIds: ["p2"],
    });
    release();
    expect(await screen.findByText("1 personel için maaş hesaplandı.")).toBeTruthy();
  });

  it("Ek ödeme: avans/borç mahsubu, prim, dekont; aynı işlem anahtarı", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mehmet Kaya öde" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş öde — Mehmet Kaya" });
    await within(dialog).findByRole("option", { name: "Merkez Kasa (TRY)" });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Ek ödeme" }));
    fireEvent.change(within(dialog).getByLabelText(/^Banka.kasa/), { target: { value: "f1" } });
    expect(within(dialog).queryByRole("option", { name: /Kapalı Kasa/ })).toBeNull();
    fireEvent.change(await within(dialog).findByLabelText("AV-7 mahsup tutarı"), {
      target: { value: "500" },
    });
    fireEvent.change(within(dialog).getByLabelText("Borç mahsubu"), { target: { value: "200" } });
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Prim ekle" }));
    fireEvent.change(within(dialog).getByLabelText("Prim tutarı"), { target: { value: "100" } });
    // 5000 − 300 kesinti − 700 mahsup + 100 prim
    expect(within(dialog).getByTestId("pay-payout").textContent).toBe("4.100,00 TRY");
    const file = new File(["x"], "dekont.pdf", { type: "application/pdf" });
    fireEvent.change(within(dialog).getByLabelText("Dekont"), { target: { files: [file] } });

    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(posts("/personnel/payroll/payments")).toHaveLength(1));
    const call = posts("/personnel/payroll/payments")[0];
    expect(call.body).toMatchObject({
      personnelId: "p3",
      period: "2026-11",
      part: "CASH",
      fundAccountId: "f1",
      advances: [{ advanceId: "a1", amount: 500 }],
      debtOffset: 200,
      bonus: { amount: 100 },
      confirmWarnings: false,
    });
    expect(call.headers?.["Idempotency-Key"]).toBeTruthy();
    await waitFor(() =>
      expect(
        calls.some(
          (c) =>
            c.method === "UPLOAD" && c.path === "/files?ownerType=SALARY_PAYMENT&ownerId=pay-1",
        ),
      ).toBe(true),
    );
    expect(await screen.findByText("Ödeme kaydedildi.")).toBeTruthy();
  });

  it("K9: taksit önerisi tek tıkla yazılır; sürekli kesinti bilgi olarak görünür", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mehmet Kaya öde" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş öde — Mehmet Kaya" });
    expect(await within(dialog).findByText("Sürekli kesinti bilgisi (hesaba girmez)")).toBeTruthy();
    expect(within(dialog).getByText("Nafaka · 1.500,00 TRY · 2025/77")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("radio", { name: "Ek ödeme" }));
    expect(await within(dialog).findByText("Taksit önerisi: 300,00 TRY (AV-7)")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Önerilen taksitleri yaz" }));
    expect((within(dialog).getByLabelText("AV-7 mahsup tutarı") as HTMLInputElement).value).toBe(
      "300.00",
    );
  });

  it("Ana ödemede mahsup alanı yok; çapraz kurda kur istenir", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mehmet Kaya öde" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş öde — Mehmet Kaya" });
    await within(dialog).findByRole("option", { name: "Merkez Kasa (TRY)" });
    expect(
      (within(dialog).getByRole("radio", { name: "Ana ödeme" }) as HTMLInputElement).checked,
    ).toBe(true);
    expect(within(dialog).queryByLabelText("Borç mahsubu")).toBeNull();
    expect(within(dialog).getByText("Avans ve borç yalnız Ek ödemeden düşülür.")).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/^Banka.kasa/), { target: { value: "f2" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    expect(await within(dialog).findByText("Geçerli bir kur girin.")).toBeTruthy();
    expect(posts("/personnel/payroll/payments")).toHaveLength(0);
    fireEvent.change(within(dialog).getByLabelText("Kur (1 USD = ? TRY)"), {
      target: { value: "40" },
    });
    expect(within(dialog).getByTestId("pay-payout").textContent).toBe("20.000,00 TRY");
    expect(within(dialog).getByTestId("pay-payout-fund").textContent).toBe("500,00 USD");
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(posts("/personnel/payroll/payments")).toHaveLength(1));
    const body = posts("/personnel/payroll/payments")[0].body as Record<string, unknown>;
    expect(body).toMatchObject({ part: "OFFICIAL", fundAccountId: "f2", exchangeRate: 40 });
    expect(body.advances).toBeUndefined();
    expect(body.debtOffset).toBeUndefined();
  });

  it("ikinci prim uyarısı onaylanınca aynı anahtarla yeniden gönderir", async () => {
    payFailures = [
      new ApiError(422, {
        code: "SALARY_BONUS_DUPLICATE",
        message: "Bu personele bu dönem ve sefer için prim zaten yazılmış.",
      } as never),
    ];
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mehmet Kaya öde" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş öde — Mehmet Kaya" });
    await within(dialog).findByRole("option", { name: "Merkez Kasa (TRY)" });
    fireEvent.change(within(dialog).getByLabelText(/^Banka.kasa/), { target: { value: "f1" } });
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Prim ekle" }));
    fireEvent.change(within(dialog).getByLabelText("Prim tutarı"), { target: { value: "250" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    fireEvent.click(await within(dialog).findByRole("button", { name: "Yine de ekle" }));
    await waitFor(() => expect(posts("/personnel/payroll/payments")).toHaveLength(2));
    const [first, second] = posts("/personnel/payroll/payments");
    expect((second.body as Record<string, unknown>).confirmWarnings).toBe(true);
    expect(second.headers?.["Idempotency-Key"]).toBe(first.headers?.["Idempotency-Key"]);
    expect(await screen.findByText("Ödeme kaydedildi.")).toBeTruthy();
  });

  it("sunucu hatasını diyalogda gösterir", async () => {
    payFailures = [
      new ApiError(422, {
        code: "SALARY_OFFSET_EXCEEDS_CASH",
        message: "Avans ve borç mahsubu Ek ödemenin kalanını aşıyor.",
      } as never),
    ];
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mehmet Kaya öde" }));
    const dialog = await screen.findByRole("dialog", { name: "Maaş öde — Mehmet Kaya" });
    await within(dialog).findByRole("option", { name: "Merkez Kasa (TRY)" });
    fireEvent.change(within(dialog).getByLabelText(/^Banka.kasa/), { target: { value: "f1" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    expect(
      await within(dialog).findByText("Avans ve borç mahsubu Ek ödemenin kalanını aşıyor."),
    ).toBeTruthy();
  });

  it("PAYROLL_MANAGE yoksa işlem düğmeleri yok", async () => {
    setPermissions(["PAYROLL_VIEW"]);
    renderPage();
    await screen.findByText("Mehmet Kaya");
    expect(screen.queryByRole("button", { name: "Maaş hesapla" })).toBeNull();
    expect(screen.queryByRole("button", { name: /öde$/ })).toBeNull();
    expect(screen.getByText(/Maaş yönetimi izni gerekir/)).toBeTruthy();
  });

  it("PAYROLL_VIEW yoksa rota açılmaz ve liste istenmez", async () => {
    setPermissions(["PERSONNEL_VIEW"]);
    renderPage(
      <RequirePermission permission="PAYROLL_VIEW">
        <PayrollCalcPage />
      </RequirePermission>,
    );
    expect(await screen.findByText("Yetkiniz yok")).toBeTruthy();
    expect(calls.some((c) => c.path.startsWith("/personnel/payroll"))).toBe(false);
  });

  it("boş dönemde boş durum ve hesaplama düğmesi", async () => {
    rows = [];
    renderPage();
    expect(await screen.findByText("Henüz maaş hesabı yok.")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Maaş hesapla" }).length).toBe(2);
  });
});
