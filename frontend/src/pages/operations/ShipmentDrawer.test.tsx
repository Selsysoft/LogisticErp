// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let status = "IN_TRANSIT";
let assignError: unknown = null;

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
      if (path.endsWith("/assign") && assignError) {
        throw assignError;
      }
      return /\/(assign|swap)$/.test(path) ? { leg: null, warnings: [] } : {};
    },
  };
});

import "../../i18n";
import { ApiError } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { ShipmentDrawer } from "./ShipmentDrawer";
import { changesOf, parseAmount } from "./ShipmentDrawer";

const money = (amount: string) => ({ amount, currency: "TRY" });

const LEG_BASE = {
  origin: "İstanbul",
  destination: "Ankara",
  plannedStart: "2026-11-21T08:00:00Z",
  plannedEnd: "2026-11-22T08:00:00Z",
  transportMode: "ROAD",
  vehicleId: null,
  vehiclePlate: null,
  trailerId: null,
  trailerPlate: null,
  driverId: null,
  driverName: null,
  carrierAccountId: null,
  carrierName: null,
  carrierPlate: null,
  carrierTrailerPlate: null,
  carrierDriverName: null,
  carrierDriverPhone: null,
  startOdometer: null,
  endOdometer: null,
  actualKm: null,
};

let extra: Record<string, unknown> = {};

function shipment() {
  return {
    ...extra,
    id: "s1",
    number: "SF-1",
    accountId: "a1",
    accountName: "Müşteri AŞ",
    status,
    origin: "İstanbul",
    destination: "Ankara",
    plannedPickup: "2026-11-21T08:00:00Z",
    plannedDelivery: "2026-11-22T08:00:00Z",
    net: money("1000"),
    total: money("1200"),
    vat: money("200"),
    withholding: money("0"),
    branchId: "b1",
    shipperName: "Gönderen",
    shipperAddress: null,
    consigneeName: "Alan",
    consigneeAddress: null,
    vehicleType: null,
    distanceKm: 450,
    notes: null,
    breakdown: { components: [] },
    international: false,
    originCountry: null,
    destinationCountry: null,
    incoterm: null,
    liabilityPolicy: null,
    senderInstructions: null,
    attachedDocuments: null,
    totalWeightKg: 20000,
    tonnage: 20,
    nextSteps: [
      {
        target: "DELIVERED",
        action: "STATUS",
        primary: true,
        allowed: false,
        reasonCode: "POD_REQUIRED",
        reason: "Teslim kanıtı girilmeden teslim edildi yapılamaz.",
      },
      {
        target: "CANCELLED",
        action: "STATUS",
        primary: false,
        allowed: true,
        reasonCode: null,
        reason: null,
      },
    ],
    cargo: [
      {
        id: "c1",
        description: "Demir",
        quantity: 10,
        packaging: "Palet",
        weightKg: 12000,
        grossWeightKg: 27000,
        tareWeightKg: 15000,
        receiptNo: "F-77",
        weighbridgeNo: "K-9",
        volumeM3: null,
        adrClass: null,
        unNumber: null,
      },
      {
        id: "c2",
        description: "Çelik",
        quantity: 4,
        packaging: null,
        weightKg: 8000,
        grossWeightKg: null,
        tareWeightKg: null,
        receiptNo: null,
        weighbridgeNo: null,
        volumeM3: null,
        adrClass: null,
        unNumber: null,
      },
    ],
    legs: [
      {
        ...LEG_BASE,
        id: "l1",
        sequenceNo: 1,
        vehicleId: "v1",
        vehiclePlate: "34AB01",
        driverId: "d1",
        driverName: "Ali Veli",
        startOdometer: 1000,
        endOdometer: 1250,
        actualKm: 250,
      },
      {
        ...LEG_BASE,
        id: "l2",
        sequenceNo: 2,
        origin: "Ankara",
        destination: "Kayseri",
        carrierAccountId: "t1",
        carrierName: "Taşeron Ltd",
        carrierPlate: "34TS01",
        carrierTrailerPlate: "34TS02",
        carrierDriverName: "Veli Usta",
        carrierDriverPhone: "05551112233",
      },
    ],
  };
}

