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
import { DashboardCharts } from "./DashboardCharts";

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

const KEYS = ["2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11"];

function month(key: string, revenueTl: number | null, marginTl: number | null, hasData = true) {
  return { key, hasData, revenueTl, marginTl };
}

interface Payload {
  months: ReturnType<typeof month>[] | null;
  customers: { label: string | null; revenueTl: number; other: boolean }[] | null;
  marginPercent: number | null;
  fillPercent: number | null;
}

function mockApi(payload: Partial<Payload>) {
  vi.mocked(apiGet).mockImplementation(async (...args: unknown[]) => {
    const path = String(args[0]);
    if (path === "/reports/dashboard-charts") {
      return {
        months: KEYS.map((key) => month(key, 0, 0, false)),
        customers: [],
        marginPercent: 12.5,
        fillPercent: 72.5,
        ...payload,
      };
    }
    throw new Error(`yanıt yok ${path}`);
  });
}

beforeEach(() => {
  vi.mocked(apiGet).mockReset();
});
afterEach(cleanup);

describe("Ana pano grafikleri (P11-F3, D-27)", { timeout: 20_000 }, () => {
  it("FINANCIAL_VIEW varken kâr-zarar, ciro, dağılım grafikleri ve iki gösterge tek istekle çizilir", async () => {
    mockApi({
      months: KEYS.map((key, i) => (i === 5 ? month(key, 1000, 200) : month(key, 0, 0, false))),
      customers: [
        { label: "Müşteri A", revenueTl: 700, other: false },
        { label: "Müşteri B", revenueTl: 300, other: false },
      ],
    });
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect((await screen.findByTestId("chart-bar")).textContent).toBe(KEYS.join("|"));
    expect(await screen.findByTestId("chart-line")).toBeTruthy();
    expect((await screen.findByTestId("chart-doughnut")).textContent).toBe("Müşteri A|Müşteri B");
    expect(await screen.findByText("%12,5")).toBeTruthy();
    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.getByText("Net kâr %")).toBeTruthy();
    expect(screen.getByText("Doluluk %")).toBeTruthy();
    // Üç ayrı istek yerine tek uç.
    expect(vi.mocked(apiGet)).toHaveBeenCalledTimes(1);
    expect(vi.mocked(apiGet).mock.calls[0][0]).toBe("/reports/dashboard-charts");
  });

  it("FINANCIAL_VIEW yoksa sunucu mali kısımları null verir; yalnız doluluk gösterilir", async () => {
    mockApi({ months: null, customers: null, marginPercent: null });
    login(["REPORT_VIEW", "SHIPMENT_VIEW"]);
    renderCharts();

    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.queryByTestId("chart-bar")).toBeNull();
    expect(screen.queryByTestId("chart-line")).toBeNull();
    expect(screen.queryByTestId("chart-doughnut")).toBeNull();
    expect(screen.queryByText("Net kâr %")).toBeNull();
    expect(vi.mocked(apiGet)).toHaveBeenCalledTimes(1);
  });

  it("rapor izni yoksa hiçbir şey çizilmez ve uç çağrılmaz", () => {
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();
    expect(screen.queryByRole("region", { name: "Grafikler" })).toBeNull();
    expect(vi.mocked(apiGet)).not.toHaveBeenCalled();
  });

  it("veri yoksa boş durum metni gösterilir", async () => {
    mockApi({});
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect(await screen.findByText("%72,5")).toBeTruthy();
    expect(screen.queryByTestId("chart-bar")).toBeNull();
    expect(screen.getAllByText("Bu dönem için veri yok.").length).toBe(3);
  });

  it("sunucunun Diğer dilimi çevrilmiş etiketle çizilir", async () => {
    mockApi({
      customers: [
        ...Array.from({ length: 5 }, (_, i) => ({
          label: `M${i}`,
          revenueTl: 100 - i,
          other: false,
        })),
        { label: null, revenueTl: 30, other: true },
      ],
    });
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    renderCharts();

    expect((await screen.findByTestId("chart-doughnut")).textContent).toBe("M0|M1|M2|M3|M4|Diğer");
  });

  it("yüklenirken durum metni, istek hatasında hata kutusu gösterir", async () => {
    login(["REPORT_VIEW", "SHIPMENT_VIEW", "FINANCIAL_VIEW"]);
    vi.mocked(apiGet).mockImplementation(() => new Promise(() => {}));
    renderCharts();
    expect(await screen.findByText("Grafikler yükleniyor…")).toBeTruthy();
    cleanup();
    vi.mocked(apiGet).mockRejectedValue(new Error("Sunucu yanıt vermedi"));
    renderCharts();
    expect(await screen.findByText("Sunucu yanıt vermedi")).toBeTruthy();
    expect(screen.queryByText("Grafikler yükleniyor…")).toBeNull();
  });
});
