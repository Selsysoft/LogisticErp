// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { signalAge } from "./mapConfig";

configure({ asyncUtilTimeout: 5000 });

// jsdom'da Leaflet çizilmez: bileşenler işaret listesini metin olarak verir.
vi.mock("react-leaflet", () => ({
  MapContainer: ({ children }: { children: ReactNode }) => <div data-testid="map">{children}</div>,
  TileLayer: () => null,
  CircleMarker: ({ children }: { children: ReactNode }) => (
    <div data-testid="isaret">{children}</div>
  ),
  Tooltip: ({ children }: { children: ReactNode }) => <span>{children}</span>,
  Popup: () => null,
  useMap: () => ({ setView: vi.fn(), fitBounds: vi.fn(), getZoom: () => 6 }),
}));
vi.mock("leaflet/dist/leaflet.css", () => ({}));

const now = Date.now();
const ago = (minutes: number) => new Date(now - minutes * 60_000).toISOString();

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async () => [
      {
        vehicleId: "v1",
        plate: "34ABC12",
        recordedAt: ago(5),
        latitude: 41,
        longitude: 29,
        speedKmh: 72,
        shipmentId: "s1",
        shipmentNumber: "SF-1",
        address: "Esenyurt",
      },
      {
        vehicleId: "v2",
        plate: "06TRK01",
        recordedAt: ago(600),
        latitude: 39.9,
        longitude: 32.8,
        speedKmh: 0,
        shipmentId: null,
        shipmentNumber: null,
      },
    ],
  };
});

import { FleetMapPage } from "./FleetMapPage";

function Where() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/fleet/map"]}>
        <FleetMapPage />
        <Where />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

afterEach(cleanup);

describe("FleetMapPage (DA-21b)", () => {
  it("araçları listeler, sinyal yaşına göre süzer ve seçimi adrese yazar", async () => {
    renderPage();
    expect(await screen.findByRole("button", { name: /34ABC12/ })).toBeTruthy();
    expect(screen.getAllByTestId("isaret")).toHaveLength(2);
    fireEvent.click(screen.getByText("Canlı (1)"));
    expect(screen.getAllByTestId("isaret")).toHaveLength(1);
    expect(screen.queryByRole("button", { name: /06TRK01/ })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: /34ABC12/ }));
    expect(screen.getByTestId("adres").textContent).toBe("?arac=v1");
  });

  it("plakayla arar", async () => {
    renderPage();
    fireEvent.change(await screen.findByLabelText("Plaka ya da sefer ara"), {
      target: { value: "06 trk" },
    });
    expect(screen.getAllByTestId("isaret")).toHaveLength(1);
    expect(screen.getByRole("button", { name: /06TRK01/ })).toBeTruthy();
  });

  it("sinyal yaşı eşikleri", () => {
    expect(signalAge(ago(30), now)).toBe("fresh");
    expect(signalAge(ago(90), now)).toBe("recent");
    expect(signalAge(ago(121), now)).toBe("stale");
  });
});
