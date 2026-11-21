// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const requests: { method: string; path: string; body: unknown }[] = [];
let driverAssignments: unknown[] = [];
let vehicleKind = "TRACTOR";

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => respond(path),
    apiRequest: async (method: string, path: string, body?: unknown) => {
      requests.push({ method, path, body });
      if (path.endsWith("/drivers")) {
        driverAssignments = [
          {
            id: "a2",
            vehicleId: "v1",
            vehiclePlate: "34ABC01",
            driverId: "d2",
            driverName: "Veli Kaya",
            validFrom: "2026-11-20",
            validTo: null,
            note: null,
          },
          ...driverAssignments.map((a) => ({ ...(a as object), validTo: "2026-11-19" })),
        ];
      }
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { VehicleDetailPage } from "./VehicleDetailPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

function vehicle() {
  return {
    id: "v1",
    plate: "34ABC01",
    kind: vehicleKind,
    brand: "Volvo",
    model: "FH",
    modelYear: 2020,
    capacityTon: null,
    capacityM3: null,
    capacityPallet: null,
    fuelType: null,
    ownership: "OWNED",
    status: "ACTIVE",
    branchId: null,
    odometerKm: 120000,
    trackingProviderId: null,
    trackingDeviceSerial: null,
    chassisNo: "WDB1",
    engineNo: null,
    registrationSerial: null,
    registrationDate: null,
    bodyType: "BOX",
    refrigerated: false,
    description: null,
    carrierAccountId: null,
    marketDriverName: null,
    marketDriverPhone: null,
  };
}

function respond(path: string): unknown {
  if (path === "/fleet/vehicles/v1") return vehicle();
  if (path === "/fleet/vehicles/v1/drivers") return driverAssignments;
  if (path === "/fleet/vehicles/v1/trailers") return [];
  if (path.startsWith("/fleet/vehicles/v1/odometer-readings"))
    return page([
      {
        id: "o1",
        vehicleId: "v1",
        readingDate: "2026-11-01",
        odometerKm: 120000,
        source: "LEG_END",
        shipmentLegId: "l1",
        note: null,
      },
      {
        id: "o2",
        vehicleId: "v1",
        readingDate: "2026-10-01",
        odometerKm: 1100000,
        source: "MANUAL",
        shipmentLegId: null,
        note: null,
      },
    ]);
  if (path.startsWith("/fleet/vehicles/v1/fuel-consumption"))
    return { averageLitersPer100Km: null, rows: [] };
  if (path.startsWith("/fleet/drivers"))
    return page([
      { id: "d1", code: "S1", fullName: "Ali Demir", status: "ACTIVE" },
      { id: "d2", code: "S2", fullName: "Veli Kaya", status: "ACTIVE" },
    ]);
  if (path.startsWith("/fleet/tracking-providers")) return [];
  if (path.endsWith("/documents") || path.endsWith("/blocks") || path.startsWith("/files"))
    return [];
  if (path.startsWith("/fleet/options")) return { suppliers: [], funds: [] };
  if (path.startsWith("/organization/branches")) return page([]);
  throw new Error(`beklenmeyen istek ${path}`);
}

function renderPage(tab = "esleme") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/fleet/vehicles/v1?sekme=${tab}`]}>
        <Routes>
          <Route path="/fleet/vehicles/:id" element={<VehicleDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  requests.length = 0;
  vehicleKind = "TRACTOR";
  driverAssignments = [
    {
      id: "a1",
      vehicleId: "v1",
      vehiclePlate: "34ABC01",
      driverId: "d1",
      driverName: "Ali Demir",
      validFrom: "2026-01-01",
      validTo: null,
      note: null,
    },
  ];
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FLEET_VIEW", "FLEET_EDIT"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("VehicleDetailPage", { timeout: 20_000 }, () => {
  it("sürücü değiştirme akışı: istek gider, geçmişte eski ve yeni eşleme görünür", async () => {
    renderPage();
    // İlk çizim (i18n + MUI) yük altında yavaş olabilir.
    const change = await screen.findByRole(
      "button",
      { name: "Sürücü değiştir" },
      { timeout: 5000 },
    );
    fireEvent.click(change);
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Sürücü/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Veli Kaya" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));

    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/vehicles/v1/drivers",
      body: { driverId: "d2", note: null },
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(await screen.findAllByText("Veli Kaya")).not.toHaveLength(0);
    expect(screen.getByText("Bitti")).toBeTruthy();
    expect(screen.getAllByText("Güncel").length).toBeGreaterThan(0);
  });

  it("güncel eşleme bitirilir", async () => {
    renderPage();
    fireEvent.click(
      await screen.findByRole("button", { name: "Sürücü eşlemesini bitir" }, { timeout: 5000 }),
    );
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0].path).toBe("/fleet/vehicles/v1/drivers/close");
  });

  it("yanlış girilen güncel eşleme onayla iptal edilir", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Sürücü eşlemesini iptal et" }));
    const dialog = await screen.findByRole("dialog");
    expect(requests).toHaveLength(0);
    fireEvent.click(within(dialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "DELETE",
      path: "/fleet/vehicles/v1/drivers/current",
    });
  });

  it("elle girilen hatalı km kaydı iptal edilir; etap kaydında iptal yok", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("tab", { name: "Kilometre" }));
    expect(await screen.findByText("Etap sonu")).toBeTruthy();
    const cancels = screen.getAllByRole("button", { name: /Km kaydını iptal et/ });
    expect(cancels).toHaveLength(1);
    fireEvent.click(cancels[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "DELETE",
      path: "/fleet/vehicles/v1/odometer-readings/o2",
    });
  });

  it("dorse kartında sürücü/dorse atama düğmesi yok, bağlandığı çekiciler listelenir", async () => {
    vehicleKind = "TRAILER";
    renderPage();
    expect(await screen.findByRole("heading", { name: "Bağlandığı çekiciler" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Sürücü ata|Sürücü değiştir/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Dorse ata" })).toBeNull();
  });

  it("km sekmesi kayıtları kaynağıyla gösterir ve km girişi gönderir", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("tab", { name: "Kilometre" }));
    expect(await screen.findByText("Etap sonu")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Km gir" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/^Kilometre/), { target: { value: "120500" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/vehicles/v1/odometer-readings",
      body: { odometerKm: "120500" },
    });
  });

  it("sağlayıcı listesi boşken cihaz sekmesinde takip alanları gizli", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("tab", { name: "Takip cihazı" }));
    expect(await screen.findByText("WDB1")).toBeTruthy();
    expect(screen.queryByText("Takip sağlayıcısı")).toBeNull();
  });

  it("sekme adreste: genel sekmesi özeti ve düzenlemeyi gösterir, sekme değişimi adrese yazılır", async () => {
    renderPage("genel");
    expect(await screen.findByRole("heading", { name: "34ABC01 · Çekici" })).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Genel bilgi" }).getAttribute("aria-selected")).toBe(
      "true",
    );
    expect(screen.getByText("Kapalı kasa")).toBeTruthy();
    await waitFor(() =>
      expect((screen.getByRole("button", { name: "Düzenle" }) as HTMLButtonElement).disabled).toBe(
        false,
      ),
    );
    fireEvent.click(screen.getByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({ method: "PUT", path: "/fleet/vehicles/v1" });
  });
});
