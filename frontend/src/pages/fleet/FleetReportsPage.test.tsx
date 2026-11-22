// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return [];
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { FleetReportsPage } from "./FleetReportsPage";

function renderWith(permissions: string[]) {
  calls.length = 0;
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
      <FleetReportsPage />
    </QueryClientProvider>,
  );
}

afterEach(cleanup);

describe("Araç maliyet raporu (P5-B1)", () => {
  it("mali görme izni yoksa raporu istemez, yetki uyarısı gösterir", async () => {
    renderWith(["FLEET_VIEW"]);
    expect(await screen.findByText("Yetkiniz yok")).toBeTruthy();
    expect(calls.some((path) => path.startsWith("/fleet/reports/vehicle-costs"))).toBe(false);
  });

  it("mali görme izniyle raporu ister", async () => {
    renderWith(["FLEET_VIEW", "FINANCIAL_VIEW"]);
    await waitFor(() =>
      expect(calls.some((path) => path.startsWith("/fleet/reports/vehicle-costs"))).toBe(true),
    );
  });
});
