// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let employments: unknown[] = [];
let dashboard: Record<string, unknown> = {};

const ROW = {
  id: "p1",
  fullName: "Ali Veli",
  position: "Şoför",
  companyId: "c1",
  companyName: "Alfa AŞ",
  branchId: "b1",
  branchName: "Merkez",
  hireDate: "2024-01-02",
  exitDate: null,
  status: "ACTIVE",
  nationalIdMasked: null,
  ibanMasked: null,
  hasAddress: false,
  userId: null,
  driverId: null,
  driver: true,
  accountId: null,
  missing: [],
};
const PERIOD = {
  id: "e1",
  personnelId: "p1",
  companyId: "c1",
  companyName: "Alfa AŞ",
  branchId: "b1",
  branchName: "Merkez",
  department: "Nakliye",
  startDate: "2024-01-02",
  endDate: null,
  exitReason: null,
};
const DASH_FULL = {
  asOf: "2026-11-30",
  active: 12,
  left: 3,
  onLeave: 2,
  onTrip: 5,
  available: 5,
  openAdvance: [{ currency: "TRY", amount: "1500.00" }],
  openDebt: [],
  lastPayment: {
    personnelName: "Ali Veli",
    paymentDate: "2026-11-25",
    amount: "9000",
    currency: "TRY",
  },
};

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.startsWith("/personnel?"))
      return { content: [ROW], page: 0, size: 200, totalElements: 1, totalPages: 1 };
    if (path === "/personnel/dashboard") return dashboard;
    if (path === "/personnel/p1") return ROW;
    if (path === "/personnel/p1/employments") return employments;
    if (path.startsWith("/organization/branches"))
      return {
        content: [{ id: "b1", code: "M", name: "Merkez", companyId: "c1", companyName: "Alfa AŞ" }],
      };
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return PERIOD;
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { PersonnelPage } from "./PersonnelPage";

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

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/personnel"]}>
        <PersonnelPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const openEmployment = async () => {
  fireEvent.click(await screen.findByRole("button", { name: "Ali Veli kartını aç" }));
  fireEvent.click(await screen.findByRole("tab", { name: "İstihdam dönemleri" }));
};

beforeEach(() => {
  calls.length = 0;
  employments = [PERIOD];
  dashboard = DASH_FULL;
  login(["PERSONNEL_VIEW", "PERSONNEL_EDIT", "PAYROLL_VIEW"]);
});
afterEach(cleanup);

describe("Personel panosu", () => {
  it("sayıları ve PAYROLL_VIEW ile mali alanları gösterir", async () => {
    renderPage();
    expect(await screen.findByText("Personel panosu")).toBeTruthy();
    expect(screen.getByText("12")).toBeTruthy();
    expect(screen.getByText("Müsait")).toBeTruthy();
    expect(screen.getByText("Açık avans")).toBeTruthy();
    expect(screen.getByText("1.500,00 TRY")).toBeTruthy();
    expect(screen.getByText("Açık borç")).toBeTruthy();
    expect(screen.getByText(/Ali Veli, 9\.000,00 TRY/)).toBeTruthy();
  });

  it("mali alanlar null ise avans, borç ve son ödeme hiç çizilmez", async () => {
    login(["PERSONNEL_VIEW"]);
    dashboard = { ...DASH_FULL, openAdvance: null, openDebt: null, lastPayment: null };
    renderPage();
    expect(await screen.findByText("Personel panosu")).toBeTruthy();
    expect(screen.queryByText("Açık avans")).toBeNull();
    expect(screen.queryByText("Açık borç")).toBeNull();
    expect(screen.queryByText("Son ödeme")).toBeNull();
  });

  it("pano yüklenemezse liste yine açılır", async () => {
    dashboard = undefined as unknown as Record<string, unknown>;
    renderPage();
    expect(await screen.findByRole("button", { name: "Ali Veli kartını aç" })).toBeTruthy();
  });
});

describe("İstihdam dönemleri sekmesi", () => {
  it("dönemleri listeler", async () => {
    renderPage();
    await openEmployment();
    expect(await screen.findByText("Nakliye")).toBeTruthy();
    expect(screen.getByText("Devam ediyor")).toBeTruthy();
    expect(calls.some((c) => c.path === "/personnel/p1/employments")).toBe(true);
  });

  it("boşken boş durum gösterir; düzenleme izni yoksa ekle düğmesi yok", async () => {
    login(["PERSONNEL_VIEW"]);
    employments = [];
    renderPage();
    await openEmployment();
    expect(await screen.findByText("İstihdam dönemi yok.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Dönem ekle" })).toBeNull();
  });

  it("dönem ekler: iş yeri ve başlangıç zorunlu, geçerliyse POST gider", async () => {
    renderPage();
    await openEmployment();
    fireEvent.click(await screen.findByRole("button", { name: "Dönem ekle" }));
    const dialog = await screen.findByRole("dialog", { name: "Yeni istihdam dönemi" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect((await within(dialog).findAllByText("Bu alan zorunlu.")).length).toBeGreaterThan(0);
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.mouseDown(within(dialog).getByLabelText(/İş yeri/));
    fireEvent.click(await screen.findByRole("option", { name: /Merkez/ }));
    fireEvent.change(within(dialog).getByLabelText(/Başlangıç/), {
      target: { value: "01.02.2025" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "POST" && c.path === "/personnel/p1/employments")).toBe(
        true,
      ),
    );
    const body = calls.find((c) => c.method === "POST")!.body as Record<string, unknown>;
    expect(body).toMatchObject({ branchId: "b1", startDate: "2025-02-01", endDate: null });
  });

  it("bitiş başlangıçtan önceyse hata gösterir ve göndermez", async () => {
    renderPage();
    await openEmployment();
    fireEvent.click(await screen.findByRole("button", { name: /dönemini düzenle/ }));
    const dialog = await screen.findByRole("dialog", { name: "İstihdam dönemini düzenle" });
    fireEvent.change(within(dialog).getByLabelText(/Bitiş/), { target: { value: "01.01.2023" } });
    expect(await within(dialog).findByText("Bitiş, başlangıçtan önce olamaz.")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(calls.some((c) => c.method === "PUT")).toBe(false);
  });

  it("düzenlemede PUT gider; bitiş verilince ayrılış nedeni alanı açılır", async () => {
    renderPage();
    await openEmployment();
    fireEvent.click(await screen.findByRole("button", { name: /dönemini düzenle/ }));
    const dialog = await screen.findByRole("dialog", { name: "İstihdam dönemini düzenle" });
    expect(within(dialog).queryByLabelText("Ayrılış nedeni")).toBeNull();
    fireEvent.change(within(dialog).getByLabelText(/Bitiş/), { target: { value: "31.12.2025" } });
    fireEvent.change(await within(dialog).findByLabelText("Ayrılış nedeni"), {
      target: { value: "İstifa" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "PUT" && c.path === "/personnel/employments/e1")).toBe(
        true,
      ),
    );
    expect(calls.find((c) => c.method === "PUT")!.body).toMatchObject({
      endDate: "2025-12-31",
      exitReason: "İstifa",
    });
  });
});
