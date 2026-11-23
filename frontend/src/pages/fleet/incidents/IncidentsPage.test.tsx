// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { branch, page, pick, renderPage, signIn, vehicle } from "../maintenance/testHelpers";
import { IncidentsPage } from "./IncidentsPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let incidents: unknown[] = [];

const incident = (id: string, over: Record<string, unknown> = {}) => ({
  id,
  type: "TRAFFIC_FINE",
  date: "2026-11-10",
  location: "Bolu",
  vehicleId: "v1",
  plate: "34 ABC 123",
  driverId: "d1",
  driverName: "Ali Veli",
  money: { amount: "1000.00", currency: "TRY" },
  discountDeadline: null,
  discountDueSoon: false,
  paid: false,
  paidOn: null,
  documentNo: "TT-1",
  description: null,
  companyId: "c1",
  branchId: "b1",
  vehicleExpenseId: "e1",
  expenseKind: "FINE",
  driverShareId: null,
  driverShare: null,
  status: "ACTIVE",
  reversedOn: null,
  ...over,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/incidents/suggest-driver")) {
        const date = new URL(`http://x${path}`).searchParams.get("date");
        return date === "2026-11-01"
          ? { vehicleId: "v1", date, driverId: "d2", driverName: "Veli Can" }
          : { vehicleId: "v1", date, driverId: "d1", driverName: "Ali Veli" };
      }
      if (path.startsWith("/fleet/incidents")) return page(incidents);
      if (path.startsWith("/files?")) return [];
      if (path.startsWith("/finance/currencies")) return [{ code: "TRY", name: "Türk lirası" }];
      if (path.startsWith("/fleet/drivers")) {
        return page([
          { id: "d1", fullName: "Ali Veli", code: "S1" },
          { id: "d2", fullName: "Veli Can", code: "S2" },
        ]);
      }
      if (path.startsWith("/fleet/vehicles")) return page([vehicle]);
      if (path.startsWith("/organization/branches")) return page([branch]);
      if (path === "/fleet/options") {
        return { suppliers: [{ id: "sup1", label: "Vergi Dairesi" }], funds: [] };
      }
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
  incidents = [
    incident("i1"),
    incident("i2", {
      plate: "06 XYZ 987",
      discountDueSoon: true,
      discountDeadline: "2026-11-25",
      driverId: null,
      driverName: null,
    }),
  ];
  signIn(["FLEET_VIEW", "FLEET_EDIT"]);
});
afterEach(cleanup);

const openDetail = async (plate = "34 ABC 123") => {
  fireEvent.click(await screen.findByText(plate));
  return screen.findByRole("dialog");
};

