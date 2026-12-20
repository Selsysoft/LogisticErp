// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import type { DriverReconciliation } from "../selfservice/types";
import { ReconciliationQueue } from "./ReconciliationQueue";

vi.setConfig({ testTimeout: 30_000 });

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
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
      companies: [],
    },
  });
}

const disputed: DriverReconciliation = {
  driverId: "d1",
  driverName: "Ali Şoför",
  state: "DISPUTED",
  at: "2026-12-20T09:00:00Z",
  note: "Son avans iade edildi",
  balances: [],
  events: [],
};

function renderQueue() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ReconciliationQueue />
    </QueryClientProvider>,
  );
}

describe("Ayrılış mutabakatı kuyruğu", () => {
  it("itiraz gerekçesini ve Filo Müdürüne yeniden iste düğmesini gösterir", async () => {
    login(["FLEET_VIEW", "FLEET_EDIT"]);
    vi.mocked(apiGet).mockResolvedValue([disputed]);
    renderQueue();

    expect(await screen.findByText("Son avans iade edildi")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Düzeltildi, yeniden iste" })).toBeTruthy();
  });

  it("yalnız görüntüleme izninde yeniden isteme yok", async () => {
    login(["FLEET_VIEW"]);
    vi.mocked(apiGet).mockResolvedValue([disputed]);
    renderQueue();

    expect(await screen.findByText("Ali Şoför")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Düzeltildi, yeniden iste" })).toBeNull();
  });
});
