// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { ShipmentEta } from "../integrations/types";

configure({ asyncUtilTimeout: 5000 });

let eta: Partial<ShipmentEta> = {};

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      if (path === "/integration/gps/shipments/s1/eta") {
        return {
          shipmentId: "s1",
          vehicleId: "v1",
          plate: "34ET01",
          positionAt: "2026-12-04T09:50:00Z",
          stopId: "st1",
          stopName: "Ankara Depo",
          distanceKm: 437.5,
          speedKmh: 70,
          eta: "2026-12-04T16:05:00Z",
          plannedAt: "2026-12-04T07:00:00Z",
          delayMinutes: 545,
          delayThresholdMinutes: 60,
          status: "DELAYED",
          ...eta,
        };
      }
      throw new Error(`beklenmeyen ${path}`);
    },
  };
});

import "../../i18n";
import { EtaNotice } from "./EtaNotice";

function renderNotice() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <EtaNotice shipmentId="s1" />
    </QueryClientProvider>,
  );
}

afterEach(() => {
  cleanup();
  eta = {};
});

describe("EtaNotice (DA-21c)", () => {
  it("gecikmede durak, kalan km, hız ve 1 saatlik eşik uyarısı", async () => {
    renderNotice();
    expect(await screen.findByText(/Tahmini varış Ankara Depo/)).toBeTruthy();
    expect(screen.getByText(/437,5 km kaldı \(70 km\/sa ortalama\)/)).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Plandan 9 sa 5 dk geç — eşik 60 dk.");
  });

  it("zamanında: uyarı yok; koordinatsız durakta bilgi; yolda değilse hiçbir şey", async () => {
    eta = { status: "ON_TIME", delayMinutes: -30 };
    const first = renderNotice();
    expect(await screen.findByText(/Tahmini varış Ankara Depo/)).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
    first.unmount();

    eta = { status: "NO_TARGET" };
    const second = renderNotice();
    expect(await screen.findByText(/sıradaki durağın koordinatı yok/)).toBeTruthy();
    second.unmount();

    eta = { status: "NOT_ON_ROAD" };
    const { container } = renderNotice();
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(container.textContent).toBe("");
  });
});