function respond(path: string): unknown {
  if (path === "/shipment/shipments/s1") {
    return shipment();
  }
  if (path === "/shipment/shipments/s1/change-log") {
    return [
      {
        id: "g1",
        entity: "SHIPMENT",
        entityId: "s1",
        field: "consigneeName",
        oldValue: "Eski Alıcı",
        newValue: "Alan",
        reason: "Müşteri istedi",
        createdBy: "ops@acme",
        createdAt: "2026-11-20T09:00:00Z",
      },
      {
        id: "g2",
        entity: "LEG",
        entityId: "l1",
        field: "vehicle",
        oldValue: "06CD99",
        newValue: "34AB01",
        reason: null,
        createdBy: "ops@acme",
        createdAt: "2026-11-20T10:00:00Z",
      },
    ];
  }
  if (path === "/shipment/options") {
    return {
      customers: [{ id: "a1", label: "Müşteri AŞ" }],
      carriers: [{ id: "t1", label: "Taşeron Ltd" }],
      costAccounts: [],
      tariffs: [],
      taxRates: [{ id: "k20", label: "KDV %20" }],
      acceptedQuoteLines: [],
    };
  }
  if (path === "/shipment/legs/l1/candidates") {
    return {
      vehicles: [
        {
          subjectType: "VEHICLE",
          subjectId: "v1",
          name: "34AB01",
          availability: "AVAILABLE",
          issues: [],
        },
      ],
      trailers: [],
      drivers: [
        {
          subjectType: "DRIVER",
          subjectId: "d1",
          name: "Ali Veli",
          availability: "AVAILABLE",
          issues: [],
        },
      ],
    };
  }
  if (path.startsWith("/files?")) {
    return [];
  }
  throw new Error(`yanıt yok ${path}`);
}

function LocationProbe() {
  return <div data-testid="location">{useLocation().search}</div>;
}

