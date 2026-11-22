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
      if (path === "/shipment/shipments") {
        return { id: "s5", legs: [{ id: "l5" }] };
      }
      return { leg: null, warnings: [] };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { NewShipmentDialog, validate } from "./NewShipmentDialog";

function respond(path: string): unknown {
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "a1", label: "Müşteri AŞ" }],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [],
      acceptedQuoteLines: [],
    };
  }
  if (path.startsWith("/organization/branches")) {
    return { content: [{ id: "b1", name: "Merkez", companyId: "co1", active: true }] };
  }
  if (path === "/finance/currencies") {
    return [{ code: "TRY", name: "Türk lirası" }];
  }
  if (path.startsWith("/fleet/vehicles?")) {
    return {
      content: [
        { id: "v1", plate: "34AB01", kind: "TRACTOR" },
        { id: "t1", plate: "34DR02", kind: "TRAILER" },
      ],
    };
  }
  if (path.startsWith("/fleet/vehicles/v1/current-assignment")) {
    return { driverId: "d1", driverName: "Ali Veli", trailerId: "t1", trailerPlate: "34DR02" };
  }
  throw new Error(`yanıt yok ${path}`);
}

function login(permissions: string[]) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions,
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
}

function renderDialog(onCreated = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <NewShipmentDialog onClose={() => undefined} onCreated={onCreated} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return onCreated;
}

async function pick(dialog: HTMLElement, label: RegExp, option: string) {
  fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: label }));
  fireEvent.click(await screen.findByRole("option", { name: option }));
}

beforeEach(() => {
  calls.length = 0;
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("Sade yeni sefer formu (DA-1 1.15)", { timeout: 30_000 }, () => {
  it("alanlar başlıklı gruplarda (P5-F2b): müşteri/iş yeri, güzergâh/tarih, yük/araç", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    const party = within(dialog).getByRole("group", { name: "Müşteri ve iş yeri" });
    expect(
      within(party).getByRole("heading", { level: 3, name: "Müşteri ve iş yeri" }),
    ).toBeTruthy();
    const route = within(dialog).getByRole("group", { name: "Güzergâh ve tarih" });
    expect(within(route).getByLabelText(/Çıkış/)).toBeTruthy();
    expect(within(route).getByLabelText(/Varış/)).toBeTruthy();
    const cargo = within(dialog).getByRole("group", { name: "Yük ve araç" });
    expect(within(cargo).getByRole("combobox", { name: "Araç" })).toBeTruthy();
  });

  it("gelişmiş alanlar katlı; zorunlu alan boşsa gönderilmez", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    const advanced = within(dialog).getByRole("button", { name: "Gelişmiş alanlar" });
    expect(advanced.getAttribute("aria-expanded")).toBe("false");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect((await within(dialog).findAllByText("Bu alan zorunlu.")).length).toBe(4);
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("araç seçilince eşlemeden sürücü/dorse gösterilir, sefer açılınca ilk etaba atanır", async () => {
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Müşteri/, "Müşteri AŞ");
    await pick(dialog, /İş yeri/, "Merkez");
    fireEvent.change(within(dialog).getByLabelText(/Çıkış/), { target: { value: "İstanbul" } });
    fireEvent.change(within(dialog).getByLabelText(/Varış/), { target: { value: "Ankara" } });

    const vehicle = within(dialog).getByRole("combobox", { name: "Araç" });
    fireEvent.change(vehicle, { target: { value: "34ab" } });
    const options = await within(
      await screen.findByRole("listbox", { name: "Araç" }),
    ).findAllByRole("option");
    // Dorse çekici/kamyon seçiminde listelenmez.
    expect(options.map((o) => o.textContent)).toEqual(["34AB01"]);
    fireEvent.click(options[0]);
    expect(await within(dialog).findByText("Sürücü: Ali Veli · Dorse: 34DR02")).toBeTruthy();

    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalledWith("s5", "genel"));
    const assign = calls.find((c) => c.path === "/shipment/legs/l5/assign");
    expect(assign?.body).toEqual({ vehicleId: "v1", useFleetDefaults: true });
    const created = calls.find((c) => c.path === "/shipment/shipments");
    expect(created?.body).toMatchObject({
      accountId: "a1",
      branchId: "b1",
      origin: "İstanbul",
      destination: "Ankara",
      cargo: [],
    });
  });

  it("validate: sayı alanı biçimi denetlenir", () => {
    const base = {
      accountId: "a",
      branchId: "b",
      origin: "o",
      destination: "d",
      plannedPickup: "2026-11-21T10:00",
      plannedDelivery: "2026-11-22T10:00",
    };
    expect(validate(base)).toEqual({});
    expect(validate({ ...base, weightKg: "12,5", pallets: "3" })).toEqual({});
    expect(validate({ ...base, weightKg: "abc", pallets: "1.5" })).toEqual({
      weightKg: "amount",
      pallets: "amount",
    });
  });
});
