// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// Paralel koşuda (tüm paket) çekmece + süzgeç çizimi 1 sn varsayılanı aşabilir.
configure({ asyncUtilTimeout: 5000 });

const ASSIGNMENT = {
  id: "a1",
  vehicleId: "v1",
  vehiclePlate: "34ABC01",
  driverId: "d1",
  driverName: "Ali Demir",
  validFrom: "2026-01-01",
  validTo: null as string | null,
  note: null,
};

const calls: string[] = [];
const requests: { method: string; path: string; body: unknown }[] = [];
const uploads: { path: string; file: string }[] = [];
let providers: { id: string; name: string }[] = [];
let driverAssignments: (typeof ASSIGNMENT)[] = [];

const downloads: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string, body?: unknown) => {
      downloads.push(`${path}|${name}|${body === undefined ? "" : JSON.stringify(body)}`);
    },
    apiGet: async (path: string) => {
      calls.push(path);
      return respond(path);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      requests.push({ method, path, body });
      if (method === "POST" && path.endsWith("/documents")) return { id: "doc9" };
      if (method === "POST" && path.endsWith("/drivers")) {
        driverAssignments = [
          {
            ...ASSIGNMENT,
            id: "a2",
            driverId: "d2",
            driverName: "Veli Kaya",
            validFrom: "2026-11-20",
          },
          ...driverAssignments.map((a) => ({ ...a, validTo: "2026-11-19" })),
        ];
      }
      return {};
    },
    apiUpload: async (path: string, form: FormData) => {
      uploads.push({ path, file: (form.get("file") as File).name });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { vehicleListPath } from "./vehicleApi";
import { vehiclePayload, VehiclesPage } from "./VehiclesPage";
import { facetRegion } from "../../components/filters/facetTestUtils";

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
  branchId: "b1",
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
  operation: {
    status: "IN_MAINTENANCE",
    note: "Servis randevusu",
    since: "2026-11-20T08:00:00Z",
  } as {
    status: string;
    note?: string;
    location?: string;
    since?: string;
  },
  missing: [{ code: "ODOMETER_MISSING", severity: "WARNING" }] as {
    code: string;
    severity: "WARNING" | "CRITICAL";
  }[],
  // Takım: v1 çekicisine v2 dorsesi bağlı.
  pairing: {
    trailerId: "v2",
    trailerPlate: "06DRS02",
    tractorId: null,
    tractorPlate: null,
    driverId: null,
    driverName: null,
  } as Record<string, string | null> | null,
};
const TRAILER = {
  ...VEHICLE,
  id: "v2",
  plate: "06DRS02",
  kind: "TRAILER",
  status: "ACTIVE",
  ownership: "SUBCONTRACTED",
  branchId: "b2",
  operation: { status: "UNLOADED_AVAILABLE", location: "Gebze" },
  missing: [] as { code: string; severity: "WARNING" | "CRITICAL" }[],
  pairing: {
    trailerId: null,
    trailerPlate: null,
    tractorId: "v1",
    tractorPlate: "34ABC01",
    driverId: null,
    driverName: null,
  } as Record<string, string | null> | null,
};

