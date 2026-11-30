// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { adminGet, adminRequest } from "./adminApi";
import { parseLimit, TenantLimitsDialog } from "./TenantLimitsDialog";
import type { Plan, TenantLimits, TenantOverview } from "./types";

vi.mock("./adminApi", async (original) => ({
  ...(await original<typeof import("./adminApi")>()),
  adminGet: vi.fn(),
  adminRequest: vi.fn(),
}));

const get = vi.mocked(adminGet);
const request = vi.mocked(adminRequest);

const TENANT = { id: "t1", name: "Acme", planId: "p1" } as TenantOverview;
const PLAN: Plan = {
  id: "p1",
  code: "STD",
  name: "Standart",
  monthlyPrice: 100,
  currency: "TRY",
  maxUsers: 10,
  maxVehicles: 50,
  maxShipmentsMonth: null,
  maxCompanies: 2,
  maxBranches: 5,
  maxDriverSeats: 3,
  active: true,
};
const LIMITS: TenantLimits = {
  tenantId: "t1",
  maxUsers: 15,
  maxVehicles: null,
  maxShipmentsMonth: null,
  maxCompanies: null,
  maxBranches: null,
  maxDriverSeats: null,
};

let onSaved: () => void;

function renderDialog(plan: Plan | null = PLAN) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  onSaved = vi.fn();
  render(
    <QueryClientProvider client={client}>
      <TenantLimitsDialog tenant={TENANT} plan={plan} onClose={vi.fn()} onSaved={onSaved} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  get.mockReset();
  request.mockReset();
  get.mockResolvedValue(LIMITS);
  request.mockImplementation(async (_m, _p, body) => ({ tenantId: "t1", ...(body as object) }));
});

afterEach(cleanup);

describe("kiracıya özel sınırlar (DA 3.15)", { timeout: 30_000 }, () => {
  it("boş değer null; tam sayı ≥ 1 dışı hatalı", () => {
    expect(parseLimit("")).toBeNull();
    expect(parseLimit(" 12 ")).toBe(12);
    expect(parseLimit("0")).toBeUndefined();
    expect(parseLimit("1.5")).toBeUndefined();
    expect(parseLimit("-3")).toBeUndefined();
  });

  it("mevcut değerleri doldurur, planın değerini yanında gösterir", async () => {
    renderDialog();
    const users = (await screen.findByLabelText("Kullanıcı")) as HTMLInputElement;
    expect(get).toHaveBeenCalledWith("/tenants/t1/limits");
    expect(users.value).toBe("15");
    expect(screen.getByText("Plan: 10")).toBeTruthy();
    expect(screen.getByText("Plan: 50")).toBeTruthy();
    expect(screen.getByText("Plan: sınırsız")).toBeTruthy();
    expect((screen.getByLabelText("Araç") as HTMLInputElement).value).toBe("");
  });

  it("boş alan null (plana döner), dolu alan sayı olarak gönderilir", async () => {
    renderDialog();
    fireEvent.change(await screen.findByLabelText("Kullanıcı"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Araç"), { target: { value: "80" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("PUT", "/tenants/t1/limits", {
        maxUsers: null,
        maxVehicles: 80,
        maxShipmentsMonth: null,
        maxCompanies: null,
        maxBranches: null,
        maxDriverSeats: null,
      }),
    );
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
  });

  it("sürücü hesabı sınırı araç sınırından ayrı alandır ve planın değeri yanında görünür", async () => {
    renderDialog();
    const seats = (await screen.findByLabelText("Sürücü hesabı")) as HTMLInputElement;
    expect(seats.value).toBe("");
    expect(screen.getByText("Plan: 3")).toBeTruthy();
    fireEvent.change(seats, { target: { value: "7" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith(
        "PUT",
        "/tenants/t1/limits",
        expect.objectContaining({ maxDriverSeats: 7, maxVehicles: null }),
      ),
    );
  });

  it("0 girilirse hata gösterir ve kaydetmez", async () => {
    renderDialog();
    fireEvent.change(await screen.findByLabelText("Şirket"), { target: { value: "0" } });
    expect(screen.getByText("En az 1 olmalı.")).toBeTruthy();
    const save = screen.getByRole("button", { name: "Kaydet" }) as HTMLButtonElement;
    expect(save.disabled).toBe(true);
    expect(request).not.toHaveBeenCalled();
  });

  it("plansız kiracıda da form açılır ve plan yok yazar", async () => {
    renderDialog(null);
    await screen.findByLabelText("Kullanıcı");
    expect(screen.getAllByText("Plan atanmamış")).toHaveLength(6);
  });
});
