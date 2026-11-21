// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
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
import {
  applyPoint,
  moveStop,
  stopBody,
  StopFormValues,
  stopLockReason,
  StopsSection,
} from "./StopsSection";
import { LocationPoint, Shipment, ShipmentStatus, Stop } from "./types";

const POINT: LocationPoint = {
  id: "p1",
  name: "Gebze Depo",
  address: "OSB 5. Cad.",
  city: "Kocaeli",
  district: "Gebze",
  latitude: 40.8,
  longitude: 29.43,
  accountId: "a1",
  accountName: "Müşteri AŞ",
  contactName: "Depo Şefi",
  contactPhone: "02620000000",
  branchId: null,
  branchName: null,
  active: true,
  updatedAt: "2026-11-20T09:00:00Z",
};

function respond(path: string): unknown {
  if (path === "/shipment/options") {
    return { customers: [{ id: "a1", label: "Müşteri AŞ" }], taxRates: [] };
  }
  if (path.startsWith("/shipment/location-points?")) {
    return { content: [POINT], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  }
  throw new Error(`yanıt yok ${path}`);
}

function stop(id: string, sequenceNo: number, extra: Partial<Stop> = {}): Stop {
  return {
    id,
    sequenceNo,
    kind: sequenceNo === 1 ? "PICKUP" : "DELIVERY",
    status: "PENDING",
    locationPointId: null,
    accountId: null,
    accountName: null,
    name: `Durak ${id}`,
    address: null,
    city: "Ankara",
    district: null,
    latitude: null,
    longitude: null,
    contactName: null,
    contactPhone: null,
    plannedAt: null,
    arrivedAt: null,
    completedAt: null,
    notes: null,
    cargoIds: [],
    ...extra,
  };
}

function shipment(status: ShipmentStatus, stops: Stop[]): Shipment {
  return {
    id: "s1",
    status,
    stops,
    cargo: [],
    routeSummary: {
      stopCount: stops.length,
      completedStops: stops.filter((s) => s.status === "COMPLETED").length,
      pendingStops: stops.filter((s) => s.status === "PENDING" || s.status === "ARRIVED").length,
      deliveryStops: stops.filter((s) => s.kind === "DELIVERY").length,
      deliveredStops: 0,
    },
  } as unknown as Shipment;
}

const EMPTY: StopFormValues = {
  kind: "DELIVERY",
  accountId: "",
  name: "",
  address: "",
  city: "",
  district: "",
  latitude: "",
  longitude: "",
  contactName: "",
  contactPhone: "",
  plannedAt: "",
  notes: "",
};

function renderSection(data: Shipment) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <StopsSection shipment={data} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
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

describe("durak sıralama ve kilit (P4-UI2b, 1.17)", { timeout: 30_000 }, () => {
  it("yukarı/aşağı taşıma tam sıra listesi döndürür; uçta ve tamamlanan durakta null", () => {
    const stops = [stop("a", 1), stop("b", 2), stop("c", 3)];
    expect(moveStop(stops, "c", -1)).toEqual(["a", "c", "b"]);
    expect(moveStop(stops, "a", 1)).toEqual(["b", "a", "c"]);
    expect(moveStop(stops, "a", -1)).toBeNull();
    expect(moveStop(stops, "c", 1)).toBeNull();
    const done = [stop("a", 1, { status: "COMPLETED" }), stop("b", 2), stop("c", 3)];
    expect(moveStop(done, "b", -1)).toBeNull();
    expect(moveStop(done, "a", 1)).toBeNull();
    expect(moveStop(done, "b", 1)).toEqual(["a", "c", "b"]);
  });

  it("yapısal değişiklik yalnız teklif ve planlı seferde", () => {
    expect(stopLockReason("QUOTED")).toBeNull();
    expect(stopLockReason("PLANNED")).toBeNull();
    expect(stopLockReason("IN_TRANSIT")).toBe("operations.stops.locked");
    expect(stopLockReason("DELIVERED")).toBe("operations.stops.locked");
  });

  it("planlı seferde aşağı taşıma sıra ucuna tüm durakları gönderir", async () => {
    renderSection(shipment("PLANNED", [stop("a", 1), stop("b", 2)]));
    fireEvent.click(screen.getByRole("button", { name: "Durak a durağını aşağı taşı" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "PUT")).toEqual({
        method: "PUT",
        path: "/shipment/shipments/s1/stops/order",
        body: { stopIds: ["b", "a"] },
      }),
    );
    expect(screen.getByRole("button", { name: "Durak a durağını yukarı taşı" })).toHaveProperty(
      "disabled",
      true,
    );
    expect(screen.getByTestId("rota-ozeti").textContent).toContain("2 durak");
  });

  it("yoldaki seferde ekleme/sıralama yok ve nedeni yazılı; durum düğmeleri açık", async () => {
    renderSection(shipment("IN_TRANSIT", [stop("a", 1, { status: "COMPLETED" }), stop("b", 2)]));
    expect(screen.queryByRole("button", { name: "Durak ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /aşağı taşı/ })).toBeNull();
    expect(screen.getByText(/yalnız teklif ya da planlı seferde/)).toBeTruthy();
    const rows = screen.getAllByRole("row");
    // Tamamlanan durakta geçiş yok; bekleyen durakta Varıldı/Tamamla/Atla.
    expect(within(rows[1]).queryByRole("button", { name: "Tamamla" })).toBeNull();
    fireEvent.click(within(rows[2]).getByRole("button", { name: "Tamamla" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "POST")).toEqual({
        method: "POST",
        path: "/shipment/stops/b/status",
        body: { status: "COMPLETED" },
      }),
    );
  });
});

describe("nokta seçimi (P4-UI2b, 1.18)", { timeout: 30_000 }, () => {
  it("nokta kartı değerleri forma kopyalanır; boş değer mevcut alanı ezmez", () => {
    const values = applyPoint({ ...EMPTY, notes: "kapı 3" }, { ...POINT, contactPhone: null });
    expect(values).toMatchObject({
      name: "Gebze Depo",
      city: "Kocaeli",
      district: "Gebze",
      latitude: "40.8",
      longitude: "29.43",
      accountId: "a1",
      contactPhone: "",
      notes: "kapı 3",
    });
  });

  it("ad ya da nokta zorunlu; enlem/boylam birlikte", () => {
    expect(stopBody(EMPTY, null, [])).toEqual({ error: "operations.stops.placeRequired" });
    expect(stopBody({ ...EMPTY, name: "X", latitude: "40" }, null, [])).toEqual({
      error: "operations.points.coordinatesIncomplete",
    });
    expect(stopBody(EMPTY, "p1", ["c1"])).toMatchObject({
      kind: "DELIVERY",
      locationPointId: "p1",
      name: null,
      cargoIds: ["c1"],
    });
    expect(
      stopBody({ ...EMPTY, name: " X ", latitude: "40,5", longitude: "29" }, null, []),
    ).toMatchObject({ name: "X", latitude: 40.5, longitude: 29 });
  });

  it("durak ekle penceresinde nokta aranıp seçilir ve gövdeye nokta kimliği gider", async () => {
    renderSection(shipment("QUOTED", []));
    fireEvent.click(screen.getByRole("button", { name: "Durak ekle" }));
    const dialog = await screen.findByRole("dialog");
    const input = within(dialog).getByRole("combobox", { name: /Nokta kartı/ });
    fireEvent.change(input, { target: { value: "Gebze" } });
    fireEvent.click(await screen.findByRole("option", { name: /Gebze Depo/ }));
    await waitFor(() =>
      expect((within(dialog).getByLabelText("İl") as HTMLInputElement).value).toBe("Kocaeli"),
    );
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/shipment/shipments/s1/stops");
    expect(post.body).toMatchObject({
      kind: "PICKUP",
      locationPointId: "p1",
      name: "Gebze Depo",
      city: "Kocaeli",
      latitude: 40.8,
      longitude: 29.43,
    });
    expect(calls.some((c) => c.path.includes("search=Gebze"))).toBe(true);
  });
});
