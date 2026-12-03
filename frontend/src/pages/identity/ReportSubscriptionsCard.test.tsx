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
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 10_000 });
vi.setConfig({ testTimeout: 30_000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let subscriptions: unknown[] = [];

function respond(call: Call): unknown {
  if (call.method === "GET" && call.path === "/me/report-subscriptions") return subscriptions;
  if (call.method === "GET" && call.path === "/me/report-subscriptions/reports") {
    return [
      { key: "TRIP_PROFITABILITY", title: "Sefer kârlılığı", periodic: true },
      { key: "FINANCE_POSITION", title: "Finansal durum", periodic: false },
    ];
  }
  if (call.path.startsWith("/organization/branches")) return { content: [] };
  return {};
}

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
import { ReportSubscriptionsCard } from "./ReportSubscriptionsCard";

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
    } as never,
  });
}

function renderCard() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ReportSubscriptionsCard />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  subscriptions = [];
});
afterEach(cleanup);

describe("K11 rapor aboneliklerim", () => {
  it("izni olmayana kart çizilmez ve istek yapılmaz", () => {
    login(["FLEET_VIEW"]);
    renderCard();
    expect(screen.queryByText("Rapor aboneliklerim")).toBeNull();
    expect(calls.length).toBe(0);
  });

  it("boş durumda ekleme önerilir; ekleme POST gövdesini kurar", async () => {
    login(["REPORT_VIEW"]);
    renderCard();
    await screen.findByText("Henüz rapor aboneliğiniz yok.");
    fireEvent.click(screen.getByRole("button", { name: "Abonelik ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Rapor/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Sefer kârlılığı" }));
    fireEvent.click(within(dialog).getByRole("radio", { name: "PDF" }));
    fireEvent.click(within(dialog).getByRole("radio", { name: "Aylık" }));
    fireEvent.change(within(dialog).getByLabelText("Ayın günü"), { target: { value: "5" } });
    fireEvent.change(within(dialog).getByLabelText("Saat (0–23)"), { target: { value: "9" } });
    fireEvent.change(within(dialog).getByLabelText("Dönem (gün)"), { target: { value: "30" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")?.body).toEqual({
      reportKey: "TRIP_PROFITABILITY",
      params: { periodDays: 30 },
      format: "pdf",
      frequency: "MONTHLY",
      dayOfMonth: 5,
      hour: 9,
      active: true,
    });
  });

  it("rapor seçilmeden ve saat geçersizken istek gönderilmez", async () => {
    login(["FINANCE_VIEW"]);
    renderCard();
    fireEvent.click(await screen.findByRole("button", { name: "Abonelik ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText("Saat (0–23)"), { target: { value: "30" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await within(dialog).findByText("Rapor seçin.");
    expect(within(dialog).getByText("Değer geçerli aralıkta değil.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("listeler, pasife alma nedenini uyarı gösterir; düzenleme PUT gönderir; silme DELETE", async () => {
    login(["REPORT_VIEW"]);
    subscriptions = [
      {
        id: "s1",
        reportKey: "FINANCE_POSITION",
        reportTitle: "Finansal durum",
        params: { companyId: null, branchId: null, periodDays: null },
        format: "xlsx",
        frequency: "WEEKLY",
        dayOfWeek: 2,
        dayOfMonth: null,
        hour: 7,
        active: false,
        lastSentAt: "2026-11-30T05:00:00Z",
        deactivatedReason: "Rapor yetkiniz kaldırıldı.",
      },
    ];
    renderCard();
    await screen.findByText("Finansal durum");
    expect(screen.getByText(/Abonelik pasife alındı: Rapor yetkiniz kaldırıldı\./)).toBeTruthy();
    expect(screen.getByText("Pasif")).toBeTruthy();
    expect(screen.getByText(/Salı/)).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Finansal durum aboneliğini düzenle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Etkin" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    const put = calls.find((c) => c.method === "PUT");
    expect(put?.path).toBe("/me/report-subscriptions/s1");
    expect(put?.body).toMatchObject({
      reportKey: "FINANCE_POSITION",
      frequency: "WEEKLY",
      dayOfWeek: 2,
      hour: 7,
      active: true,
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    fireEvent.click(screen.getByRole("button", { name: "Finansal durum aboneliğini sil" }));
    const confirm = await screen.findByRole("dialog");
    fireEvent.click(within(confirm).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(calls.some((c) => c.method === "DELETE")).toBe(true));
    expect(calls.find((c) => c.method === "DELETE")?.path).toBe("/me/report-subscriptions/s1");
  });
});
