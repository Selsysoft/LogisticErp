// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: string[] = [];
const ROWS = [
  {
    driverId: "d1",
    personnelId: "p1",
    fullName: "Ali Veli",
    trips: 4,
    km: 1200.5,
    revenueTl: 20000,
    marginTl: 5000,
    salaryTl: 9000,
    bonusTl: 500,
    perDiemTl: 700,
    totalPayTl: 10200,
    payPerTripTl: 2550,
    payPerKmTl: 8.5,
    payPercentOfRevenue: 51,
    revenueIncomplete: false,
    payIncomplete: false,
  },
  {
    driverId: "d2",
    personnelId: "p2",
    fullName: "Zeynep Kaya",
    trips: 1,
    km: 300,
    revenueTl: 4000,
    marginTl: 900,
    salaryTl: 3000,
    bonusTl: 0,
    perDiemTl: 0,
    totalPayTl: 3000,
    payPerTripTl: 3000,
    payPerKmTl: 10,
    payPercentOfRevenue: 75,
    revenueIncomplete: false,
    payIncomplete: false,
  },
];

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push(path);
    if (path.startsWith("/personnel/performance")) return { rows: ROWS, totals: {} };
    throw new Error(`yanıt yok ${path}`);
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { PersonnelReportPage } from "./PersonnelReportPage";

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
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <PersonnelReportPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
});
afterEach(cleanup);

describe("Personel rapor sekmesi (maaş performansı)", () => {
  it("tüm izinlerle ciro, ücret sütunları ve toplamlar görünür; REPORT_VIEW gerekmez", async () => {
    login(["PERSONNEL_VIEW", "FINANCIAL_VIEW", "PAYROLL_VIEW"]);
    renderPage();
    expect(await screen.findByText("Ali Veli", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Gelir (TL)" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Toplam ücret (TL)" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Ciroya oran (%)" })).toBeTruthy();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (2)")).toBeTruthy();
    expect(totals.getByText("5")).toBeTruthy();
    expect(totals.getByText("13.200,00")).toBeTruthy();
    expect(calls.some((c) => c.startsWith("/personnel/performance") && c.includes("from="))).toBe(
      true,
    );
  });

  it("PAYROLL_VIEW yoksa ücret sütunları, FINANCIAL_VIEW yoksa ciro ve kâr sütunları çizilmez", async () => {
    login(["PERSONNEL_VIEW"]);
    renderPage();
    expect(await screen.findByText("Ali Veli", {}, { timeout: 4000 })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Gelir (TL)" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Kâr (TL)" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Maaş (TL)" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Toplam ücret (TL)" })).toBeNull();
    expect(screen.getByRole("columnheader", { name: "Sefer" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Excel" })).toBeNull();
  });

  it("PERSONNEL_VIEW yoksa erişim yok durumu gösterir", async () => {
    login(["REPORT_VIEW"]);
    renderPage();
    expect(await screen.findByText("Görebileceğiniz bir rapor yok.")).toBeTruthy();
    expect(calls.length).toBe(0);
  });
});
