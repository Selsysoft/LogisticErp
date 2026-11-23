// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { MaintenancePage } from "./MaintenancePage";
import { branch, page, pick, renderPage, signIn, vehicle } from "./testHelpers";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let services: unknown[] = [];

const service = (id: string, plate: string, type: string, status = "ACTIVE") => ({
  id,
  vehicleId: "v1",
  plate,
  branchId: "b1",
  companyId: "c1",
  type,
  date: "2026-06-15",
  odometerKm: 120000,
  previousKm: null,
  kmSincePrevious: null,
  serviceName: "Oto Usta",
  money: { amount: "1500.00", currency: "TRY" },
  nextDueKm: 135000,
  nextDueKmSuggested: false,
  nextDueDate: null,
  description: null,
  parts: [
    {
      name: "Yağ filtresi",
      quantity: 1,
      unitPrice: 300,
      total: 300,
      warrantyUntil: "2027-06-15",
      underWarranty: true,
    },
  ],
  vehicleExpenseId: "e1",
  expenseKind: "MAINTENANCE",
  status,
  reversedOn: null,
  warnings: null,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/maintenance/services/suggestion")) {
        return {
          previousServiceId: "s0",
          previousDate: "2026-01-10",
          previousKm: 105000,
          kmSincePrevious: 15000,
          suggestedNextDueKm: 135000,
          defaultWarrantyUntil: "2027-06-15",
        };
      }
      if (path.startsWith("/fleet/maintenance/services")) return page(services);
      if (path.startsWith("/fleet/vehicles")) return page([vehicle]);
      if (path.startsWith("/organization/branches")) return page([branch]);
      if (path === "/fleet/options") {
        return { suppliers: [{ id: "sup1", label: "Oto Usta Ltd." }], funds: [] };
      }
      if (path.startsWith("/finance/currencies")) return [{ code: "TRY", name: "Türk lirası" }];
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "new1" };
    },
  };
});

beforeEach(() => {
  calls.length = 0;
  services = [
    service("s1", "34 ABC 123", "PERIODIC_MAINTENANCE"),
    service("s2", "06 XYZ 987", "REPAIR", "REVERSED"),
  ];
  signIn(["FLEET_VIEW", "FLEET_EDIT"]);
});
afterEach(cleanup);

describe("MaintenancePage", () => {
  it("servisleri listeler; süzgeç kartlarını ve garanti etiketini sunar", async () => {
    renderPage(<MaintenancePage />);
    expect(await screen.findByText("06 XYZ 987")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Servis türü" })).toBeTruthy();
    expect(screen.getAllByText("Garantide").length).toBeGreaterThan(0);
  });

  it("aramayı sunucuya gönderir", async () => {
    renderPage(<MaintenancePage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.change(screen.getByLabelText(/Plaka, servis adı/), { target: { value: "oto" } });
    await waitFor(() => expect(calls.some((c) => c.path.includes("search=oto"))).toBe(true));
  });

  it("kayıt yokken boş durum ve ekleme düğmesi gösterir", async () => {
    services = [];
    renderPage(<MaintenancePage />);
    expect(await screen.findByText("Henüz bakım kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Servis ekle" }).length).toBeGreaterThan(0);
  });

  it("yetkisiz kullanıcıda ekleme ve iptal düğmesi yok", async () => {
    signIn(["FLEET_VIEW"]);
    renderPage(<MaintenancePage />);
    await screen.findByText("06 XYZ 987");
    expect(screen.queryByRole("button", { name: "Servis ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /servis kaydını iptal et/ })).toBeNull();
  });

  it("parça garantisi servis tarihinden bir yıl sonra DOLU gelir; tarih değişince izler", async () => {
    renderPage(<MaintenancePage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Servis ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Servis tarihi/), {
      target: { value: "15.06.2026" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Parça ekle" }));
    const warranty = within(dialog).getByLabelText("Garanti bitişi") as HTMLInputElement;
    expect(warranty.value).toBe("15.06.2027");
    fireEvent.change(within(dialog).getByLabelText(/Servis tarihi/), {
      target: { value: "01.03.2026" },
    });
    expect((within(dialog).getByLabelText("Garanti bitişi") as HTMLInputElement).value).toBe(
      "01.03.2027",
    );
  });

  it("araç ve km girilince sonraki bakım km önerilir; kayıt garantiyi ve öneriyi gönderir", async () => {
    renderPage(<MaintenancePage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Servis ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Servis tarihi/), {
      target: { value: "15.06.2026" },
    });
    await pick(dialog, /Araç/, "34 ABC 123");
    fireEvent.change(within(dialog).getByLabelText(/Araç km/), { target: { value: "120000" } });
    await waitFor(() =>
      expect((within(dialog).getByLabelText("Sonraki bakım km") as HTMLInputElement).value).toBe(
        "135000",
      ),
    );
    expect(await within(dialog).findByText(/Önceki bakım 105\.000,00 km/)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/Tutar/), { target: { value: "1500,50" } });
    await pick(dialog, /Tedarikçi$/, "Oto Usta Ltd.");
    fireEvent.click(within(dialog).getByRole("button", { name: "Parça ekle" }));
    fireEvent.change(within(dialog).getByLabelText(/Parça adı/), { target: { value: "Filtre" } });
    fireEvent.change(within(dialog).getByLabelText(/Birim fiyat/), { target: { value: "300" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/maintenance/services");
    const body = post.body as Record<string, unknown>;
    expect(body.nextDueKm).toBe("135000");
    expect(body.money).toEqual({ amount: "1500.50", currency: "TRY" });
    expect(body.supplierAccountId).toBe("sup1");
    expect((body.parts as { warrantyUntil: string }[])[0].warrantyUntil).toBe("2027-06-15");
  });

  it("zorunlu alanlar boşken kayıt göndermez ve hata gösterir", async () => {
    renderPage(<MaintenancePage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Servis ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Kırmızı işaretli alanları düzeltin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("iptali onaydan sonra gönderir", async () => {
    renderPage(<MaintenancePage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "34 ABC 123 15.06.2026 servis kaydını iptal et" }),
    );
    const confirmDialog = await screen.findByRole("dialog");
    fireEvent.click(within(confirmDialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(
        calls.some(
          (c) => c.method === "POST" && c.path === "/fleet/maintenance/services/s1/reverse",
        ),
      ).toBe(true),
    );
  });
});
