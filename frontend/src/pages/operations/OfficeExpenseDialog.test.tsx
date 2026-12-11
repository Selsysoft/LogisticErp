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
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { OfficeExpenseDialog } from "./OfficeExpenseDialog";

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/drivers")) {
    return {
      content: [
        { id: "d0", code: "S0", fullName: "Başka Sürücü", accountId: "a0" },
        { id: "d1", code: "S1", fullName: "Ali Veli", accountId: "a1", currentVehicleId: "v1" },
      ],
      totalElements: 2,
    };
  }
  if (method === "GET" && path.startsWith("/finance/currencies")) return [{ code: "TRY" }];
  if (method === "GET" && path === "/shipment/options") return { customers: [], carriers: [] };
  if (method === "GET" && path.includes("/costs")) return [];
  if (method === "GET" && path.startsWith("/shipment/shipments")) {
    return {
      content: [
        {
          id: "s-closed",
          number: "SV-1",
          customerName: "M1",
          status: "CLOSED",
          driverNames: ["Ali Veli"],
        },
        {
          id: "s-cancelled",
          number: "SV-2",
          customerName: "M2",
          status: "CANCELLED",
          driverNames: ["Ali Veli"],
        },
      ],
      totalElements: 2,
    };
  }
  if (method === "GET") return { content: [], totalElements: 0 };
  return { id: "e1", status: "APPROVED" };
}

function renderDialog(onSaved = vi.fn()) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <QueryClientProvider client={client}>
      <OfficeExpenseDialog
        preset={{
          shipmentId: "s1",
          shipmentLabel: "SF-1 · Hatay → Moskova",
          driverNames: ["Ali Veli"],
        }}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    </QueryClientProvider>,
  );
  return onSaved;
}

const posts = () => calls.filter((c) => c.method === "POST");

beforeEach(() => {
  calls.length = 0;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FLEET_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("operasyondan hızlı sürücü masrafı (2026-12-03)", { timeout: 30_000 }, () => {
  it("sefer ve sürücü dolu açılır; onaylayarak kaydet varsayılan işaretli", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    await waitFor(() => expect(within(dialog).getByDisplayValue("Ali Veli (S1)")).toBeTruthy());
    expect(within(dialog).getByText("SF-1 · Hatay → Moskova")).toBeTruthy();
    expect((within(dialog).getByLabelText(/Onaylayarak kaydet/) as HTMLInputElement).checked).toBe(
      true,
    );
  });

  it("paylaştır anahtarı pay düzenleyicisini açar; paylar onayla tek istekte gider", async () => {
    const onSaved = renderDialog();
    const dialog = await screen.findByRole("dialog");
    await within(dialog).findByDisplayValue("Ali Veli (S1)");
    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "1000" } });
    fireEvent.click(within(dialog).getByLabelText("Masrafı paylaştır"));
    await within(dialog).findByText(/Paylaştırılan masraf kayıtla birlikte onaylanır/);
    const save = within(dialog).getByRole("button", { name: "Kaydet" });
    await waitFor(() => expect(save).toHaveProperty("disabled", false));
    fireEvent.click(save);
    await waitFor(() => expect(posts()).toHaveLength(1));
    const body = posts()[0].body as Record<string, unknown>;
    expect(posts()[0].path).toBe("/shipment/driver-expenses");
    expect(body.driverId).toBe("d1");
    expect(body.shipmentId).toBe("s1");
    expect(body.vehicleId).toBe("v1");
    expect(body.approve).toBe(true);
    expect(body.shares).toEqual([expect.objectContaining({ party: "CUSTOMER" })]);
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
  });

  it("DA-22: yakıt seçilince araç yakıt kaydına yönlendirir; masraf olarak kaydedilmez", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    await within(dialog).findByDisplayValue("Ali Veli (S1)");
    expect(within(dialog).queryByTestId("yakit-yonlendirme")).toBeNull();
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Gider türü/ }));
    fireEvent.click(
      within(await screen.findByRole("listbox")).getByRole("option", { name: "Yakıt" }),
    );
    const notice = await within(dialog).findByTestId("yakit-yonlendirme");
    expect(within(notice).getByRole("button", { name: "Yakıt kaydı aç" })).toBeTruthy();
    expect(within(dialog).getByRole("button", { name: "Kaydet" })).toHaveProperty("disabled", true);
    expect(posts()).toHaveLength(0);
  });

  it("paylaştırmasız ve onaysız kayıt eski gövdeyle gider", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    await within(dialog).findByDisplayValue("Ali Veli (S1)");
    fireEvent.change(within(dialog).getByLabelText(/^Tutar/), { target: { value: "250" } });
    fireEvent.click(within(dialog).getByLabelText(/Onaylayarak kaydet/));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(posts()).toHaveLength(1));
    const body = posts()[0].body as Record<string, unknown>;
    expect(body.approve).toBeUndefined();
    expect(body.shares).toBeUndefined();
  });

  it("kapanmış seferleri listede gösterir, iptal edilenleri gizler", async () => {
    renderDialog();
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /^Sefer/ }));
    const listbox = await screen.findByRole("listbox");
    expect(within(listbox).getByRole("option", { name: /SV-1/ })).toBeTruthy();
    expect(within(listbox).queryByRole("option", { name: /SV-2/ })).toBeNull();
  });
});
