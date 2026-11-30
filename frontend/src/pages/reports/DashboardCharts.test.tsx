// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
}));
// jsdom'da canvas yok: grafik bileşeni türü ve etiketleriyle yer tutucuya çevrilir.
vi.mock("../../zto/components/ZtoChart", () => ({
  default: ({
    type,
    ariaLabel,
    data,
  }: {
    type: string;
    ariaLabel: string;
    data: { labels: string[] };
  }) => (
    <div data-testid={`chart-${type}`} aria-label={ariaLabel}>
      {data.labels.join("|")}
    </div>
  ),
}));

import "../../i18n";
import { apiGet } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { DashboardCharts, lastMonths } from "./DashboardCharts";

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

function renderCharts() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <DashboardCharts />
    </QueryClientProvider>,
  );
}

function mockApi(monthRows: unknown[], customerRows: unknown[]) {
  vi.mocked(apiGet).mockImplementation(async (...args: unknown[]) => {
    const path = String(args[0]);
    if (path.startsWith("/reports/kpi")) return { averageFillPercent: 72.5 };
    if (path.includes("group=MONTH")) {
      return { rows: monthRows, revenueTl: 0, marginTl: 0, marginPercent: 12.5 };
    }
    if (path.includes("group=CUSTOMER")) {
      return { rows: customerRows, revenueTl: 0, marginTl: 0, marginPercent: null };
    }
    throw new Error(`yanıt yok ${path}`);
  });
}

beforeEach(() => {
  vi.mocked(apiGet).mockReset();
});
afterEach(cleanup);

describe("Ana pano grafikleri (P11-F3)", { timeout: 20_000 }, () => {
  it("son 6 ay anahtarları ve aralık", () => {
    const { keys, from, to } = lastMonths(new Date(2026, 10, 30));
    expect(keys).toEqual(["2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11"]);
    expect(from).toBe("2026-06-01");
    expect(to).toBe("2026-11-30");
  });

  it("FINANCIAL_VIEW varken kâr-zarar, ciro, dağılım grafikleri ve iki gösterge çizilir", async () => {
    const key = lastMonths(new Date()).keys[5];
    mockApi(
      [{ key, label: key, revenueTl: 1000, costTl: 800, marginTl: 200, marginPercent: 20 }],
      [
        { key: "a", label: "Müşteri A", revenueTl: 700, costTl: 0, marginTl: 0 },
        { key: "b", label: "Müşteri B", revenueTl: 300, costTl: 0, marginTl: 0 },
      ],
    );
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect(await screen.findByTestId("chart-bar")).toBeTruthy();
    expect(await screen.findByTestId("chart-line")).toBeTruthy();
    expect((await screen.findByTestId("chart-doughnut")).textContent).toBe("Müşteri A|Müşteri B");
    expect(await screen.findByText("%12,5")).toBeTruthy();
    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.getByText("Net kâr %")).toBeTruthy();
    expect(screen.getByText("Doluluk %")).toBeTruthy();
  });

  it("FINANCIAL_VIEW yoksa mali grafikler ve uçlar yok; yalnız doluluk gösterilir", async () => {
    mockApi([], []);
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderCharts();

    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.queryByTestId("chart-bar")).toBeNull();
    expect(screen.queryByTestId("chart-line")).toBeNull();
    expect(screen.queryByTestId("chart-doughnut")).toBeNull();
    expect(screen.queryByText("Net kâr %")).toBeNull();
    const calls = vi.mocked(apiGet).mock.calls.map((c) => String(c[0]));
    expect(calls.some((c) => c.startsWith("/reports/profit-tonnage"))).toBe(false);
  });

  it("rapor izni yoksa hiçbir şey çizilmez ve uç çağrılmaz", () => {
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();
    expect(screen.queryByRole("region", { name: "Grafikler" })).toBeNull();
    expect(vi.mocked(apiGet)).not.toHaveBeenCalled();
  });

  it("veri yoksa boş durum metni gösterilir", async () => {
    mockApi([], []);
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.queryByTestId("chart-bar")).toBeNull();
    expect(screen.getAllByText("Bu dönem için veri yok.").length).toBe(3);
  });

  it("5'ten fazla müşteri 'Diğer' diliminde toplanır", async () => {
    const customers = Array.from({ length: 7 }, (_, i) => ({
      key: `c${i}`,
      label: `M${i}`,
      revenueTl: 100 - i,
      costTl: 0,
      marginTl: 0,
    }));
    mockApi([], customers);
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect((await screen.findByTestId("chart-doughnut")).textContent).toBe("M0|M1|M2|M3|M4|Diğer");
  });
});