function renderDrawer(search: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/operations/shipments${search}`]}>
        <ShipmentDrawer />
        <LocationProbe />
      </MemoryRouter>
    </QueryClientProvider>,
  );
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

const written = (method: string) => calls.filter((c) => c.method === method);

beforeEach(() => {
  calls.length = 0;
  status = "IN_TRANSIT";
  assignError = null;
  extra = {};
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FLEET_VIEW"]);
});

afterEach(cleanup);

describe("Sefer çekmecesi (DA-1 1.15 + D-10)", { timeout: 30_000 }, () => {
  it("toplam alacak (navlun + bekleme + durak masrafı) özet satırında; mali alan yoksa yok (P9-F1)", async () => {
    extra = { receivable: money("1350") };
    const { unmount } = renderDrawer("?sefer=s1");
    expect((await screen.findByTestId("sefer-alacagi-ozet")).textContent).toMatch(
      /Sefer alacağı: .*1\.350,00/,
    );
    unmount();
    extra = { receivable: null };
    renderDrawer("?sefer=s1");
    await screen.findByRole("heading", { name: "Sefer SF-1" });
    expect(screen.queryByTestId("sefer-alacagi-ozet")).toBeNull();
  });

  it("sekme URL'den açılır, sekme değişimi URL'ye yazılır; yük sekmesinde tonaj toplamı", async () => {
    renderDrawer("?sefer=s1&sekme=yuk");
    const tab = await screen.findByRole("tab", { name: "Yük" });
    expect(tab.getAttribute("aria-selected")).toBe("true");
    expect(await screen.findByRole("heading", { name: "Sefer SF-1" })).toBeTruthy();
    const total = await screen.findByTestId("cargo-total");
    expect(total.textContent).toBe("Toplam: 20.000,00 kg · 20,00 ton");
    const table = screen.getByRole("table");
    expect(within(table).getByText("F-77")).toBeTruthy();
    expect(within(table).getByText("K-9")).toBeTruthy();
    expect(within(table).getByText("27.000,00")).toBeTruthy();
    // Yoldaki seferde kalem eklenmez, tartım alanları düzenlenir; neden yazılı.
    expect(screen.queryByRole("button", { name: "Kalem ekle" })).toBeNull();
    expect(screen.getByText(/yalnız miktar ve tartım bilgileri değişir/)).toBeTruthy();

    fireEvent.click(screen.getByRole("tab", { name: "Günlük" }));
    await waitFor(() =>
      expect(screen.getByTestId("location").textContent).toBe("?sefer=s1&sekme=gunluk"),
    );
    expect(await screen.findByText("Eski Alıcı → Alan")).toBeTruthy();
    expect(screen.getByText("06CD99 → 34AB01")).toBeTruthy();
    expect(screen.getByText("Müşteri istedi")).toBeTruthy();
    expect(screen.getByText("Etap")).toBeTruthy();
  });

  it("teslim sekmesi: PAYROLL_VIEW yoksa harcırah bölümü yok, istek atılmaz", async () => {
    renderDrawer("?sefer=s1&sekme=teslim");
    expect(await screen.findByRole("heading", { name: "Sefer SF-1" })).toBeTruthy();
    await waitFor(() =>
      expect(calls.some((c) => c.path.startsWith("/shipment/shipments/s1/pod"))).toBe(true),
    );
    expect(calls.some((c) => c.path.includes("/per-diem"))).toBe(false);
    expect(screen.queryByRole("heading", { name: /Harcırah/ })).toBeNull();
  });

  it("bilinmeyen sekme Genel açılır; kapatınca parametreler silinir", async () => {
    renderDrawer("?sefer=s1&sekme=xyz&durum=a");
    const tab = await screen.findByRole("tab", { name: "Genel" });
    expect(tab.getAttribute("aria-selected")).toBe("true");
    fireEvent.click(screen.getByRole("button", { name: "Çekmeceyi kapat" }));
    await waitFor(() => expect(screen.getByTestId("location").textContent).toBe("?durum=a"));
  });

  it("yoldaki seferde kilitli alan pasif ve nedeni yazılı; yalnız değişen alan gönderilir", async () => {
    renderDrawer("?sefer=s1&sekme=genel");
    const origin = await screen.findByLabelText("Çıkış");
    expect((origin as HTMLInputElement).disabled).toBe(true);
    expect(screen.getAllByText(/yalnız alıcı, teslim tarihi, fiyat ve not değişir/).length).toBe(8);
    const consignee = screen.getByLabelText("Alıcı") as HTMLInputElement;
    expect(consignee.disabled).toBe(false);

    // Sıradaki adım: teslim kanıtı yokken pasif ve nedeni yazılı.
    const deliver = screen.getByRole("button", { name: "Teslim edildi yap" }) as HTMLButtonElement;
    expect(deliver.disabled).toBe(true);
    expect(screen.getByText("Teslim kanıtı girilmeden teslim edildi yapılamaz.")).toBeTruthy();

    fireEvent.change(consignee, { target: { value: "Yeni Alıcı" } });
    fireEvent.change(screen.getByLabelText("Değişiklik nedeni"), {
      target: { value: "Müşteri istedi" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(written("PATCH")).toHaveLength(1));
    expect(written("PATCH")[0]).toEqual({
      method: "PATCH",
      path: "/shipment/shipments/s1",
      body: { consigneeName: "Yeni Alıcı", reason: "Müşteri istedi" },
    });
  });

  it("teslim edilmiş seferde yalnız not ve fiyat açık", async () => {
    status = "INVOICED";
    renderDrawer("?sefer=s1&sekme=genel");
    const notes = await screen.findByLabelText("Not");
    expect((notes as HTMLInputElement).disabled).toBe(false);
    expect((screen.getByLabelText("Alıcı") as HTMLInputElement).disabled).toBe(true);
    expect(screen.getByText(/Faturası kesilmiş seferin fiyatı değişmez/)).toBeTruthy();
    // Her kilitli alanda tekrarlanan "yalnız not değişir" yazısı gösterilmez.
    expect(screen.queryByText(/yalnız not değişir/)).toBeNull();
  });

  it("etaplar: km ve taşeron bilgisi görünür, km girişi ve araç değişimi", async () => {
    renderDrawer("?sefer=s1&sekme=etaplar");
    expect(await screen.findByText("1.000,00 → 1.250,00 (250,00 km)")).toBeTruthy();
    expect(screen.getByText("Taşeron: Taşeron Ltd")).toBeTruthy();
    expect(screen.getByText("34TS01 / 34TS02 · Veli Usta · 05551112233")).toBeTruthy();
    // Yoldaki seferde atama yok, araç değişimi var; taşeron etabında km/değişim yok.
    expect(screen.queryByRole("button", { name: "Araç ve sürücü ata · 1" })).toBeNull();
    expect(screen.getByRole("button", { name: "Araç değiştir · 1" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Araç değiştir · 2" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Km gir · 2" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Km gir · 1" }));
    const dialog = await screen.findByRole("dialog");
    expect((within(dialog).getByLabelText("Başlangıç km") as HTMLInputElement).value).toBe("1000");
    fireEvent.change(within(dialog).getByLabelText("Bitiş km"), { target: { value: "1300" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(written("PUT")).toHaveLength(1));
    expect(written("PUT")[0]).toEqual({
      method: "PUT",
      path: "/fleet/legs/l1/odometer",
      body: { startOdometer: "1000", endOdometer: "1300" },
    });
  });

  it("araç değişiminde neden zorunlu; belge politikası 422 eksik listesi okunur", async () => {
    assignError = new ApiError(422, {
      code: "DOCUMENTS_INVALID",
      message: "Belgeler geçersiz",
      details: ["34AB01 · EXPIRED:K_CERTIFICATE"],
      traceId: null,
    } as never);
    renderDrawer("?sefer=s1&sekme=etaplar");
    fireEvent.click(await screen.findByRole("button", { name: "Araç değiştir · 1" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(await within(dialog).findByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Bu alan zorunlu.")).toBeTruthy();
    expect(calls.some((c) => c.path.endsWith("/swap"))).toBe(false);

    fireEvent.change(within(dialog).getByLabelText(/Değişiklik nedeni/), {
      target: { value: "Arıza" },
    });
    const defaults = within(dialog).getByRole("checkbox", {
      name: /araç eşlemesinden gelsin/,
    }) as HTMLInputElement;
    expect(defaults.checked).toBe(true);
    fireEvent.click(defaults);
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.path === "/shipment/legs/l1/swap")).toBe(true));
    const swap = calls.find((c) => c.path === "/shipment/legs/l1/swap");
    expect(swap?.body).toEqual({
      vehicleId: "v1",
      trailerId: null,
      driverId: "d1",
      useFleetDefaults: false,
      location: null,
      reason: "Arıza",
      plannedEnd: null,
    });
  });

  it("gecikmiş etapta değişim tahmini varışı gönderir", async () => {
    renderDrawer("?sefer=s1&sekme=etaplar");
    fireEvent.click(await screen.findByRole("button", { name: "Araç değiştir · 1" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(await within(dialog).findByLabelText(/Değişiklik nedeni/), {
      target: { value: "Arıza" },
    });
    fireEvent.change(within(dialog).getByLabelText(/Tahmini varış/), {
      target: { value: "2026-11-23T10:00" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.path === "/shipment/legs/l1/swap")).toBe(true));
    const swap = calls.find((c) => c.path === "/shipment/legs/l1/swap");
    expect((swap?.body as { plannedEnd: string }).plannedEnd).toBe(
      new Date("2026-11-23T10:00").toISOString(),
    );
  });

  it("vergi oranıyla kayıttan sonra oran sıfırlanır; sonraki not kaydı fiyat göndermez", async () => {
    status = "PLANNED";
    renderDrawer("?sefer=s1&sekme=genel");
    const net = (await screen.findByLabelText(/Net/)) as HTMLInputElement;
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Vergi oranı" }));
    fireEvent.click(await screen.findByRole("option", { name: "KDV %20" }));
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(written("PATCH")).toHaveLength(1));
    expect(written("PATCH")[0].body).toEqual({ price: { net: 1000, taxRateId: "k20" } });
    expect(net.value).toBe("1000");

    fireEvent.change(screen.getByLabelText("Not"), { target: { value: "Kapı 2" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(written("PATCH")).toHaveLength(2));
    expect(written("PATCH")[1].body).toEqual({ notes: "Kapı 2" });
  });

  it("geçersiz net tutar gönderilmez", async () => {
    status = "PLANNED";
    renderDrawer("?sefer=s1&sekme=genel");
    fireEvent.change(await screen.findByLabelText(/Net/), { target: { value: "12a" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText(/Geçerli bir tutar/)).toBeTruthy();
    expect(written("PATCH")).toHaveLength(0);
  });

  it("planlı seferde atama; 422 DOCUMENTS_INVALID eksik belgeyi okunur listeler", async () => {
    status = "PLANNED";
    assignError = new ApiError(422, {
      code: "DOCUMENTS_INVALID",
      message: "Belgeler geçersiz",
      details: ["34AB01 · EXPIRED:K_CERTIFICATE"],
      traceId: null,
    } as never);
    renderDrawer("?sefer=s1&sekme=etaplar");
    fireEvent.click(await screen.findByRole("button", { name: "Araç ve sürücü ata · 1" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(await within(dialog).findByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText(/Belge politikası atamayı engelledi/)).toBeTruthy();
    expect(within(dialog).getByText("34AB01: Süresi dolmuş: K belgesi")).toBeTruthy();
    expect(calls.find((c) => c.path === "/shipment/legs/l1/assign")?.body).toMatchObject({
      vehicleId: "v1",
      useFleetDefaults: true,
    });
  });
});

describe("changesOf", () => {
  const initial = {
    accountId: "a1",
    origin: "A",
    destination: "B",
    shipperName: "",
    shipperAddress: "",
    consigneeName: "X",
    consigneeAddress: "",
    plannedPickup: "2026-11-21T11:00",
    plannedDelivery: "2026-11-22T11:00",
    vehicleType: "",
    distanceKm: "450",
    notes: "eski",
    net: "1000",
    taxRateId: "",
    reason: "",
  };

  it("boş metin temizler, fiyat değişince price gönderilir, değişiklik yoksa boş", () => {
    expect(changesOf(initial, { ...initial })).toEqual({});
    expect(changesOf(initial, { ...initial, notes: "", net: "1250,5" })).toEqual({
      notes: "",
      price: { net: 1250.5, taxRateId: null },
    });
    expect(changesOf(initial, { ...initial, distanceKm: "", reason: "x" })).toEqual({});
  });

  it("net boşsa fiyat gönderilmez; Türkçe binlik ayırıcı okunur", () => {
    expect(changesOf(initial, { ...initial, net: "" })).toEqual({});
    expect(changesOf(initial, { ...initial, net: "1.234,56" })).toEqual({
      price: { net: 1234.56, taxRateId: null },
    });
    expect(parseAmount("1.234,56")).toBe(1234.56);
    expect(parseAmount("1250.5")).toBe(1250.5);
    expect(parseAmount("")).toBeNull();
    expect(Number.isNaN(parseAmount("12a"))).toBe(true);
  });
});
