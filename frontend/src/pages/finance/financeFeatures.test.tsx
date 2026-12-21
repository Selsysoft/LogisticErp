// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { FINANCE_FEATURES_ANCHOR, RequireFinanceFeature } from "./financeFeatures";

vi.mock("../../api/client", async () => {
  const actual = await vi.importActual<typeof import("../../api/client")>("../../api/client");
  return { ...actual, apiGet: vi.fn() };
});

function renderGate(permissions: string[], enabled: boolean) {
  vi.mocked(apiGet).mockResolvedValue({
    allowSelfApproval: false,
    creditFeaturesEnabled: enabled,
    paymentPlanningEnabled: enabled,
  });
  useAuthStore.setState({
    me: {
      id: "u1",
      tenant: "blackrose",
      email: "patron@blackrose.test",
      fullName: "Patron",
      roles: [],
      permissions,
      landingPath: "/",
      twoFactorEnabled: false,
    },
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <RequireFinanceFeature feature="paymentPlanning">
          <div>Planlama İçeriği</div>
        </RequireFinanceFeature>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe("RequireFinanceFeature", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    useAuthStore.setState({ me: null });
  });

  it("yönetici (FINANCE_MANAGE) için Özellikler bölümüne doğrudan yönlendirme gösterir", async () => {
    renderGate(["FINANCE_VIEW", "FINANCE_MANAGE"], false);
    const link = await screen.findByRole("link", { name: "Özellikler sayfasına git" });
    expect(link.getAttribute("href")).toBe(`/finance/definitions#${FINANCE_FEATURES_ANCHOR}`);
    expect(screen.queryByText("Planlama İçeriği")).toBeNull();
  });

  it("FINANCE_MANAGE yetkisi yoksa yönlendirme düğmesi göstermez", async () => {
    renderGate(["FINANCE_VIEW"], false);
    expect(await screen.findByText(/Bu özellik firmanızda kapalı/)).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Özellikler sayfasına git" })).toBeNull();
  });

  it("özellik açıksa çocuk bileşeni gösterir", async () => {
    renderGate(["FINANCE_VIEW", "FINANCE_MANAGE"], true);
    expect(await screen.findByText("Planlama İçeriği")).toBeTruthy();
  });
});
