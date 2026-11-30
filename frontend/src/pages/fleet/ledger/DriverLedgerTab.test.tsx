// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useAuthStore } from "../../../auth/authStore";
import "../../../i18n";
import { DriverLedgerTab } from "./DriverLedgerTab";

configure({ asyncUtilTimeout: 5000 });

const downloads: string[] = [];

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: async () => ({
      summary: {
        driverId: "d1",
        driverName: "Ali Demir",
        from: "2026-11-01",
        to: "2026-11-30",
        tripCount: 0,
        totalKm: null,
        averageKmPerTrip: null,
        litersPer100Km: null,
        expenseTl: null,
        expensePerTripTl: null,
      },
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
    }),
  };
});

function renderTab(permissions: string[]) {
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
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <DriverLedgerTab driverId="d1" initialType="BONUS" />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  downloads.length = 0;
});
afterEach(cleanup);

describe("DriverLedgerTab dışa aktarım (D-27)", { timeout: 30_000 }, () => {
  it("Excel düğmesi sürücü dökümünü mevcut tür süzgeciyle ister", async () => {
    renderTab(["FLEET_VIEW", "FINANCIAL_VIEW"]);
    fireEvent.click(await screen.findByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/reports/fleet/export");
    expect(url.searchParams.get("report")).toBe("DRIVER_LEDGER");
    expect(url.searchParams.get("driverId")).toBe("d1");
    expect(url.searchParams.get("type")).toBe("BONUS");
    expect(url.searchParams.get("format")).toBe("XLSX");
    expect(name).toBe("surucu-dokumu.xlsx");
  });

  it("FINANCIAL_VIEW yokken de düğme görünür", async () => {
    renderTab(["FLEET_VIEW"]);
    expect(await screen.findByRole("button", { name: "PDF" })).toBeTruthy();
  });
});
