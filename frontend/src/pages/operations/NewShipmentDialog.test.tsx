// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
/** P9-B5: açıkken onaysız sefer kaydı 409 DUPLICATE_TRIP_OTHER_BRANCH alır. */
const duplicate = { on: false };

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
        if (duplicate.on && !(body as { confirmDuplicate?: boolean }).confirmDuplicate) {
          throw new original.ApiError(409, {
            code: "DUPLICATE_TRIP_OTHER_BRANCH",
            message: "Mükerrer",
            details: ["branch=A1 Merkez", "branch=B1 Merkez"],
            traceId: null,
          });
        }
        return { id: "s5", legs: [{ id: "l5" }] };
      }
      if (path === "/fleet/assignment-suggestions") {
        return [
          {
            vehicle: { id: "v9", plate: "06XY99" },
            trailer: { id: "t9", plate: "06DR09" },
            driver: { id: "d9", fullName: "Mehmet Kaya" },
            eligible: true,
            readyTeam: true,
            reasons: [],
            note: null,
            operation: { status: "UNLOADED_AVAILABLE", location: "Gebze" },
          },
        ];
      }
      return { leg: null, warnings: [] };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { NewShipmentDialog, suggestionBody, validate } from "./NewShipmentDialog";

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
  duplicate.on = false;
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

  it("öneri paneli: güzergâh + yük girilince öneri gelir, tek tıkla atama araç/dorse/sürücüyü doldurur", async () => {
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/uygun takımlar burada listelenir/)).toBeTruthy();
    await pick(dialog, /Müşteri/, "Müşteri AŞ");
    await pick(dialog, /İş yeri/, "Merkez");
    fireEvent.change(within(dialog).getByLabelText(/Çıkış/), { target: { value: "İstanbul" } });
    fireEvent.change(within(dialog).getByLabelText(/Varış/), { target: { value: "Ankara" } });
    fireEvent.change(within(dialog).getByLabelText(/Ağırlık/), { target: { value: "12000" } });
    fireEvent.click(
      await within(dialog).findByRole("button", { name: "06XY99 takımını ata" }, { timeout: 5000 }),
    );
    // 2026-12-03: dorse ve sürücü ayrı aramalı alanlarda görünür ve değiştirilebilir.
    await waitFor(() =>
      expect((within(dialog).getByLabelText("Dorse") as HTMLInputElement).value).toBe("06DR09"),
    );
    expect((within(dialog).getByLabelText("Sürücü") as HTMLInputElement).value).toBe("Mehmet Kaya");
    const suggest = calls.find((c) => c.path === "/fleet/assignment-suggestions");
    expect(suggest?.body).toMatchObject({
      origin: "İstanbul",
      destination: "Ankara",
      weightKg: "12000",
      dangerousGoods: false,
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalledWith("s5", "genel"));
    expect(calls.find((c) => c.path === "/shipment/legs/l5/assign")?.body).toEqual({
      vehicleId: "v9",
      trailerId: "t9",
      driverId: "d9",
      useFleetDefaults: true,
    });
  });

  it("FLEET_VIEW yoksa öneri paneli görünmez", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByText("Önerilen araç ve sürücü")).toBeNull();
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
    // 2026-12-03: dorse ve sürücü ayrı aramalı alanlarda görünür ve değiştirilebilir.
    await waitFor(() =>
      expect((within(dialog).getByLabelText("Dorse") as HTMLInputElement).value).toBe("34DR02"),
    );
    expect((within(dialog).getByLabelText("Sürücü") as HTMLInputElement).value).toBe("Ali Veli");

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

  it("başka iş yerinde mükerrer sefer uyarısı onaylanınca confirmDuplicate ile yinelenir (P9-B5)", async () => {
    duplicate.on = true;
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Müşteri/, "Müşteri AŞ");
    await pick(dialog, /İş yeri/, "Merkez");
    fireEvent.change(within(dialog).getByLabelText(/Çıkış/), { target: { value: "İstanbul" } });
    fireEvent.change(within(dialog).getByLabelText(/Varış/), { target: { value: "Ankara" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    const alert = await within(dialog).findByRole("alert");
    expect(alert.textContent).toContain("A1 Merkez, B1 Merkez");
    expect(onCreated).not.toHaveBeenCalled();
    expect(calls.filter((c) => c.path === "/shipment/shipments")[0]?.body).toMatchObject({
      confirmDuplicate: false,
    });
    fireEvent.click(within(alert).getByRole("button", { name: "Yine de kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalledWith("s5", "genel"));
    expect(calls.filter((c) => c.path === "/shipment/shipments")[1]?.body).toMatchObject({
      confirmDuplicate: true,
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

describe("suggestionBody", () => {
  const base = {
    origin: "A",
    destination: "B",
    plannedPickup: "2026-11-24T08:00",
    plannedDelivery: "2026-11-25T08:00",
    weightKg: "1,5",
  };
  it("eksik alan ya da ters tarih null; tam alan gövde üretir", () => {
    expect(suggestionBody({ ...base, origin: "" }, false)).toBeNull();
    expect(suggestionBody({ ...base, weightKg: "" }, false)).toBeNull();
    expect(suggestionBody({ ...base, plannedDelivery: "2026-11-23T08:00" }, false)).toBeNull();
    expect(suggestionBody(base, true)).toEqual({
      from: "2026-11-24",
      to: "2026-11-25",
      origin: "A",
      destination: "B",
      weightKg: "1.5",
      dangerousGoods: true,
    });
  });
});

async function fillBasics(dialog: HTMLElement) {
  await pick(dialog, /Müşteri/, "Müşteri AŞ");
  await pick(dialog, /İş yeri/, "Merkez");
  fireEvent.change(within(dialog).getByLabelText(/Çıkış/), { target: { value: "İstanbul" } });
  fireEvent.change(within(dialog).getByLabelText(/Varış/), { target: { value: "Ankara" } });
}

describe("Durak satırları ve bekleme (P9-F1)", { timeout: 30_000 }, () => {
  it("en çok 3 durak eklenir; 4. durak eklenemez, silinince yeniden eklenir", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    const add = within(dialog).getByRole("button", { name: "Durak ekle" });
    fireEvent.click(add);
    fireEvent.click(add);
    fireEvent.click(add);
    expect(within(dialog).getAllByRole("group", { name: /\. durak$/ })).toHaveLength(3);
    expect((add as HTMLButtonElement).disabled).toBe(true);
    expect(within(dialog).getByText(/en çok 3 durak/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "2. durağı sil" }));
    expect(within(dialog).getAllByRole("group", { name: /\. durak$/ })).toHaveLength(2);
    expect((add as HTMLButtonElement).disabled).toBe(false);
  });

  it("bekleme tutarı saat x ücret olarak anında hesaplanır; durak masrafı ve bekleme gönderilir", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FINANCIAL_VIEW"]);
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillBasics(dialog);
    fireEvent.change(within(dialog).getByLabelText("Bekleme (saat)"), { target: { value: "4,5" } });
    fireEvent.change(within(dialog).getByLabelText("Saat ücreti"), { target: { value: "200" } });
    expect((await within(dialog).findByTestId("yeni-bekleme-tutari")).textContent).toMatch(
      /Bekleme tutarı: 900/,
    );
    fireEvent.click(within(dialog).getByRole("button", { name: "Durak ekle" }));
    fireEvent.change(within(dialog).getByLabelText("1. durak adı"), {
      target: { value: "Gebze Depo" },
    });
    fireEvent.change(within(dialog).getByLabelText("1. durak müşteri masrafı"), {
      target: { value: "150,5" },
    });
    fireEvent.change(within(dialog).getByLabelText("1. durak masraf açıklaması"), {
      target: { value: "Forklift" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalledWith("s5", "genel"));
    const created = calls.find((c) => c.path === "/shipment/shipments");
    // Saat ücreti girilince bekleme fiyata gönderilmez: tek kaynak ayrı kalemdir (çift sayım yok).
    expect(created?.body).toMatchObject({
      waitingHours: null,
      stops: [
        {
          kind: "PICKUP",
          name: "Gebze Depo",
          chargeAmount: 150.5,
          chargeCurrency: "TRY",
          chargeDescription: "Forklift",
        },
      ],
    });
    expect(calls.find((c) => c.path === "/shipment/shipments/s5/waiting")?.body).toEqual({
      hours: 4.5,
      hourlyRate: 200,
    });
  });

  it("FINANCIAL_VIEW yoksa masraf ve saat ücreti alanı yok; yalnız saat gider", async () => {
    const onCreated = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillBasics(dialog);
    expect(within(dialog).queryByLabelText("Saat ücreti")).toBeNull();
    expect(within(dialog).queryByTestId("yeni-bekleme-tutari")).toBeNull();
    fireEvent.click(within(dialog).getByRole("button", { name: "Durak ekle" }));
    expect(within(dialog).queryByLabelText("1. durak müşteri masrafı")).toBeNull();
    fireEvent.change(within(dialog).getByLabelText("1. durak şehri"), {
      target: { value: "Gebze" },
    });
    fireEvent.change(within(dialog).getByLabelText("Bekleme (saat)"), { target: { value: "2" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onCreated).toHaveBeenCalled());
    const created = calls.find((c) => c.path === "/shipment/shipments");
    expect(created?.body).toMatchObject({ waitingHours: "2", stops: [{ city: "Gebze" }] });
    expect(JSON.stringify(created?.body)).not.toContain("chargeAmount");
    expect(calls.some((c) => c.path.endsWith("/waiting"))).toBe(false);
  });

  it("yeri boş durak ve yarım bekleme (yalnız saat) gönderimi engeller", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FINANCIAL_VIEW"]);
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    await fillBasics(dialog);
    fireEvent.change(within(dialog).getByLabelText("Bekleme (saat)"), { target: { value: "3" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText(/Saat ve saat ücretini birlikte girin/)).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText("Saat ücreti"), { target: { value: "100" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Durak ekle" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(
      await within(dialog).findByText("Durak adı girin ya da nokta kartı seçin."),
    ).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });
});
