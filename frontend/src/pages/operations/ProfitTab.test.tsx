// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

let tour: unknown = undefined;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const get = async (path: string): Promise<unknown> => {
    if (path.endsWith("/profit")) {
      return {
        shipmentId: "s1",
        revenueTl: 500000,
        costTl: 130000,
        marginTl: 370000,
        marginPercent: 74,
        invoiced: true,
        costBreakdown: [
          { kind: "FUEL", costTl: 30000 },
          { kind: "DRIVER_ENTITLEMENT", costTl: 100000 },
        ],
      };
    }
    if (path.endsWith("/costs")) {
      return [
        {
          id: "c1",
          kind: "FUEL",
          money: { amount: "30000", currency: "TRY" },
          tlAmount: 30000,
          description: "Mazot",
          accountName: null,
          vehicleExpenseId: null,
          costDate: "2026-11-01",
        },
      ];
    }
    if (path.includes("/by-shipment/")) return tour;
    return {};
  };
  return { ...original, apiGet: get };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ProfitTab } from "./ProfitTab";
import type { Shipment } from "./types";

function renderTab(shipment: Partial<Shipment> = { id: "s1" }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProfitTab shipment={shipment as Shipment} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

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

beforeEach(() => {
  tour = undefined;
  login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("sefer kârlılığı sekmesi (2026-12-03)", { timeout: 30_000 }, () => {
  it("şoför hak edişini gider kırılımında, işlenen giderleri tabloda gösterir", async () => {
    renderTab();
    expect(await screen.findByText(/Şoför hak edişi \(sefer ücreti/)).toBeTruthy();
    expect(await screen.findByText("Mazot")).toBeTruthy();
    expect(await screen.findByText(/bir tura \(Sefer Hesabı\) bağlı değil/)).toBeTruthy();
  });

  it("DA-20b P5: araçlı seferde filo düzenleme izniyle Yakıt ekle düğmesi", async () => {
    const legs = [{ id: "l1", vehicleId: "v1", vehiclePlate: "34 AB 1", driverId: "d1" }];
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW", "FLEET_EDIT"]);
    renderTab({ id: "s1", legs } as unknown as Partial<Shipment>);
    expect(await screen.findByRole("button", { name: "Yakıt ekle" })).toBeTruthy();
    cleanup();
    login(["SHIPMENT_VIEW", "FINANCIAL_VIEW", "FLEET_VIEW"]);
    renderTab({ id: "s1", legs } as unknown as Partial<Shipment>);
    expect(await screen.findByText("Mazot")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Yakıt ekle" })).toBeNull();
  });

  it("mali izin yoksa yalnız bilgi notu", async () => {
    login(["SHIPMENT_VIEW"]);
    renderTab();
    expect(await screen.findByText(/mali veri görme izni/)).toBeTruthy();
    expect(screen.queryByText("Mazot")).toBeNull();
  });
});