describe("IncidentsPage", () => {
  it("olayları listeler; süzgeç kartları ve indirim uyarı etiketi vardır", async () => {
    renderPage(<IncidentsPage />);
    expect(await screen.findByText("06 XYZ 987")).toBeTruthy();
    for (const name of ["Tür", "Ödeme", "Plaka", "Sürücü", "Durum"]) {
      expect(screen.getByRole("heading", { name })).toBeTruthy();
    }
    expect(screen.getAllByText("İndirim bitiyor").length).toBeGreaterThan(0);
  });

  it("kayıt yokken boş durum ve ekleme düğmesi gösterir", async () => {
    incidents = [];
    renderPage(<IncidentsPage />);
    expect(await screen.findByText("Henüz ceza ya da hasar kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Ceza / hasar ekle" }).length).toBeGreaterThan(0);
  });

  it("araç zorunludur: araçsız kayıt gönderilmez", async () => {
    renderPage(<IncidentsPage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Ceza / hasar ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findAllByText("Bu alan zorunlu.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("araç seçilince o tarihteki sürücü önerilir; tarih değişince öneri yenilenir", async () => {
    renderPage(<IncidentsPage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Ceza / hasar ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Olay tarihi/), {
      target: { value: "10.11.2026" },
    });
    await pick(dialog, /Araç/, "34 ABC 123");
    expect(await within(dialog).findByText(/Öneri: Ali Veli/)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/Olay tarihi/), {
      target: { value: "01.11.2026" },
    });
    expect(await within(dialog).findByText(/Öneri: Veli Can/)).toBeTruthy();
    expect(
      calls.some((c) => c.path.includes("suggest-driver") && c.path.includes("date=2026-11-01")),
    ).toBe(true);
  });

  it("öneriyle gelen sürücü ve tutarla olayı kaydeder; elle seçim öneriyi bırakır", async () => {
    renderPage(<IncidentsPage />);
    await screen.findByText("06 XYZ 987");
    fireEvent.click(screen.getAllByRole("button", { name: "Ceza / hasar ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Araç/, "34 ABC 123");
    await within(dialog).findByText(/Öneri: Ali Veli/);
    fireEvent.change(within(dialog).getByLabelText(/Tutar/), { target: { value: "2500,75" } });
    await pick(dialog, /Cari \(ör\. vergi dairesi\)/, "Vergi Dairesi");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/incidents");
    expect(post.body).toMatchObject({
      vehicleId: "v1",
      driverId: "d1",
      branchId: "b1",
      paidBy: "SUPPLIER",
      supplierAccountId: "sup1",
      money: { amount: "2500.75", currency: "TRY" },
    });
  });

  it("Sürücüye yaz: boş tutar tam tutardır", async () => {
    renderPage(<IncidentsPage />);
    const detail = await openDetail();
    fireEvent.click(within(detail).getByRole("button", { name: "Sürücüye yaz" }));
    const share = (await screen.findAllByRole("dialog")).at(-1)!;
    fireEvent.click(within(share).getByRole("button", { name: "Yaz" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/incidents/i1/driver-share");
    expect((post.body as { amount: unknown }).amount).toBeNull();
  });

  it("Sürücüye yaz: kısmi tutar toplamı aşarsa ya da geçersizse reddeder, geçerliyse gönderir", async () => {
    renderPage(<IncidentsPage />);
    const detail = await openDetail();
    fireEvent.click(within(detail).getByRole("button", { name: "Sürücüye yaz" }));
    const share = (await screen.findAllByRole("dialog")).at(-1)!;
    const amount = within(share).getByLabelText(/Tutar \(TRY\)/);
    fireEvent.change(amount, { target: { value: "1500" } });
    fireEvent.click(within(share).getByRole("button", { name: "Yaz" }));
    expect(await within(share).findByText(/aşamaz/)).toBeTruthy();
    fireEvent.change(amount, { target: { value: "-3" } });
    expect(await within(share).findByText(/geçerli bir tutar/)).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(amount, { target: { value: "400,5" } });
    fireEvent.click(within(share).getByRole("button", { name: "Yaz" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect((calls.find((c) => c.method === "POST")!.body as { amount: string }).amount).toBe(
      "400.5",
    );
  });

  it("sürücüsüz olayda Sürücüye yaz düğmesi yoktur", async () => {
    renderPage(<IncidentsPage />);
    const detail = await openDetail("06 XYZ 987");
    expect(within(detail).queryByRole("button", { name: "Sürücüye yaz" })).toBeNull();
    expect(within(detail).getByText(/İndirimli ödeme son günü/)).toBeTruthy();
  });

  it("ödendi işaretler; iptali onaydan sonra gönderir", async () => {
    renderPage(<IncidentsPage />);
    const detail = await openDetail();
    fireEvent.click(within(detail).getByRole("button", { name: "Ödendi işaretle" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "POST" && c.path === "/fleet/incidents/i1/paid")).toBe(
        true,
      ),
    );
    fireEvent.click(within(detail).getByRole("button", { name: "İptal et" }));
    const confirm = (await screen.findAllByRole("dialog")).at(-1)!;
    fireEvent.click(within(confirm).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/fleet/incidents/i1/reverse"),
      ).toBe(true),
    );
  });

  it("yalnız görüntüleme izninde işlem düğmeleri yok", async () => {
    signIn(["FLEET_VIEW"]);
    renderPage(<IncidentsPage />);
    const detail = await openDetail();
    expect(within(detail).queryByRole("button", { name: "Ödendi işaretle" })).toBeNull();
    expect(within(detail).queryByRole("button", { name: "Sürücüye yaz" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Ceza / hasar ekle" })).toBeNull();
  });

  it("mali alan maskeliyse tutar tire gösterilir", async () => {
    incidents = [incident("i1", { money: null })];
    renderPage(<IncidentsPage />);
    expect(await screen.findByText("34 ABC 123")).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
  });
});
