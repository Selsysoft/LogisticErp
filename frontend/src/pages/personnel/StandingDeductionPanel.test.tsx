// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let rows: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path === "/personnel/p1/standing-deductions") return rows;
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return {};
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { StandingDeductionPanel } from "./StandingDeductionPanel";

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
      companies: [],
    },
  });
}

function renderPanel() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <StandingDeductionPanel personnelId="p1" />
    </QueryClientProvider>,
  );
}

const ROW = {
  id: "s1",
  personnelId: "p1",
  kind: "ALIMONY",
  monthlyAmount: "1500",
  currency: "TRY",
  fileNo: "2025/77",
  description: null,
  startPeriod: "2026-01",
  endPeriod: null,
  active: true,
  updatedBy: null,
  updatedAt: null,
};

beforeEach(() => {
  calls.length = 0;
  rows = [];
  login(["PERSONNEL_VIEW", "PERSONNEL_EDIT", "FINANCIAL_VIEW"]);
});
afterEach(cleanup);

describe("Sürekli kesinti bilgisi", () => {
  it("boş durumdan icra bilgisi ekler; dönem biçimi denetlenir", async () => {
    renderPanel();
    expect(await screen.findByText("Sürekli kesinti bilgisi yok.")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Kesinti bilgisi ekle" })[0]);
    const dialog = await screen.findByRole("dialog", { name: "Sürekli kesinti bilgisi" });
    fireEvent.change(within(dialog).getByLabelText("Aylık tutar"), { target: { value: "1500" } });
    fireEvent.change(within(dialog).getByLabelText("Dosya no"), { target: { value: "2025/77" } });
    fireEvent.change(within(dialog).getByLabelText("Başlangıç dönemi"), {
      target: { value: "2026-1" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Dönemi YYYY-AA biçiminde girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText("Başlangıç dönemi"), {
      target: { value: "2026-01" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(
        calls.find((c) => c.method === "POST" && c.path === "/personnel/p1/standing-deductions")
          ?.body,
      ).toEqual({
        kind: "GARNISHMENT",
        monthlyAmount: "1500",
        currency: "TRY",
        fileNo: "2025/77",
        description: null,
        startPeriod: "2026-01",
        endPeriod: null,
        active: true,
      }),
    );
  });

  it("kaydı listeler ve pasife alır; düzenleme izni yoksa düğme yok", async () => {
    rows = [ROW];
    const view = renderPanel();
    expect(await screen.findByText("Nafaka")).toBeTruthy();
    expect(screen.getByText("1.500,00 TRY")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Nafaka kaydını düzenle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByLabelText("Etkin"));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(
        calls.find((c) => c.method === "PUT" && c.path === "/personnel/standing-deductions/s1")
          ?.body,
      ).toMatchObject({ kind: "ALIMONY", active: false }),
    );
    view.unmount();

    login(["PERSONNEL_VIEW"]);
    renderPanel();
    expect(await screen.findByText("Nafaka")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /düzenle/ })).toBeNull();
  });
});
