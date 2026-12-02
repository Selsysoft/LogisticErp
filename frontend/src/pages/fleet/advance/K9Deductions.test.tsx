// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown; headers?: unknown }[] = [];
let deductions: unknown[] = [];

const PLAN = {
  advanceId: "a1",
  requestNo: "AV-7",
  amount: "5000.0000",
  currency: "USD",
  used: "800.0000",
  open: "4200.0000",
  installments: [
    { seqNo: 1, period: "2026-10", amount: "800", covered: "800", state: "PAID", settled: false },
    { seqNo: 2, period: "2026-11", amount: "800", covered: "0", state: "OPEN", settled: false },
  ],
};

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path === "/fleet/advance-requests/a1/installments") return PLAN;
    if (path === "/fleet/drivers/d1/deductions") return deductions;
    if (path.startsWith("/organization/branches"))
      return { content: [{ id: "b1", code: "M", name: "Merkez", companyId: "c1" }] };
    if (path.startsWith("/finance/funds"))
      return [
        { id: "f1", name: "Kasa", currency: "TRY", active: true, companyId: "c1", kind: "CASH" },
      ];
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown, headers?: unknown) => {
    calls.push({ method, path, body, headers });
    return PLAN;
  },
}));

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { Driver } from "../types";
import { DriverDeductionsSection } from "./DriverDeductionsSection";
import { InstallmentPlanDialog } from "./InstallmentPlanDialog";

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

function wrap(node: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
}

const DRIVER = { id: "d1", fullName: "Ali Veli", status: "ACTIVE", branchId: "b1" } as Driver;

beforeEach(() => {
  calls.length = 0;
  deductions = [];
  login(["FINANCE_PAYMENT_CREATE", "FINANCE_APPROVE", "PAYROLL_MANAGE", "FINANCIAL_VIEW"]);
});
afterEach(cleanup);

describe("Taksit planı diyaloğu", () => {
  it("taksitleri ve özeti gösterir, kalan tutarı yeni planla ve erken kapamayla gönderir", async () => {
    wrap(<InstallmentPlanDialog advanceId="a1" requestNo="AV-7" canEdit onClose={() => {}} />);
    const dialog = await screen.findByRole("dialog", { name: "Taksit planı · AV-7" });
    expect(await within(dialog).findByText(/kalan 4\.200,00 USD/)).toBeTruthy();
    expect(within(dialog).getByText("Kapandı")).toBeTruthy();
    expect(within(dialog).getByText("Açık")).toBeTruthy();

    fireEvent.change(within(dialog).getByLabelText(/Başlangıç dönemi/), {
      target: { value: "2026-12" },
    });
    fireEvent.change(within(dialog).getByLabelText(/Taksit sayısı/), { target: { value: "4" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Planı kaydet" }));
    await waitFor(() =>
      expect(
        calls.find(
          (c) => c.method === "PUT" && c.path === "/fleet/advance-requests/a1/installments",
        )?.body,
      ).toEqual({ startPeriod: "2026-12", count: 4 }),
    );
    expect(await within(dialog).findByText("Taksit planı kaydedildi.")).toBeTruthy();

    fireEvent.change(within(dialog).getByLabelText(/Kapama dönemi/), {
      target: { value: "2027-01" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Erken kapat" }));
    await waitFor(() =>
      expect(
        calls.find(
          (c) =>
            c.method === "POST" && c.path === "/fleet/advance-requests/a1/installments/close-early",
        )?.body,
      ).toEqual({ period: "2027-01" }),
    );
  });

  it("geçersiz taksit sayısında göndermez; düzenleme izni yoksa form yok", async () => {
    const view = wrap(
      <InstallmentPlanDialog advanceId="a1" requestNo="AV-7" canEdit onClose={() => {}} />,
    );
    const dialog = await screen.findByRole("dialog");
    await within(dialog).findByText(/kalan 4.200/);
    fireEvent.change(within(dialog).getByLabelText(/Taksit sayısı/), { target: { value: "0" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Planı kaydet" }));
    expect(await within(dialog).findByText("1 ile 60 arasında bir sayı girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "PUT")).toBe(false);
    view.unmount();

    wrap(
      <InstallmentPlanDialog advanceId="a1" requestNo="AV-7" canEdit={false} onClose={() => {}} />,
    );
    const readOnly = await screen.findByRole("dialog");
    await within(readOnly).findByText(/kalan 4.200/);
    expect(within(readOnly).queryByRole("button", { name: "Planı kaydet" })).toBeNull();
  });
});

describe("Sürücü kesintileri", () => {
  it("boş durumdan haciz kaydı açar; tutar ve açıklama zorunlu, işlem anahtarı gider", async () => {
    wrap(<DriverDeductionsSection driver={DRIVER} />);
    expect(await screen.findByText("Kesinti kaydı yok.")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Kesinti kaydet" })[0]);
    const dialog = await screen.findByRole("dialog", { name: "Sürücü kesintisi · Ali Veli" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Sıfırdan büyük bir tutar girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);

    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "2500" } });
    fireEvent.change(within(dialog).getByLabelText(/^Açıklama/), {
      target: { value: "İcra dairesine ödeme" },
    });
    fireEvent.change(within(dialog).getByLabelText(/Dosya no/), { target: { value: "2026/1" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => {
      const call = calls.find(
        (c) => c.method === "POST" && c.path === "/fleet/drivers/d1/deductions",
      );
      expect(call?.body).toMatchObject({
        kind: "GARNISHMENT",
        money: { amount: "2500", currency: "TRY" },
        description: "İcra dairesine ödeme",
        fileNo: "2026/1",
        fundAccountId: null,
      });
      expect(call?.headers).toHaveProperty("Idempotency-Key");
    });
  });

  it("kayıtlı kesintiyi tarih ve gerekçeyle iptal eder", async () => {
    deductions = [
      {
        id: "x1",
        driverId: "d1",
        kind: "GARNISHMENT",
        amount: "2500",
        currency: "TRY",
        date: "2026-11-20",
        description: "İcra",
        fileNo: "2026/1",
        fundAccountId: "f1",
        settlementId: "s1",
        status: "POSTED",
        reversedOn: null,
        reverseReason: null,
        createdBy: null,
        createdAt: null,
      },
    ];
    wrap(<DriverDeductionsSection driver={DRIVER} />);
    const region = await screen.findByRole("region", { name: "Sürücü kesintileri" });
    expect(within(region).getByText("İcra · 2026/1")).toBeTruthy();
    expect(within(region).getByText("Ödendi")).toBeTruthy();
    fireEvent.click(
      within(region).getByRole("button", { name: "20.11.2026 tarihli kesintiyi iptal et" }),
    );
    const dialog = await screen.findByRole("dialog", { name: "Kesinti iptali" });
    fireEvent.change(within(dialog).getByLabelText("Gerekçe"), { target: { value: "Hatalı" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(
        calls.find((c) => c.method === "POST" && c.path === "/fleet/driver-deductions/x1/reverse")
          ?.body,
      ).toMatchObject({ reason: "Hatalı" }),
    );
  });

  it("yazma izni yoksa ekleme ve iptal düğmesi yok", async () => {
    login(["FLEET_EDIT"]);
    wrap(<DriverDeductionsSection driver={DRIVER} />);
    expect(await screen.findByText("Kesinti kaydı yok.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Kesinti kaydet" })).toBeNull();
  });
});
