// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { PerDiemSection } from "../../operations/PerDiemSection";
import { Shipment } from "../../operations/types";
import { PerDiemTariffPage } from "./PerDiemTariffPage";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let tariffs: unknown[] = [];
let suggestion: unknown;

const TARIFF = {
  id: "t1",
  companyId: null,
  kind: "DAILY",
  scope: "ABROAD",
  amount: 50,
  currency: "EUR",
  validFrom: "2026-01-01",
  validTo: null,
  note: "Avrupa",
};

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.startsWith("/personnel/per-diem-tariffs")) return tariffs;
    if (path.includes("/per-diem")) return suggestion;
    if (path.startsWith("/finance/funds")) {
      return [{ id: "f1", name: "Merkez Kasa", currency: "TRY", companyId: "c1" }];
    }
    if (path.startsWith("/finance/exchange-rates/daily")) {
      return { date: "2026-11-25", currency: "EUR", effectiveRate: 40, effectiveSource: "TCMB" };
    }
    throw new Error(`beklenmeyen ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return {};
  },
}));

function login(permissions: string[]) {
  useAuthStore.setState({
    me: { id: "u", permissions, companies: [], branches: [] } as never,
  });
}

function wrap(node: React.ReactNode) {
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  tariffs = [TARIFF];
  login(["PAYROLL_VIEW", "PAYROLL_MANAGE"]);
});
afterEach(cleanup);

describe("Harcırah tarifesi ekranı", () => {
  it("listeler, arar ve süzgece uymayanda boş durum gösterir", async () => {
    wrap(<PerDiemTariffPage />);
    expect(await screen.findByText("50,00 EUR")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "zzz" } });
    expect(await screen.findByText("Süzgece uyan tarife yok.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "avrupa" } });
    expect(await screen.findByText("50,00 EUR")).toBeTruthy();
  });

  it("tarife formu yeni kaydı sunucuya gönderir", async () => {
    tariffs = [];
    wrap(<PerDiemTariffPage />);
    expect(await screen.findByText("Henüz harcırah tarifesi yok.")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Tarife ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Tutar/), { target: { value: "35,5" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/personnel/per-diem-tariffs");
    expect(post?.body).toMatchObject({
      kind: "DAILY",
      scope: "DOMESTIC",
      amount: 35.5,
      currency: "TRY",
      validTo: null,
    });
  });

  it("yönetim izni yoksa ekleme ve düzenleme yok", async () => {
    login(["PAYROLL_VIEW"]);
    wrap(<PerDiemTariffPage />);
    expect(await screen.findByText("50,00 EUR")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Tarife ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /^Düzenle/ })).toBeNull();
  });

  it("silme onayla DELETE gönderir", async () => {
    wrap(<PerDiemTariffPage />);
    fireEvent.click(await screen.findByRole("button", { name: /^Sil/ }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Sil" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "DELETE" && c.path.endsWith("/t1"))).toBe(true),
    );
  });
});

const SHIPMENT = { id: "s1", status: "DELIVERED" } as unknown as Shipment;

function sug(partial: Record<string, unknown> = {}) {
  return {
    shipmentId: "s1",
    shipmentNumber: "SF-1",
    shipmentStatus: "DELIVERED",
    delivered: true,
    scope: "ABROAD",
    drivers: [
      {
        driverId: "d1",
        driverName: "Ahmet Sürücü",
        kind: "DAILY",
        days: 4,
        tariffId: "t1",
        tariffAmount: 50,
        suggestedAmount: 200,
        currency: "EUR",
        perDiemId: null,
        status: null,
        approvedAmount: null,
      },
    ],
    ...partial,
  };
}

describe("Sefer harcırah bölümü", () => {
  it("öneriyi TL karşılığıyla gösterir; düzeltip onaylar", async () => {
    suggestion = sug();
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    expect(await screen.findByText("Ahmet Sürücü")).toBeTruthy();
    expect(await screen.findByText("8.000,00 TRY")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Düzelt ve onayla — Ahmet Sürücü" }));
    const dialog = await screen.findByRole("dialog");
    const amount = within(dialog).getByLabelText(/Tutar/) as HTMLInputElement;
    expect(amount.value).toBe("200");
    fireEvent.change(amount, { target: { value: "180" } });
    expect(await within(dialog).findByText(/7.200,00 TRY/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Onayla" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/shipment/shipments/s1/per-diem/approve");
    expect(post?.body).toMatchObject({ driverId: "d1", amount: 180, currency: "EUR" });
  });

  it("teslim edilmemişse uyarı verir ve onay düğmesi çıkmaz", async () => {
    suggestion = sug({ delivered: false });
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    expect(await screen.findByText(/teslim edildikten sonra/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Düzelt ve onayla/ })).toBeNull();
  });

  it("onaylı satırda durum görünür, onay düğmesi yok; yetkisizde düğme yok", async () => {
    suggestion = sug({
      drivers: [
        {
          ...sug().drivers[0],
          perDiemId: "pd1",
          status: "APPROVED",
          approvedAmount: 180,
        },
      ],
    });
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    expect(await screen.findByText("Onaylandı")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Düzelt ve onayla/ })).toBeNull();
  });

  it("onaylı hak edişi çapraz kurla öder", async () => {
    suggestion = sug({
      drivers: [{ ...sug().drivers[0], perDiemId: "pd1", status: "APPROVED", approvedAmount: 180 }],
    });
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    fireEvent.click(await screen.findByRole("button", { name: "Öde — Ahmet Sürücü" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Ödenecek hak ediş: 180,00 EUR")).toBeTruthy();
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Kasa \/ banka hesabı/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Merkez Kasa (TRY)" }));
    fireEvent.change(within(dialog).getByLabelText(/Çapraz kur/), { target: { value: "40" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Öde" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/personnel/per-diems/pd1/pay");
    expect(post?.body).toMatchObject({ fundAccountId: "f1", crossRate: 40 });
    expect(await screen.findByText("Harcırah ödendi.")).toBeTruthy();
  });

  it("ödenmiş hak edişte ödeme onayla geri alınır; yönetim izni yoksa düğme yok", async () => {
    suggestion = sug({
      drivers: [{ ...sug().drivers[0], perDiemId: "pd1", status: "PAID", approvedAmount: 180 }],
    });
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    fireEvent.click(await screen.findByRole("button", { name: "Ödemeyi geri al — Ahmet Sürücü" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Ödemeyi geri al" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")?.path).toBe("/personnel/per-diems/pd1/unpay");
    cleanup();
    login(["PAYROLL_VIEW"]);
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    expect(await screen.findByText("Ödendi")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Ödemeyi geri al/ })).toBeNull();
  });

  it("sürücü yoksa boş durum", async () => {
    suggestion = sug({ drivers: [] });
    wrap(<PerDiemSection shipment={SHIPMENT} />);
    expect(await screen.findByText("Bu seferde harcırah hakkı olan sürücü yok.")).toBeTruthy();
  });
});
