// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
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
      if (path === "/finance/currencies") return [{ code: "TRY", name: "Lira" }];
      throw new Error(`yanıt yok ${path}`);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { detailsOpenByDefault, transportBody } from "./LegTransportDialog";
import { LegsSection } from "./LegsSection";
import { Leg, Shipment } from "./types";

function leg(extra: Partial<Leg> = {}): Leg {
  return {
    id: "l1",
    sequenceNo: 1,
    origin: "Gebze",
    destination: "Berlin",
    plannedStart: "2026-11-20T08:00:00Z",
    plannedEnd: "2026-11-22T08:00:00Z",
    vehicleId: null,
    vehiclePlate: null,
    trailerId: null,
    trailerPlate: null,
    driverId: null,
    driverName: null,
    carrierAccountId: null,
    carrierName: null,
    transportMode: "ROAD",
    carrierPlate: null,
    carrierTrailerPlate: null,
    carrierDriverName: null,
    carrierDriverPhone: null,
    startOdometer: null,
    endOdometer: null,
    actualKm: null,
    ...extra,
  };
}

function shipment(extra: Partial<Shipment> = {}, legs: Leg[] = [leg()]): Shipment {
  return {
    id: "s1",
    status: "PLANNED",
    legs,
    international: false,
    originCountry: "TR",
    destinationCountry: "TR",
    ...extra,
  } as unknown as Shipment;
}

function renderSection(s: Shipment) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <LegsSection shipment={s} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  useAuthStore.setState({
    me: { permissions: ["SHIPMENT_DISPATCH"] },
  } as unknown as ReturnType<typeof useAuthStore.getState>);
});
afterEach(cleanup);

async function openDialog() {
  fireEvent.click(await screen.findByRole("button", { name: "Taşıma · 1" }));
  return screen.findByRole("dialog");
}

describe("detailsOpenByDefault", () => {
  it("yurt içi karayolunda kapalı, diğerlerinde açık", () => {
    expect(detailsOpenByDefault("ROAD", "TR", "TR", false)).toBe(false);
    expect(detailsOpenByDefault("ROAD", null, null)).toBe(false);
    expect(detailsOpenByDefault("SEA", "TR", "TR")).toBe(true);
    expect(detailsOpenByDefault("ROAD", "TR", "DE")).toBe(true);
    expect(detailsOpenByDefault("ROAD", "TR", "TR", true)).toBe(true);
  });
});

describe("transportBody", () => {
  it("boş alanları null, sayıları sayı olarak gönderir", () => {
    const body = transportBody(
      "SEA",
      {
        containerNo: " MSKU1 ",
        palletCount: "12",
        netKg: "1250,5",
        trackingUrl: "",
        vesselDepartureDate: "2026-12-01",
        emptyWeighedAt: "",
        secondCarrierAmount: "100,50",
        secondCarrierCurrency: "EUR",
      },
      leg(),
    );
    expect(body).toMatchObject({
      transportMode: "SEA",
      containerNo: "MSKU1",
      palletCount: 12,
      netKg: 1250.5,
      trackingUrl: null,
      vesselDepartureDate: "2026-12-01",
      emptyWeighedAt: null,
      secondCarrierAmount: { amount: "100.50", currency: "EUR" },
    });
  });
});

describe("LegsSection taşıma", { timeout: 30_000 }, () => {
  it("yurt içi karayolunda ayrıntı bölümü kapalı gelir ve şekil seçilebilir", async () => {
    renderSection(shipment());
    const dialog = await openDialog();
    expect(dialog).toBeTruthy();
    expect((screen.getByRole("radio", { name: "Karayolu" }) as HTMLInputElement).checked).toBe(
      true,
    );
    expect(
      screen.getByRole("button", { name: "Taşıma ayrıntıları" }).getAttribute("aria-expanded"),
    ).toBe("false");
  });

  it("uluslararası seferde bölüm açık gelir", async () => {
    renderSection(shipment({ international: true, originCountry: "TR", destinationCountry: "DE" }));
    await openDialog();
    expect(
      screen.getByRole("button", { name: "Taşıma ayrıntıları" }).getAttribute("aria-expanded"),
    ).toBe("true");
    expect(await screen.findByLabelText("Konteyner no")).toBeTruthy();
  });

  it("karayolu dışı şeklin seçilmesi bölümü açar ve alanları gönderir", async () => {
    renderSection(shipment());
    await openDialog();
    fireEvent.click(screen.getByRole("radio", { name: "Deniz" }));
    const container = await screen.findByLabelText("Konteyner no");
    fireEvent.change(container, { target: { value: "MSKU123" } });
    fireEvent.change(screen.getByLabelText("Takip bağlantısı"), {
      target: { value: "https://takip.example/1" },
    });
    const link = await screen.findByRole("link", { name: "Takip bağlantısını aç" });
    expect(link.getAttribute("rel")).toBe("noopener noreferrer");
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    const put = calls.find((c) => c.method === "PUT");
    expect(put?.path).toBe("/shipment/legs/l1/transport");
    expect(put?.body).toMatchObject({
      transportMode: "SEA",
      containerNo: "MSKU123",
      trackingUrl: "https://takip.example/1",
    });
  });

  it("geçersiz sayı ve bağlantıyı göndermez", async () => {
    renderSection(shipment());
    await openDialog();
    fireEvent.click(screen.getByRole("radio", { name: "Hava" }));
    fireEvent.change(await screen.findByLabelText("Palet sayısı"), { target: { value: "abc" } });
    fireEvent.change(screen.getByLabelText("Takip bağlantısı"), { target: { value: "ftp://x" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText("Tam sayı girin.")).toBeTruthy();
    expect(screen.getByText("Geçerli bir http(s) bağlantısı girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "PUT")).toBe(false);
  });

  it("faturalı seferde taşıma düğmesi yoktur", async () => {
    renderSection(shipment({ status: "INVOICED" }));
    expect(await screen.findByText("Gebze → Berlin")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Taşıma · 1" })).toBeNull();
  });
});
