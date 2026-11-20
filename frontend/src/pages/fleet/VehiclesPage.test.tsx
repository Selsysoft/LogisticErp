// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
const requests: { method: string; path: string; body: unknown }[] = [];
let providers: { id: string; name: string }[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return respond(path);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      requests.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { vehicleListPath } from "./vehicleApi";
import { vehiclePayload, VehiclesPage } from "./VehiclesPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

const VEHICLE = {
  id: "v1",
  plate: "34ABC01",
  kind: "TRACTOR",
  brand: "Volvo",
  model: "FH",
  modelYear: 2020,
  capacityTon: null,
  capacityM3: null,
  capacityPallet: null,
  fuelType: null,
  ownership: "OWNED",
  status: "MAINTENANCE",
  branchId: null,
  odometerKm: null,
  trackingProviderId: null,
  trackingDeviceSerial: null,
  chassisNo: null,
  engineNo: null,
  registrationSerial: null,
  registrationDate: null,
  bodyType: null,
  refrigerated: false,
  description: null,
  carrierAccountId: null,
  marketDriverName: null,
  marketDriverPhone: null,
};

function respond(path: string): unknown {
  if (path.startsWith("/fleet/vehicles")) return page([VEHICLE]);
  if (path.startsWith("/fleet/tracking-providers")) return providers;
  if (path.startsWith("/fleet/options")) return { suppliers: [], funds: [] };
  if (path.startsWith("/organization/branches")) return page([]);
  throw new Error(`beklenmeyen istek ${path}`);
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <VehiclesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function choose(label: string, option: string) {
  fireEvent.mouseDown(screen.getByRole("combobox", { name: new RegExp(label) }));
  fireEvent.click(screen.getByRole("option", { name: option }));
}

beforeEach(() => {
  calls.length = 0;
  requests.length = 0;
  providers = [];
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

describe("vehicleListPath", () => {
  it("boş süzgeci göndermez, dolu süzgeci ekler", () => {
    expect(vehicleListPath({ search: "", kind: "", status: "", page: 0, size: 20 })).toBe(
      "/fleet/vehicles?page=0&size=20&sort=plate",
    );
    expect(
      vehicleListPath({ search: "34 a", kind: "TRAILER", status: "ACTIVE", page: 1, size: 50 }),
    ).toBe("/fleet/vehicles?page=1&size=50&sort=plate&search=34+a&kind=TRAILER&status=ACTIVE");
  });
});

describe("VehiclesPage", { timeout: 20_000 }, () => {
  it("tür ve durum süzgeci sunucuya gider; durum metinli etiketle görünür", async () => {
    renderPage();
    expect(await screen.findByRole("link", { name: "34ABC01" })).toBeTruthy();
    expect(screen.getByText("Bakımda")).toBeTruthy();

    choose("Tür", "Dorse");
    await waitFor(() => expect(calls.some((c) => c.includes("kind=TRAILER"))).toBe(true));
    choose("Durum", "Aktif");
    await waitFor(() =>
      expect(calls.some((c) => c.includes("kind=TRAILER") && c.includes("status=ACTIVE"))).toBe(
        true,
      ),
    );
  });

  it("düzenleme yetkisinde toplu içe aktarma bağlantısı görünür (2.6)", async () => {
    renderPage();
    const link = await screen.findByRole("link", { name: "İçe aktar" });
    expect(link.getAttribute("href")).toBe("/fleet/vehicles/import");
  });

  it("takip sağlayıcısı yoksa cihaz alanları formda gizli", async () => {
    renderPage();
    const add = await screen.findByRole("button", { name: "Araç ekle" });
    await waitFor(() => expect((add as HTMLButtonElement).disabled).toBe(false));
    fireEvent.click(add);
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByLabelText(/Şasi no/)).toBeTruthy();
    expect(within(dialog).queryByLabelText(/Takip sağlayıcısı/)).toBeNull();
    expect(within(dialog).queryByLabelText(/Cihaz seri no/)).toBeNull();
  });

  it("etkin sağlayıcı varsa cihaz alanları görünür ve kayıtta gönderilir", async () => {
    providers = [{ id: "p1", name: "Takip A" }];
    renderPage();
    const add = await screen.findByRole("button", { name: "Araç ekle" });
    await waitFor(() => expect((add as HTMLButtonElement).disabled).toBe(false));
    fireEvent.click(add);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Plaka/), { target: { value: "34 X 1" } });
    choose("Takip sağlayıcısı", "Takip A");
    fireEvent.change(within(dialog).getByLabelText(/Cihaz seri no/), {
      target: { value: "SN-1" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/vehicles",
      body: { plate: "34 X 1", trackingProviderId: "p1", trackingDeviceSerial: "SN-1" },
    });
  });
});

describe("vehiclePayload", () => {
  const values = {
    plate: "34X1",
    kind: "TRUCK",
    ownership: "OWNED",
    status: "ACTIVE",
    carrierAccountId: "c1",
    marketDriverName: "Ali",
    marketDriverPhone: "555",
    bodyType: "BOX",
  };
  it("taşeron olmayan araçta piyasa alanlarını boş gönderir", () => {
    expect(vehiclePayload(values, { refrigerated: true })).toMatchObject({
      carrierAccountId: null,
      marketDriverName: null,
      marketDriverPhone: null,
      bodyType: "BOX",
      refrigerated: true,
      trackingProviderId: null,
    });
  });
  it("taşeron araçta piyasa alanlarını gönderir", () => {
    expect(vehiclePayload({ ...values, ownership: "SUBCONTRACTED" }, {})).toMatchObject({
      carrierAccountId: "c1",
      marketDriverName: "Ali",
      marketDriverPhone: "555",
      refrigerated: false,
    });
  });
});
