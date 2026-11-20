// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ShipmentsPage } from "./ShipmentsPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

const ROW = {
  id: "s1",
  number: "SF-1",
  accountId: "a1",
  accountName: "Müşteri",
  status: "PLANNED",
  origin: "İstanbul",
  destination: "Ankara",
  plannedPickup: "2026-11-21T08:00:00Z",
  plannedDelivery: "2026-11-22T08:00:00Z",
  net: { amount: "100", currency: "TRY" },
  total: { amount: "120", currency: "TRY" },
  vehiclePlates: ["34AB01"],
  trailerPlates: ["34DR02"],
  driverNames: ["Ali Veli"],
};

function respond(path: string): unknown {
  if (path.startsWith("/shipment/shipments?")) {
    return page(
      path.includes("vehicleId=v2")
        ? []
        : [ROW, { ...ROW, id: "s2", vehiclePlates: [], trailerPlates: [], driverNames: [] }],
    );
  }
  if (path.startsWith("/fleet/vehicles?")) {
    return page([
      { id: "v1", plate: "34AB01" },
      { id: "v2", plate: "06CD99" },
    ]);
  }
  if (path.startsWith("/fleet/drivers?")) {
    return page([{ id: "d1", code: "S1", fullName: "Ali Veli" }]);
  }
  throw new Error(`yanıt yok ${path}`);
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ShipmentsPage />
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

const listCalls = () => calls.filter((c) => c.path.startsWith("/shipment/shipments?"));

beforeEach(() => {
  calls.length = 0;
  login(["SHIPMENT_VIEW", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("Sefer listesi araç/sürücü (DA-2 2.7)", { timeout: 30_000 }, () => {
  it("araç (çekici / dorse) ve sürücü kolonları kararlı kimlikle gösterilir", async () => {
    renderPage();
    const table = await screen.findByRole("table");
    expect(within(table).getByText("34AB01 / 34DR02")).toBeTruthy();
    expect(within(table).getByText("Ali Veli")).toBeTruthy();
    expect(within(table).getAllByText("—").length).toBeGreaterThanOrEqual(2);
    expect(table.querySelector("th[data-column-id='vehicle']")?.textContent).toBe("Araç");
    expect(table.querySelector("th[data-column-id='driver']")?.textContent).toBe("Sürücü");
  });

  it("araç ve sürücü süzgeci sorguya vehicleId ve driverId ekler", async () => {
    renderPage();
    await screen.findByRole("table");

    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Araç" }));
    fireEvent.click(await screen.findByRole("option", { name: "06CD99" }));
    await waitFor(() =>
      expect(listCalls().some((c) => c.path.includes("vehicleId=v2"))).toBe(true),
    );
    expect(await screen.findByText(/Kayıt yok/)).toBeTruthy();

    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Sürücü" }));
    fireEvent.click(await screen.findByRole("option", { name: "Ali Veli (S1)" }));
    await waitFor(() =>
      expect(
        listCalls().some((c) => c.path.includes("vehicleId=v2") && c.path.includes("driverId=d1")),
      ).toBe(true),
    );
  });

  it("filo yetkisi olmayan kullanıcıda süzgeç yok, filo listesi istenmez", async () => {
    login(["SHIPMENT_VIEW"]);
    renderPage();
    await screen.findByRole("table");
    expect(screen.queryByRole("combobox", { name: "Araç" })).toBeNull();
    expect(calls.some((c) => c.path.startsWith("/fleet/"))).toBe(false);
  });
});
