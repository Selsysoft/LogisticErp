// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: { method: string; path: string; body?: unknown }[] = [];

vi.mock("../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../api/client")>();
  return {
    ...original,
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
  };
});

import "../i18n";
import { freshPosition, isApproximate } from "./emergency";
import { EmergencyButton } from "./EmergencyButton";

function fakeGeo(accuracy: number, ageMs = 0) {
  const options: PositionOptions[] = [];
  const geo = {
    getCurrentPosition: (
      ok: PositionCallback,
      _fail: PositionErrorCallback,
      opts: PositionOptions,
    ) => {
      options.push(opts);
      ok({
        coords: { latitude: 41.0082, longitude: 28.9784, accuracy },
        timestamp: Date.now() - ageMs,
      } as GeolocationPosition);
    },
  } as unknown as Geolocation;
  return { geo, options };
}

beforeEach(() => {
  calls.length = 0;
});

afterEach(cleanup);

describe("acil konum (sofor.md §16)", { timeout: 30_000 }, () => {
  it("önbellek kullanmadan yüksek doğrulukla taze konum ister", async () => {
    const { geo, options } = fakeGeo(30);
    const fix = await freshPosition(geo);
    expect(options[0]).toMatchObject({ enableHighAccuracy: true, maximumAge: 0 });
    expect(fix.accuracy).toBe(30);
    expect(isApproximate(fix, Date.now())).toBe(false);
  });

  it("200 m'den kötü ya da 2 dakikadan eski konum yaklaşık sayılır", () => {
    const now = Date.now();
    const at = new Date(now).toISOString();
    expect(isApproximate({ latitude: 0, longitude: 0, accuracy: 201, capturedAt: at }, now)).toBe(
      true,
    );
    expect(
      isApproximate(
        {
          latitude: 0,
          longitude: 0,
          accuracy: 10,
          capturedAt: new Date(now - 121_000).toISOString(),
        },
        now,
      ),
    ).toBe(true);
    expect(isApproximate({ latitude: 0, longitude: 0, accuracy: null, capturedAt: at }, now)).toBe(
      true,
    );
  });

  it("düğme konumu alır, uyarıyı gösterir ve tek kayıt gönderir", async () => {
    const { geo } = fakeGeo(850);
    Object.defineProperty(navigator, "geolocation", { value: geo, configurable: true });
    render(<EmergencyButton shipmentId="t1" />);
    fireEvent.click(screen.getByRole("button", { name: "Acil Konum Gönder" }));
    expect(await screen.findByText(/Konum yaklaşık/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/Ne oldu/), { target: { value: "Kaza" } });
    fireEvent.click(screen.getByRole("button", { name: "Gönder" }));
    await waitFor(() => expect(calls).toHaveLength(1));
    expect(calls[0].path).toBe("/driver/emergency");
    expect(calls[0].body).toMatchObject({
      latitude: "41.008200",
      longitude: "28.978400",
      accuracy: "850.0",
      shipmentId: "t1",
      note: "Kaza",
    });
    expect(await screen.findByText(/ofise gönderildi/)).toBeTruthy();
  });
});