function respond(path: string): unknown {
  if (path.startsWith("/fleet/availability"))
    return [
      {
        subjectType: "VEHICLE",
        subjectId: "v1",
        name: "34ABC01",
        availability: "BLOCKED",
        issues: ["STATUS:MAINTENANCE", "EXPIRED:INSPECTION"],
      },
      {
        subjectType: "VEHICLE",
        subjectId: "v2",
        name: "06DRS02",
        availability: "AVAILABLE",
        issues: [],
      },
    ];
  if (path.startsWith("/fleet/vehicles?")) return page([VEHICLE, TRAILER]);
  if (path === "/fleet/vehicles/v1") return VEHICLE;
  if (path === "/fleet/vehicles/v1/drivers") return driverAssignments;
  if (path === "/fleet/vehicles/v1/trailers") return [];
  if (path.startsWith("/fleet/vehicles/v1/odometer-readings")) return page([]);
  if (path === "/fleet/VEHICLE/v1/documents")
    return [
      { id: "doc1", docType: "INSPECTION", number: "M-1", issuedOn: null, expiresOn: "2020-01-01" },
    ];
  if (path.endsWith("/blocks")) return [];
  if (path.startsWith("/files?ownerType=COMPLIANCE_DOCUMENT"))
    return [{ id: "f1", fileName: "muayene.pdf", sizeBytes: 10, createdBy: "u", createdAt: "" }];
  if (path.startsWith("/files")) return [];
  if (path.startsWith("/fleet/drivers"))
    return page([
      { id: "d1", code: "S1", fullName: "Ali Demir", status: "ACTIVE", currentVehicleId: "v1" },
      { id: "d2", code: "S2", fullName: "Veli Kaya", status: "ACTIVE" },
    ]);
  if (path.startsWith("/fleet/tracking-providers")) return providers;
  if (path.startsWith("/fleet/options")) return { suppliers: [], funds: [] };
  if (path.startsWith("/organization/branches"))
    return page([
      { id: "b1", name: "Merkez", companyId: "A", active: true },
      { id: "b2", name: "Mersin", companyId: "A", active: true },
    ]);
  throw new Error(`beklenmeyen istek ${path}`);
}

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

/**
 * Süzgeç testleri tüm araçları görür ("Tümü"); görünüm testleri adresi açıkça verir. Varsayılan
 * görünüm (adreste yok) Takımlar'dır.
 */
