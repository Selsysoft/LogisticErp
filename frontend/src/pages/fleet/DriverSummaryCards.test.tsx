// @vitest-environment jsdom
import { ThemeProvider } from "@mui/material";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { theme } from "../../theme";
import { DriverSummaryCards } from "./DriverSummaryCards";

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
}));

const earnings = {
  driverId: "d1",
  driverName: "Veli",
  from: "2026-11-01",
  to: "2026-11-30",
  lines: [
    {
      currency: "TRY",
      officialSalary: 20000,
      cashSalary: 5000,
      perDiem: 1200,
      bonus: 300,
      other: 0,
      deductions: 100,
      advancesPaid: 2000,
      openAdvance: 1500,
      openDebt: 0,
      paid: 23000,
      remaining: 1400,
    },
  ],
};

function setPermissions(permissions: string[]) {
  useAuthStore.setState({
    status: "authenticated",
    me: {
      id: "u1",
      email: "a@b.test",
      fullName: "Yönetici",
      tenant: "acme",
      permissions,
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      linkedDriverId: null,
    },
  });
}

function renderCards() {
  const onSelectType = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ThemeProvider theme={theme}>
      <QueryClientProvider client={client}>
        <DriverSummaryCards driverId="d1" onSelectType={onSelectType} />
      </QueryClientProvider>
    </ThemeProvider>,
  );
  return onSelectType;
}

beforeEach(() => {
  vi.mocked(apiGet).mockResolvedValue(earnings);
});

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe("Sürücü özet kartları", () => {
  it("PAYROLL_VIEW ile maaş kartları görünür; karta tıklayınca tür süzgeci bildirilir", async () => {
    setPermissions(["FLEET_VIEW", "PAYROLL_VIEW"]);
    const onSelect = renderCards();
    expect(await screen.findByText("Resmi maaş")).toBeTruthy();
    expect(screen.getByText("Elden maaş")).toBeTruthy();
    expect(screen.getByText("20.000,00 TRY")).toBeTruthy();
    expect(vi.mocked(apiGet)).toHaveBeenCalledWith("/fleet/drivers/d1/summary");
    fireEvent.click(screen.getByRole("button", { name: /Harcırah kayıtlarını döküm/ }));
    expect(onSelect).toHaveBeenLastCalledWith("PER_DIEM");
    fireEvent.click(screen.getByRole("button", { name: /Prim kayıtlarını döküm/ }));
    expect(onSelect).toHaveBeenLastCalledWith("BONUS");
    fireEvent.click(screen.getByRole("button", { name: /Açık avans kayıtlarını döküm/ }));
    expect(onSelect).toHaveBeenLastCalledWith("DRIVER_ADVANCE");
  });

  it("PAYROLL_VIEW yoksa maaş kartları yok, diğerleri var", async () => {
    setPermissions(["FLEET_VIEW"]);
    renderCards();
    expect(await screen.findByText("Harcırah")).toBeTruthy();
    expect(screen.queryByText("Resmi maaş")).toBeNull();
    expect(screen.queryByText("Elden maaş")).toBeNull();
    expect(screen.queryByText("Kalan")).toBeNull();
  });

  it("kazanç satırı yoksa açıklama", async () => {
    setPermissions(["FLEET_VIEW"]);
    vi.mocked(apiGet).mockResolvedValue({ ...earnings, lines: [] });
    renderCards();
    expect(await screen.findByText("Bu dönemde kazanç kaydı yok.")).toBeTruthy();
  });
});
