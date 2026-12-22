// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../i18n";
import { TrackingPage } from "./TrackingPage";

vi.mock("react-leaflet", () => ({
  MapContainer: ({ children }: { children: ReactNode }) => (
    <div data-testid="tracking-map">{children}</div>
  ),
  TileLayer: () => null,
  CircleMarker: () => <div data-testid="tracking-marker" />,
  useMap: () => ({ setView: vi.fn(), getZoom: () => 12 }),
}));

function renderTracking(payload: unknown) {
  vi.stubGlobal(
    "fetch",
    vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => payload,
    }),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/track/blackrose/tok123"]}>
        <Routes>
          <Route path="/track/:tenant/:token" element={<TrackingPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe("TrackingPage", () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
  });

  it("araç koordinatı varsa koordinat, adres, harita bağlantısı ve mini haritayı gösterir", async () => {
    renderTracking({
      company: "Blackrose Lojistik",
      number: "SV-2026-000030",
      status: "DELIVERED",
      origin: "MOSKOVA",
      destination: "İSTANBUL",
      plannedPickup: "2026-11-17T05:00:00Z",
      plannedDelivery: "2026-11-28T15:00:00Z",
      steps: [{ status: "DELIVERED", at: "2026-12-09T12:58:00Z" }],
      deliveredAt: "2026-11-28T14:00:00Z",
      recipientInitials: "İ. A.",
      vehicleLocation: {
        latitude: 41.0082,
        longitude: 28.9784,
        recordedAt: "2026-12-22T07:30:00Z",
        speedKmh: 74.5,
        address: "İstanbul, Türkiye",
      },
    });

    expect((await screen.findByTestId("tracking-coordinates")).textContent).toBe(
      "Koordinat: 41.008200, 28.978400",
    );
    expect(screen.getByText("İstanbul, Türkiye")).toBeTruthy();
    expect(screen.getByText(/75 km\/sa/)).toBeTruthy();
    expect(screen.getByTestId("tracking-map")).toBeTruthy();
    expect(screen.getByTestId("tracking-marker")).toBeTruthy();
    const link = screen.getByRole("link", { name: "Haritada aç" });
    expect(link.getAttribute("href")).toContain("mlat=41.008200&mlon=28.978400");
  });

  it("araç koordinatı henüz yoksa bilgi mesajı gösterir", async () => {
    renderTracking({
      company: "Blackrose Lojistik",
      number: "SV-2026-000030",
      status: "IN_TRANSIT",
      origin: "MOSKOVA",
      destination: "İSTANBUL",
      plannedPickup: "2026-11-17T05:00:00Z",
      plannedDelivery: "2026-11-28T15:00:00Z",
      steps: [],
      deliveredAt: null,
      recipientInitials: null,
      vehicleLocation: null,
    });

    expect(await screen.findByText("Araç koordinatı henüz bildirilmedi.")).toBeTruthy();
    expect(screen.queryByTestId("tracking-map")).toBeNull();
  });
});