function renderPage(url = "/fleet/vehicles") {
  if (!url.includes("gorunum=")) url += (url.includes("?") ? "&" : "?") + "gorunum=tumu";
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <VehiclesPage />
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function choose(label: string, option: string) {
  fireEvent.mouseDown(screen.getByRole("combobox", { name: new RegExp(label) }));
  fireEvent.click(screen.getByRole("option", { name: option }));
}

const address = () => decodeURIComponent(screen.getByTestId("adres").textContent ?? "");
const rows = () => within(screen.getAllByRole("table")[0]).getAllByRole("row").slice(1);

beforeEach(() => {
  calls.length = 0;
  requests.length = 0;
  uploads.length = 0;
  providers = [];
  driverAssignments = [{ ...ASSIGNMENT }];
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
  it("tek istekte 200 kayıt; boş aramayı göndermez", () => {
    expect(vehicleListPath("")).toBe("/fleet/vehicles?page=0&size=200&sort=plate");
    expect(vehicleListPath(" 34 a ")).toBe(
      "/fleet/vehicles?page=0&size=200&sort=plate&search=34+a",
    );
  });
});

describe("VehiclesPage sorunluları öne getir (Paket 15)", { timeout: 30_000 }, () => {
  it("düğme adrese sira=sorun yazar ve istek sort=issue ile gider; bilgi metni görünür", async () => {
    renderPage();
    await screen.findByRole("button", { name: "34ABC01" });
    expect(calls.some((c) => c.includes("sort=issue"))).toBe(false);
    expect(screen.queryByText(/Sorunlu kayıtlar öne alındı/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Sorunluları öne getir" }));
    await waitFor(() => expect(address()).toContain("sira=sorun"));
    await waitFor(() => expect(calls).toContain("/fleet/vehicles?page=0&size=200&sort=issue"));
    expect(screen.getByText(/Sorunlu kayıtlar öne alındı/)).toBeTruthy();
  });
});

describe("VehiclesPage eksik durumu (P5-F4)", { timeout: 30_000 }, () => {
  it("eksiği olan satırda ikon, tam satırda yok; Durum süzgeci eksik olanı ayırır; çekmece başlığında ikon", async () => {
    renderPage();
    await screen.findByRole("button", { name: "34ABC01" });
    const first = rows().find((row) => within(row).queryByText("34ABC01"));
    const second = rows().find((row) => within(row).queryByText("06DRS02"));
    expect(within(first!).getByRole("img", { name: "1 eksik bilgi: Km kaydı yok" })).toBeTruthy();
    expect(within(second!).queryByRole("img", { name: /eksik bilgi/ })).toBeNull();

    const status = facetRegion("Durum");
    await waitFor(() => expect(within(status).getByLabelText("Eksik var (1)")).toBeTruthy());
    fireEvent.click(within(status).getByLabelText("Eksik var (1)"));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(address()).toContain("eksik=MISSING");
    const type = facetRegion("Eksik türü");
    expect(within(type).getByLabelText("Km kaydı yok (1)")).toBeTruthy();

    fireEvent.click(within(rows()[0]).getByText("34ABC01"));
    const title = await screen.findByRole("heading", { name: /34ABC01/ });
    expect(
      within(title.parentElement as HTMLElement).getByRole("img", {
        name: "1 eksik bilgi: Km kaydı yok",
      }),
    ).toBeTruthy();
  });
});

describe("VehiclesPage süzgeç (P4-UI1b)", { timeout: 30_000 }, () => {
  it("durum çipi, tür ve belge kartı istemcide süzer; adetler kaskad; süzgeç adreste", async () => {
    renderPage();
    expect(await screen.findByRole("button", { name: "34ABC01" })).toBeTruthy();
    expect(rows()).toHaveLength(2);
    expect(calls.filter((c) => c.startsWith("/fleet/vehicles?"))).toEqual([
      "/fleet/vehicles?page=0&size=200&sort=plate",
    ]);

    const chips = screen.getByTestId("arac-suzgec-cipler");
    fireEvent.click(within(chips).getByRole("button", { name: "Bakımda 1" }));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(address()).toContain("durum=MAINTENANCE");
    // Kaskad: tür kartı durum süzgeciyle sayılır (dorse 0, çekici 1).
    const kind = facetRegion("Tür");
    expect(within(kind).getByLabelText("Çekici (1)")).toBeTruthy();
    expect(within(kind).getByLabelText("Dorse (0)")).toBeTruthy();

    fireEvent.click(within(chips).getByRole("button", { name: "Bakımda 1" }));
    await waitFor(() => expect(rows()).toHaveLength(2));
    const docs = facetRegion("Belge durumu");
    await waitFor(() =>
      expect(within(docs).getByLabelText("Eksik ya da süresi dolmuş (1)")).toBeTruthy(),
    );
    fireEvent.click(within(docs).getByLabelText("Tam (1)"));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(within(rows()[0]).getByText("06DRS02")).toBeTruthy();
    expect(within(rows()[0]).getByText("Belgeler tam")).toBeTruthy();
    expect(address()).toContain("belge=tam");
  });

  it("adresteki süzgeçle açılır; iş yeri ve sahiplik kartları değer etiketleriyle", async () => {
    renderPage("/fleet/vehicles?isyeri=b2");
    await screen.findByRole("button", { name: "06DRS02" });
    expect(rows()).toHaveLength(1);
    const branch = facetRegion(/İş yeri/);
    await waitFor(() => expect(within(branch).getByLabelText("Mersin (1)")).toBeTruthy());
    const ownership = facetRegion("Sahiplik");
    expect(within(ownership).getByLabelText("Taşeron (1)")).toBeTruthy();
    expect(within(ownership).getByLabelText("Öz mal (0)")).toBeTruthy();
  });

  it("Excel düğmesi ekrandaki satırları (Takımlar: dorsesiz) kimlikle dosya ucuna taşır", async () => {
    downloads.length = 0;
    renderPage("/fleet/vehicles?gorunum=takimlar&ara=34");
    await screen.findByRole("button", { name: "34ABC01" });
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name, body] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/fleet/vehicles/export");
    expect(url.searchParams.get("kind")).toBeNull();
    expect(url.searchParams.get("search")).toBe("34");
    expect(url.searchParams.get("format")).toBe("XLSX");
    expect(name).toBe("arac-listesi.xlsx");
    // Dosya satırları ekran satırlarıyla aynı: Takımlar görünümünde dorse yok.
    expect(JSON.parse(body).ids).toEqual(["v1"]);
    expect(JSON.parse(body).ids).toHaveLength(rows().length);
  });

  it("Tümü görünümünde süzgeç yoksa kimlik gönderilmez (tüm satırlar sunucudan)", async () => {
    downloads.length = 0;
    renderPage("/fleet/vehicles?gorunum=tumu");
    await screen.findByRole("button", { name: "06DRS02" });
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, , body] = downloads[0].split("|");
    expect(new URL(path, "http://x").searchParams.get("format")).toBe("PDF");
    expect(body).toBe("");
  });

  it("serbest arama sunucuya gider ve adrese yazılır", async () => {
    renderPage();
    await screen.findByRole("button", { name: "34ABC01" });
    fireEvent.change(screen.getByRole("textbox", { name: "Ara" }), { target: { value: "34" } });
    await waitFor(() =>
      expect(calls).toContain("/fleet/vehicles?page=0&size=200&sort=plate&search=34"),
    );
    expect(address()).toContain("ara=34");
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
    // Paket 15 K3: soğutucu alanları yalnız dorsede ya da soğutmalı araçta.
    expect(within(dialog).getByLabelText(/Seyir/)).toBeTruthy();
    expect(within(dialog).queryByLabelText(/Soğutucu marka/)).toBeNull();
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Frigorifik" }));
    expect(await within(dialog).findByLabelText(/Soğutucu marka/)).toBeTruthy();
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

describe("Araç çekmecesi (P4-UI1b, tek ekran)", { timeout: 30_000 }, () => {
  const drawer = () => screen.getByRole("region", { name: "34ABC01 · Çekici" });

  it("satır çekmeceyi açar; sekme adreste; kapatınca süzgeç korunur", async () => {
    renderPage("/fleet/vehicles?tur=TRACTOR");
    fireEvent.click(await screen.findByRole("button", { name: "34ABC01" }));
    expect(await screen.findByRole("heading", { name: "34ABC01 · Çekici" })).toBeTruthy();
    expect(address()).toContain("arac=v1");
    expect(address()).toContain("sekme=genel");
    fireEvent.click(within(drawer()).getByRole("tab", { name: "Kilometre" }));
    await waitFor(() => expect(address()).toContain("sekme=km"));
    fireEvent.click(within(drawer()).getByRole("button", { name: "Kartı kapat" }));
    await waitFor(() => expect(address()).not.toContain("arac="));
    expect(address()).toContain("tur=TRACTOR");
  });

  it("belgeler sekmesi: kalan gün, tür seç + dosya yükle + bitiş tarihi", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=belgeler");
    const panel = await screen.findByRole("tabpanel");
    expect(await within(panel).findByText(/Süresi doldu \(\d+ gün önce\)/)).toBeTruthy();
    expect(await within(panel).findByRole("button", { name: "muayene.pdf" })).toBeTruthy();

    fireEvent.click(within(panel).getByRole("button", { name: "Belge ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(requests).toHaveLength(0);
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /^Belge/ }));
    fireEvent.click(await screen.findByRole("option", { name: "K belgesi" }));
    fireEvent.change(within(dialog).getByLabelText(/Bitiş/), { target: { value: "2027-05-01" } });
    const input = dialog.querySelector("input[type=file]") as HTMLInputElement;
    fireEvent.change(input, {
      target: { files: [new File(["x"], "k-belgesi.pdf", { type: "application/pdf" })] },
    });
    expect(within(dialog).getByText("k-belgesi.pdf")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));

    await waitFor(() => expect(uploads).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/VEHICLE/v1/documents",
      body: { docType: "K_CERTIFICATE", expiresOn: "2027-05-01", number: null },
    });
    expect(uploads[0]).toEqual({
      path: "/files?ownerType=COMPLIANCE_DOCUMENT&ownerId=doc9",
      file: "k-belgesi.pdf",
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("var olan belgeye satırdan dosya yüklenir", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=belgeler");
    const upload = await screen.findByRole("button", { name: "Muayene için dosya yükle" });
    const input = upload.querySelector("input[type=file]") as HTMLInputElement;
    fireEvent.change(input, { target: { files: [new File(["x"], "yeni.pdf")] } });
    await waitFor(() => expect(uploads).toHaveLength(1));
    expect(uploads[0].path).toBe("/files?ownerType=COMPLIANCE_DOCUMENT&ownerId=doc1");
  });

  it("eşleme sekmesi: sürücü değiştirilir, geçmişte eski ve yeni eşleme görünür", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=esleme");
    fireEvent.click(await screen.findByRole("button", { name: "Sürücü değiştir" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Sürücü/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Veli Kaya" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/vehicles/v1/drivers",
      body: { driverId: "d2" },
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(await within(drawer()).findByText("Bitti")).toBeTruthy();
    expect(within(drawer()).getAllByText("Veli Kaya").length).toBeGreaterThan(0);
  });

  it("km sekmesi: km girişi gönderilir", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=km");
    fireEvent.click(await screen.findByRole("button", { name: "Km gir" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/^Kilometre/), { target: { value: "130000" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toMatchObject({
      method: "POST",
      path: "/fleet/vehicles/v1/odometer-readings",
      body: { odometerKm: "130000" },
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
  const cooling = {
    coolingUnitBrand: "Thermo King",
    coolingUnitModel: "SLX E300",
    coolingUnitYear: "2019",
    coolingUnitSerial: "TK-1",
    registeredCompanyId: "co1",
    seyirInfo: "Avrupa",
  };
  it("soğutucu ünite dorsede ve soğutmalı araçta gönderilir (Paket 15 K3)", () => {
    expect(vehiclePayload({ ...values, ...cooling, kind: "TRAILER" }, {})).toMatchObject({
      coolingUnitBrand: "Thermo King",
      coolingUnitModel: "SLX E300",
      coolingUnitYear: "2019",
      coolingUnitSerial: "TK-1",
      registeredCompanyId: "co1",
      authorityCompanyId: null,
      seyirInfo: "Avrupa",
    });
    expect(vehiclePayload({ ...values, ...cooling }, { refrigerated: true })).toMatchObject({
      coolingUnitBrand: "Thermo King",
    });
  });
  it("soğutmasız çekicide soğutucu alanları boş gider; şirket ve seyir kalır", () => {
    expect(vehiclePayload({ ...values, ...cooling }, { refrigerated: false })).toMatchObject({
      coolingUnitBrand: null,
      coolingUnitModel: null,
      coolingUnitYear: null,
      coolingUnitSerial: null,
      registeredCompanyId: "co1",
      seyirInfo: "Avrupa",
    });
  });
});

describe("Araç listesi P4b-F2", { timeout: 30_000 }, () => {
  it("plaka kartı yok; güncel sürücü sürücü kartına bağlanır; satır tıklaması çekmeceyi açar", async () => {
    renderPage();
    await screen.findByRole("button", { name: "34ABC01" });
    expect(screen.queryByRole("region", { name: "Plaka" })).toBeNull();
    const link = await screen.findByRole("link", { name: "Ali Demir" });
    expect(link.getAttribute("href")).toBe("/fleet/drivers?surucu=d1");
    // Sürücü verisi tek istekte; araç başına eşleme isteği yok.
    expect(calls.filter((c) => c.startsWith("/fleet/drivers")).length).toBe(1);
    expect(calls.some((c) => c === "/fleet/vehicles/v2/drivers")).toBe(false);
    fireEvent.click(within(rows()[1]).getByText("Dorse"));
    await waitFor(() => expect(address()).toContain("arac=v2"));
    await waitFor(() => expect(rows()[1].getAttribute("aria-current")).toBe("true"));
  });

  it("araç kartında boş kasa tipi '—'; güncel sürücü bağlantı", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=genel");
    const panel = await screen.findByRole("tabpanel");
    const bodyType = await within(panel).findByText("Kasa tipi");
    expect(bodyType.nextElementSibling?.textContent).toBe("—");
    const driver = await within(panel).findByRole("link", { name: "Ali Demir" });
    expect(driver.getAttribute("href")).toBe("/fleet/drivers?surucu=d1");
  });

  it("süzgece uyan araç yoksa açıklamalı boş durum", async () => {
    renderPage("/fleet/vehicles?tur=VAN");
    expect(await screen.findByText("Süzgece uyan araç yok.")).toBeTruthy();
    expect(screen.getByText("Aramayı ya da seçili süzgeçleri temizleyin.")).toBeTruthy();
  });
});

describe("VehiclesPage operasyon durumu (P6-F4)", { timeout: 30_000 }, () => {
  it("satırda metinli durum çipi + yer/not; operasyon süzgeci istemcide süzer", async () => {
    renderPage();
    await screen.findByRole("button", { name: "34ABC01" });
    // Teknik durum ("Bakımda") ve operasyon durumu ("Bakımda") ayrı sütunlarda, ikisi de metinli.
    expect(within(rows()[0]).getAllByText("Bakımda")).toHaveLength(2);
    expect(within(rows()[0]).getByText("Not: Servis randevusu")).toBeTruthy();
    expect(within(rows()[1]).getByText("Boşaltmış, müsait")).toBeTruthy();
    const card = facetRegion("Operasyon durumu");
    await waitFor(() => expect(within(card).getByLabelText("Boşaltmış, müsait (1)")).toBeTruthy());
    fireEvent.click(within(card).getByLabelText("Boşaltmış, müsait (1)"));
    await waitFor(() => expect(rows()).toHaveLength(1));
    expect(within(rows()[0]).getByText("06DRS02")).toBeTruthy();
    expect(address()).toContain("operasyon=UNLOADED_AVAILABLE");
  });

  it("çekmecede Durumu ayarla: boş dönüşte + not PUT ile gider", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=genel");
    fireEvent.click(await screen.findByRole("button", { name: "Durumu ayarla" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText("Not"), {
      target: { value: "Dönüş yükü bekleniyor" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(requests.find((r) => r.path === "/fleet/vehicles/v1/operation-status")).toEqual({
        method: "PUT",
        path: "/fleet/vehicles/v1/operation-status",
        body: { status: "EMPTY_RETURN", note: "Dönüş yükü bekleniyor" },
      }),
    );
  });

  it("Elle durumu kaldır DELETE gönderir; yetkisizde düğme yok", async () => {
    renderPage("/fleet/vehicles?arac=v1&sekme=genel");
    fireEvent.click(await screen.findByRole("button", { name: "Durumu ayarla" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Elle durumu kaldır" }));
    await waitFor(() =>
      expect(
        requests.some(
          (r) => r.method === "DELETE" && r.path === "/fleet/vehicles/v1/operation-status",
        ),
      ).toBe(true),
    );
    cleanup();
    useAuthStore.setState({
      me: { ...useAuthStore.getState().me!, permissions: ["FLEET_VIEW"] },
    });
    renderPage("/fleet/vehicles?arac=v1&sekme=genel");
    await screen.findByRole("heading", { name: "34ABC01 · Çekici" });
    expect(screen.queryByRole("button", { name: "Durumu ayarla" })).toBeNull();
  });
});

describe("Araç görünümleri: Takımlar / Dorseler / Tümü", { timeout: 30_000 }, () => {
  it("Takımlar varsayılan: bağlı dorse çekici satırında, ayrı satır yok; eksikler birleşik", async () => {
    TRAILER.missing = [{ code: "REGISTRATION_IMAGE_MISSING", severity: "WARNING" }];
    renderPage("/fleet/vehicles?gorunum=takimlar");
    expect(await screen.findByRole("tab", { name: "Takımlar (1)", selected: true })).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Dorseler (1)" })).toBeTruthy();
    expect(screen.getByRole("tab", { name: "Tümü (2)" })).toBeTruthy();
    expect(rows()).toHaveLength(1);
    const team = rows()[0];
    expect(within(team).getByRole("button", { name: "06DRS02 dorse kartını aç" })).toBeTruthy();
    // Çekicinin km eksiği + dorsenin ruhsat görseli eksiği tek ikonda.
    expect(within(team).getByRole("img", { name: /2 eksik/ })).toBeTruthy();

    fireEvent.click(within(team).getByRole("button", { name: "06DRS02 dorse kartını aç" }));
    await waitFor(() => expect(address()).toContain("arac=v2"));
    TRAILER.missing = [];
  });

  it("Dorseler: yalnız dorseler, bağlı olduğu çekiciyle; sekme adrese yazılır", async () => {
    renderPage("/fleet/vehicles?gorunum=takimlar");
    fireEvent.click(await screen.findByRole("tab", { name: "Dorseler (1)" }));
    await waitFor(() => expect(address()).toContain("gorunum=dorseler"));
    expect(rows()).toHaveLength(1);
    expect(
      within(rows()[0]).getByRole("button", { name: "34ABC01 çekici kartını aç" }),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole("tab", { name: "Takımlar (1)" }));
    await waitFor(() => expect(address()).not.toContain("gorunum="));
  });
});
