// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { AccountReconciliation } from "./reconciliationApi";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const downloads: string[] = [];
const state = { rows: [] as AccountReconciliation[], failCreate: false };

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path === "/finance/accounts/a1/reconciliations") return state.rows;
      throw new Error(`yanıt yok ${path}`);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      if (state.failCreate && path.endsWith("/reconciliations")) {
        throw new original.ApiError(422, {
          code: "RECONCILIATION_NO_ACTIVITY",
          message: "Seçilen şirkette hareket yok.",
          details: [],
          traceId: null,
        });
      }
      return [];
    },
    apiDownload: async (path: string) => {
      downloads.push(path);
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ReconciliationSection } from "./ReconciliationSection";

const row = (extra: Partial<AccountReconciliation> = {}): AccountReconciliation => ({
  id: "r1",
  accountId: "a1",
  accountCode: "120-001",
  accountName: "Müşteri AŞ",
  companyId: "co1",
  companyTitle: "Alfa Lojistik",
  asOfDate: "2026-11-30",
  currency: "TRY",
  balance: 1500,
  balanceSide: "DEBIT",
  status: "DRAFT",
  sentAt: null,
  sentTo: null,
  responseNote: null,
  respondedAt: null,
  respondedBy: null,
  createdBy: "Ali",
  createdAt: "2026-12-01T08:00:00Z",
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
      companies: [
        {
          id: "co1",
          code: "A",
          shortName: "Alfa",
          title: "Alfa Lojistik",
          defaultCompany: true,
          active: true,
        },
        {
          id: "co2",
          code: "B",
          shortName: "Beta",
          title: "Beta Nakliyat",
          defaultCompany: false,
          active: true,
        },
      ],
    },
  });
}

function renderSection() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ReconciliationSection accountId="a1" accountEmail="muhasebe@musteri.com" />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const ALL = ["FINANCE_VIEW", "FINANCE_PAYMENT_CREATE", "FINANCIAL_VIEW"];

beforeEach(() => {
  calls.length = 0;
  downloads.length = 0;
  state.rows = [];
  state.failCreate = false;
  login(ALL);
});

afterEach(cleanup);

describe("Cari mutabakat bölümü (K8)", { timeout: 30_000 }, () => {
  it("kayıt yoksa boş durum ve ekleme düğmesi gösterir", async () => {
    renderSection();
    expect(await screen.findByText("Bu cari için mutabakat kaydı yok.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Yeni mutabakat" })).toBeTruthy();
  });

  it("listede tarih, şirket, bakiye + yön, durum ve gönderim/yanıt görünür", async () => {
    state.rows = [
      row({
        status: "DISAGREED",
        sentAt: "2026-12-01T10:00:00Z",
        sentTo: "muhasebe@musteri.com",
        respondedAt: "2026-12-02T10:00:00Z",
        respondedBy: "Cari yetkilisi",
        responseNote: "Fark var",
      }),
    ];
    renderSection();
    expect(await screen.findByText("30.11.2026")).toBeTruthy();
    expect(screen.getByText("Alfa Lojistik")).toBeTruthy();
    expect(screen.getByText(/1\.500,00 TRY · Borç/)).toBeTruthy();
    expect(screen.getByText("Mutabık değil")).toBeTruthy();
    expect(screen.getByText(/muhasebe@musteri.com/)).toBeTruthy();
    expect(screen.getByText("Fark var")).toBeTruthy();
  });

  it("yetkisiz kullanıcıda düğmeler gizlidir; yalnız FINANCE_VIEW ise PDF de yok", async () => {
    state.rows = [row({ status: "SENT", balance: null })];
    login(["FINANCE_VIEW"]);
    renderSection();
    expect(await screen.findByText("Alfa Lojistik")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /PDF/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /gönder/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /yanıtını işaretle/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Yeni mutabakat" })).toBeNull();
  });

  it("yanıt işaretleme FINANCE_PAYMENT_CREATE ile açık, FINANCIAL_VIEW'siz gönderim/PDF kapalı", async () => {
    state.rows = [row({ status: "SENT" })];
    login(["FINANCE_VIEW", "FINANCE_PAYMENT_CREATE"]);
    renderSection();
    expect(await screen.findByRole("button", { name: /yanıtını işaretle/ })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /PDF/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /mutabakat gönder/ })).toBeNull();
  });

  it("PDF indirir", async () => {
    state.rows = [row()];
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: /PDF indir/ }));
    await waitFor(() => expect(downloads).toEqual(["/finance/reconciliations/r1/pdf"]));
  });

  it("yeni mutabakat: şirket ve tarihle oluşturur; hata iletisi gösterilir", async () => {
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: "Yeni mutabakat" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Bakiye tarihi/), {
      target: { value: "30.11.2026" },
    });
    state.failCreate = true;
    fireEvent.click(within(dialog).getByRole("button", { name: "Oluştur" }));
    expect(await within(dialog).findByText("Seçilen şirkette hareket yok.")).toBeTruthy();
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/finance/accounts/a1/reconciliations");
    expect(post?.body).toMatchObject({ companyId: "co1", asOfDate: "2026-11-30" });
  });

  it("gönder: e-posta alanı carinin e-postasıyla gelir", async () => {
    state.rows = [row()];
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: /mutabakat gönder/ }));
    const dialog = await screen.findByRole("dialog");
    const email = within(dialog).getByLabelText("E-posta") as HTMLInputElement;
    expect(email.value).toBe("muhasebe@musteri.com");
    fireEvent.click(within(dialog).getByRole("button", { name: "Gönder" }));
    await waitFor(() =>
      expect(calls.find((c) => c.path === "/finance/reconciliations/r1/send")?.body).toEqual({
        email: "muhasebe@musteri.com",
      }),
    );
  });

  it("yanıt: mutabık değilse not zorunlu; notla gönderilir", async () => {
    state.rows = [row({ status: "SENT" })];
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: /yanıtını işaretle/ }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("radio", { name: "Mutabık değil" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Mutabık değilse not zorunludur.")).toBeTruthy();
    expect(calls.some((c) => c.path.endsWith("/response"))).toBe(false);
    fireEvent.change(within(dialog).getByLabelText(/Not/), { target: { value: "Fark var" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.find((c) => c.path === "/finance/reconciliations/r1/response")?.body).toEqual({
        status: "DISAGREED",
        note: "Fark var",
      }),
    );
  });

  it("yanıt: mutabıkta not olmadan gönderilir", async () => {
    state.rows = [row({ status: "SENT" })];
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: /yanıtını işaretle/ }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.find((c) => c.path === "/finance/reconciliations/r1/response")?.body).toEqual({
        status: "AGREED",
      }),
    );
  });
});
