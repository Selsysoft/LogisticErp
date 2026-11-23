// @vitest-environment jsdom
import { cleanup, configure, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { renderPage, signIn } from "./testHelpers";
import { VehicleMaintenanceLines } from "./VehicleMaintenanceLines";

configure({ asyncUtilTimeout: 5000 });

let status: unknown = null;
let fail = false;

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async () => {
      if (fail) throw new Error("yok");
      return status;
    },
  };
});

const base = {
  vehicleId: "v1",
  plate: "34 ABC 123",
  currentKm: 120000,
  lastServiceId: null,
  lastServiceDate: null,
  lastServiceKm: null,
  kmSinceLastService: null,
  nextDueKm: 121000,
  nextDueDate: null,
  kmRemaining: 800,
  daysRemaining: null,
  state: "DUE_SOON",
  mountedTyres: [
    {
      tyreId: "t1",
      brand: "Michelin",
      size: "315",
      serialNo: null,
      position: "Ön",
      mountedOn: "2026-01-01",
      mountKm: 100000,
      kmUsed: 20000,
    },
  ],
  tyreUsageKm: 20000,
  openBreakdown: null,
};

beforeEach(() => {
  fail = false;
  status = base;
  signIn(["FLEET_VIEW"]);
});
afterEach(cleanup);

describe("VehicleMaintenanceLines", () => {
  it("lastik kullanım km'sini ve sonraki bakıma kalan km'yi durum etiketiyle gösterir", async () => {
    renderPage(<VehicleMaintenanceLines vehicleId="v1" />);
    expect(await screen.findByText("20.000,00 km")).toBeTruthy();
    expect(screen.getByText("800,00 km")).toBeTruthy();
    expect(screen.getByText("Yaklaşıyor")).toBeTruthy();
  });

  it("gecikmiş bakımı geçen km ve Gecikti etiketiyle gösterir", async () => {
    status = { ...base, state: "OVERDUE", kmRemaining: -250, daysRemaining: -3 };
    renderPage(<VehicleMaintenanceLines vehicleId="v1" />);
    expect(await screen.findByText("250,00 km geçti")).toBeTruthy();
    expect(screen.getByText("Gecikti")).toBeTruthy();
  });

  it("plan ve takılı lastik yoksa hiçbir şey çizmez", async () => {
    status = { ...base, nextDueKm: null, kmRemaining: null, mountedTyres: [], state: "NONE" };
    renderPage(<VehicleMaintenanceLines vehicleId="v1" />);
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(screen.queryByTestId("arac-bakim-gostergeleri")).toBeNull();
  });

  it("veri alınamazsa kartı bozmadan boş kalır", async () => {
    fail = true;
    renderPage(<VehicleMaintenanceLines vehicleId="v1" />);
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(screen.queryByTestId("arac-bakim-gostergeleri")).toBeNull();
  });
});
