// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { BreakdownsPage } from "./BreakdownsPage";
import { branch, page, pick, renderPage, signIn, vehicle } from "./testHelpers";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let rows: unknown[] = [];

const breakdown = (id: string, open: boolean) => ({
  id,
  branchId: "b1",
  vehicleId: "v1",
  plate: "34 ABC 123",
  type: "ENGINE",
  occurredAt: "2026-11-20T08:00:00Z",
  locationKind: "ON_ROAD",
  location: "Bolu TEM",
  serviceInAt: "2026-11-20T12:00:00Z",
  serviceOutAt: open ? null : "2026-11-21T12:00:00Z",
  shipmentId: null,
  shipmentNumber: "SF-100",
  description: null,
  open,
  downtimeMinutes: open ? 90 : 1740,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/maintenance/breakdowns")) return page(rows);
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
  rows = [breakdown("a1", true), breakdown("a2", false)];
  signIn(["FLEET_VIEW", "FLEET_EDIT"]);
});
afterEach(cleanup);

describe("BreakdownsPage", () => {
  it("arızaları süzgeçlerle listeler; süren duruş etiketli, süre gün/saat gösterilir", async () => {
    renderPage(<BreakdownsPage />);
    expect(await screen.findAllByText("Bolu TEM", { exact: false })).toBeTruthy();
    for (const name of ["Duruş", "Arıza türü", "Yer", "Plaka"]) {
      expect(screen.getByRole("heading", { name })).toBeTruthy();
    }
    expect(screen.getByText("Duruş sürüyor", { selector: ".MuiChip-label" })).toBeTruthy();
    expect(screen.getByText("1 gün 5 sa")).toBeTruthy();
    expect(screen.getByText("1 sa 30 dk")).toBeTruthy();
  });

  it("kayıt yokken boş durum ve ekleme düğmesi gösterir", async () => {
    rows = [];
    renderPage(<BreakdownsPage />);
    expect(await screen.findByText("Henüz arıza kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Arıza ekle" }).length).toBeGreaterThan(0);
  });

  it("servis çıkışı girişsiz ya da girişten önce olamaz", async () => {
    renderPage(<BreakdownsPage />);
    await screen.findAllByText("Bolu TEM", { exact: false });
    fireEvent.click(screen.getAllByRole("button", { name: "Arıza ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Araç/, "34 ABC 123");
    fireEvent.change(within(dialog).getByLabelText(/Arıza zamanı/), {
      target: { value: "2026-11-23T08:00" },
    });
    fireEvent.change(within(dialog).getByLabelText("Servisten çıkış"), {
      target: { value: "2026-11-23T09:00" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText(/servise giriş zamanı da girilmeli/)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText("Servise giriş"), {
      target: { value: "2026-11-23T10:00" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText(/girişten önce olamaz/)).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("geçerli arızayı anlık olarak gönderir", async () => {
    renderPage(<BreakdownsPage />);
    await screen.findAllByText("Bolu TEM", { exact: false });
    fireEvent.click(screen.getAllByRole("button", { name: "Arıza ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    await pick(dialog, /Araç/, "34 ABC 123");
    fireEvent.change(within(dialog).getByLabelText(/Arıza zamanı/), {
      target: { value: "2026-11-23T08:00" },
    });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Tesiste" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/maintenance/breakdowns");
    expect(post.body).toMatchObject({
      vehicleId: "v1",
      branchId: "b1",
      locationKind: "AT_FACILITY",
      type: "ENGINE",
    });
    expect((post.body as { occurredAt: string }).occurredAt).toMatch(/Z$/);
  });

  it("mevcut arızayı düzenler (PUT)", async () => {
    renderPage(<BreakdownsPage />);
    const buttons = await screen.findAllByRole("button", { name: /arıza kaydını düzenle/ });
    fireEvent.click(buttons[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    expect(calls.find((c) => c.method === "PUT")!.path).toBe("/fleet/maintenance/breakdowns/a1");
  });
});
