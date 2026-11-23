// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { branch, page, pick, renderPage, signIn, vehicle } from "./testHelpers";
import { TyresPage } from "./TyresPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let tyres: unknown[] = [];

const tyre = (id: string, serial: string, mounted: boolean) => ({
  id,
  branchId: "b1",
  brand: "Michelin",
  size: "315/80 R22.5",
  serialNo: serial,
  quantity: 1,
  purchasedOn: null,
  vehicleExpenseId: null,
  note: null,
  mounted,
  currentVehicleId: mounted ? "v1" : null,
  currentPlate: mounted ? "34 ABC 123" : null,
  currentPosition: mounted ? "Ön sol" : null,
  totalKm: 12500,
  mounts: mounted
    ? [
        {
          id: "m1",
          vehicleId: "v1",
          plate: "34 ABC 123",
          mountedOn: "2026-05-01",
          mountKm: 100000,
          position: "Ön sol",
          removedOn: null,
          removeKm: null,
          kmUsed: 12500,
          open: true,
        },
      ]
    : [],
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/maintenance/tyres")) return page(tyres);
      if (path.startsWith("/fleet/vehicles")) return page([vehicle]);
      if (path.startsWith("/organization/branches")) return page([branch]);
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
  tyres = [tyre("t1", "SN-1", true), tyre("t2", "SN-2", false)];
  signIn(["FLEET_VIEW", "FLEET_EDIT"]);
});
afterEach(cleanup);

describe("TyresPage", () => {
  it("lastikleri listeler; durum, marka, ebat ve plaka süzgeçleri vardır", async () => {
    renderPage(<TyresPage />);
    expect(await screen.findByText("SN-2")).toBeTruthy();
    for (const name of ["Durum", "Marka", "Ebat", "Takılı araç"]) {
      expect(screen.getByRole("heading", { name })).toBeTruthy();
    }
    expect(screen.getByText("34 ABC 123 · Ön sol")).toBeTruthy();
  });

  it("kayıt yokken boş durum ve lastik ekle düğmesi gösterir", async () => {
    tyres = [];
    renderPage(<TyresPage />);
    expect(await screen.findByText("Henüz lastik kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Lastik ekle" }).length).toBeGreaterThan(0);
  });

  it("depodaki lastiği araca takar (km araç km'sinden gelir, pozisyon gönderilir)", async () => {
    renderPage(<TyresPage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "Michelin 315/80 R22.5 SN-2 lastiğini tak" }),
    );
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Araç$/, "34 ABC 123");
    await waitFor(() =>
      expect((within(dialog).getByLabelText(/Araç km/) as HTMLInputElement).value).toBe("120000"),
    );
    fireEvent.change(within(dialog).getByLabelText("Pozisyon"), { target: { value: "Arka sağ" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Tak" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/maintenance/tyres/t2/mount");
    expect(post.body).toMatchObject({ vehicleId: "v1", km: "120000", position: "Arka sağ" });
  });

  it("takma için araç seçilmeden göndermez", async () => {
    renderPage(<TyresPage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "Michelin 315/80 R22.5 SN-2 lastiğini tak" }),
    );
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Tak" }));
    expect(await within(dialog).findAllByText("Bu alan zorunlu.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("sökümde km takma km'sinden küçükse reddeder, geçerliyse söker", async () => {
    renderPage(<TyresPage />);
    fireEvent.click(
      await screen.findByRole("button", { name: "Michelin 315/80 R22.5 SN-1 lastiğini sök" }),
    );
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Araç km/), { target: { value: "99000" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Sök" }));
    expect(await within(dialog).findByText(/küçük olamaz/)).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText(/Araç km/), { target: { value: "112500" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Sök" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/maintenance/tyres/t1/unmount");
    expect(post.body).toMatchObject({ km: "112500" });
  });

  it("yeni lastiği kaydeder", async () => {
    renderPage(<TyresPage />);
    await screen.findByText("SN-2");
    fireEvent.click(screen.getAllByRole("button", { name: "Lastik ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Marka/), { target: { value: "Pirelli" } });
    fireEvent.change(within(dialog).getByLabelText(/Ebat/), { target: { value: "295/80 R22.5" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")!.body).toMatchObject({
      brand: "Pirelli",
      size: "295/80 R22.5",
      quantity: 1,
      branchId: "b1",
    });
  });

  it("yalnız görüntüleme izninde takma düğmesi yok", async () => {
    signIn(["FLEET_VIEW"]);
    renderPage(<TyresPage />);
    await screen.findByText("SN-2");
    expect(screen.queryByRole("button", { name: /lastiğini tak/ })).toBeNull();
  });
});
