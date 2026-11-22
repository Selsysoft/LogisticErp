// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { LocationPointsPage, pointBody } from "./LocationPointsPage";

const POINT = {
  id: "p1",
  name: "Gebze Depo",
  address: null,
  city: "Kocaeli",
  district: "Gebze",
  latitude: 40.8,
  longitude: 29.43,
  accountId: null,
  accountName: null,
  contactName: null,
  contactPhone: null,
  branchId: null,
  branchName: null,
  active: true,
  updatedAt: "2026-11-20T09:00:00Z",
};

let pointRows: unknown[] = [];

function respond(path: string): unknown {
  if (path.startsWith("/shipment/location-points/facets?")) {
    return [
      {
        field: "city",
        values: [{ value: "Kocaeli", label: "Kocaeli", count: 1 }],
        truncated: false,
      },
    ];
  }
  if (path.startsWith("/shipment/location-points?")) {
    return {
      content: pointRows,
      page: 0,
      size: 20,
      totalElements: pointRows.length,
      totalPages: 1,
    };
  }
  if (path === "/shipment/location-points/p1") {
    return POINT;
  }
  if (path === "/shipment/options") {
    return { customers: [], taxRates: [] };
  }
  if (path.startsWith("/organization/branches")) {
    return { content: [], page: 0, size: 200, totalElements: 0, totalPages: 0 };
  }
  throw new Error(`yanıt yok ${path}`);
}

function Probe() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

beforeEach(() => {
  calls.length = 0;
  pointRows = [POINT];
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

const EMPTY = {
  name: "",
  address: "",
  city: "",
  district: "",
  latitude: "",
  longitude: "",
  accountId: "",
  contactName: "",
  contactPhone: "",
  branchId: "",
  active: true,
};

describe("Noktalar (P4-UI2b, 1.18)", { timeout: 30_000 }, () => {
  it("ad zorunlu; enlem/boylam birlikte; boş iş yeri tüm iş yerleri (null)", () => {
    expect(pointBody(EMPTY)).toEqual({ error: "common.required" });
    expect(pointBody({ ...EMPTY, name: "A", longitude: "29" })).toEqual({
      error: "operations.points.coordinatesIncomplete",
    });
    expect(pointBody({ ...EMPTY, name: " A ", latitude: "40,1", longitude: "29" })).toMatchObject({
      name: "A",
      latitude: 40.1,
      longitude: 29,
      branchId: null,
      active: true,
    });
  });

  it("il süzgeci adresten listeye gider; ada tıklanınca çekmece açılır ve kayıt PUT edilir", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={["/operations/points?il=Kocaeli"]}>
          <LocationPointsPage />
          <Probe />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Gebze Depo" }));
    expect(
      calls.some(
        (c) => c.path.startsWith("/shipment/location-points?") && c.path.includes("city=Kocaeli"),
      ),
    ).toBe(true);
    expect(screen.getByTestId("adres").textContent).toContain("nokta=p1");
    await screen.findByRole("heading", { name: "Gebze Depo" });
    const name = document.getElementById("nokta-name") as HTMLInputElement;
    await waitFor(() => expect(name.value).toBe("Gebze Depo"));
    fireEvent.change(name, { target: { value: "Gebze Ana Depo" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    expect(calls.find((c) => c.method === "PUT")).toMatchObject({
      path: "/shipment/location-points/p1",
      body: { name: "Gebze Ana Depo", city: "Kocaeli", latitude: 40.8, branchId: null },
    });
  });
});

describe("Noktalar P4b-F1", { timeout: 30_000 }, () => {
  it("boş listede açıklama ve 'Yeni nokta' eylemi çekmeceyi açar", async () => {
    pointRows = [];
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={["/operations/points"]}>
          <LocationPointsPage />
          <Probe />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    const empty = (await screen.findByText("Henüz nokta yok.")).parentElement!;
    fireEvent.click(within(empty).getByRole("button", { name: "Yeni nokta" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toContain("nokta=yeni"));
    expect(screen.getByLabelText("Ara")).toBeTruthy();
  });
});
