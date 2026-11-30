// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { adminGet, adminRequest } from "./adminApi";
import { TenantPaymentsDialog } from "./TenantPaymentsDialog";
import type { TenantOverview, TenantPayment } from "./types";

vi.mock("./adminApi", async (original) => ({
  ...(await original<typeof import("./adminApi")>()),
  adminGet: vi.fn(),
  adminRequest: vi.fn(),
}));

const get = vi.mocked(adminGet);
const request = vi.mocked(adminRequest);
const TENANT = { id: "t1", name: "Acme" } as TenantOverview;
const PAYMENT: TenantPayment = {
  id: "p1",
  tenantId: "t1",
  paidOn: "2026-11-20",
  amount: 1500,
  currency: "TRY",
  note: "Havale",
  recordedBy: "admin@x.test",
};

function renderDialog() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <TenantPaymentsDialog tenant={TENANT} onClose={vi.fn()} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  get.mockReset();
  request.mockReset();
});
afterEach(cleanup);

describe("kiracı son ödemeleri (P12-B2)", { timeout: 30_000 }, () => {
  it("kayıtları listeler", async () => {
    get.mockResolvedValue([PAYMENT]);
    renderDialog();
    expect(await screen.findByText("Havale")).toBeTruthy();
    expect(get).toHaveBeenCalledWith("/tenants/t1/payments");
    expect(screen.getByText("20.11.2026")).toBeTruthy();
    expect(screen.getByText("admin@x.test")).toBeTruthy();
  });

  it("boş durumda açıklama ve ekleme düğmesi gösterir", async () => {
    get.mockResolvedValue([]);
    renderDialog();
    expect(await screen.findByText("Bu kiracı için kayıtlı ödeme yok.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Ödeme ekle" })).toBeTruthy();
  });

  it("ödeme ekler ve listeyi yeniler", async () => {
    get.mockResolvedValue([]);
    request.mockResolvedValue(PAYMENT);
    renderDialog();
    fireEvent.click(await screen.findByRole("button", { name: "Ödeme ekle" }));
    fireEvent.change(await screen.findByLabelText(/Ödeme tarihi/), {
      target: { value: "20.11.2026" },
    });
    fireEvent.change(screen.getByLabelText(/Tutar/), { target: { value: "1500,00" } });
    fireEvent.change(screen.getByLabelText(/Not/), { target: { value: "Havale" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(request).toHaveBeenCalled());
    const [method, path, body] = request.mock.calls[0];
    expect(method).toBe("POST");
    expect(path).toBe("/tenants/t1/payments");
    expect(body).toMatchObject({ currency: "TRY", note: "Havale" });
    await waitFor(() => expect(get.mock.calls.length).toBeGreaterThan(1));
  });
});
