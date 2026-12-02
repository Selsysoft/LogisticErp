// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let rows: unknown[] = [];

function day(date: string, code: string | null, extra: Record<string, unknown> = {}) {
  return {
    date,
    code,
    autoCode: code,
    manual: false,
    note: null,
    updatedBy: null,
    updatedAt: null,
    ...extra,
  };
}

const ROW = {
  driverId: "d1",
  driverCode: "S1",
  driverName: "Ali Veli",
  branchId: "b1",
  branchName: "Merkez",
  days: [
    day("2026-11-01", "ON_TRIP"),
    day("2026-11-02", "SICK", { manual: true, autoCode: null, note: "Rapor" }),
    day("2026-11-03", null),
  ],
  totals: { ON_TRIP: 1, SICK: 1 },
};

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.startsWith("/personnel/timesheet?")) return { month: "2026-11", dayCount: 3, rows };
    if (path.startsWith("/organization/branches"))
      return { content: [{ id: "b1", code: "M", name: "Merkez", companyId: "c1" }] };
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return {};
  },
  apiDownload: async (path: string) => {
    calls.push({ method: "DOWNLOAD", path });
  },
}));

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { TimesheetPage } from "./TimesheetPage";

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

function renderPage(url = "/personnel/timesheet?ay=2026-11") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <TimesheetPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  rows = [ROW];
  login(["PERSONNEL_VIEW", "PERSONNEL_EDIT"]);
});
afterEach(cleanup);

describe("Puantaj", () => {
  it("ızgarayı kısa kodlar, elle işareti ve toplamlarla çizer; süzgeç adreste", async () => {
    renderPage("/personnel/timesheet?ay=2026-11&q=ali");
    const table = await screen.findByRole("table", { name: /Aylık puantaj/ });
    expect(within(table).getByText("Ali Veli")).toBeTruthy();
    expect(
      within(table).getByRole("button", { name: "Ali Veli, 01.11.2026: Seferde" }),
    ).toBeTruthy();
    expect(
      within(table).getByRole("button", { name: "Ali Veli, 02.11.2026: Rapor (elle)" }),
    ).toBeTruthy();
    expect(within(table).getByRole("button", { name: "Ali Veli, 03.11.2026: boş" })).toBeTruthy();
    expect(calls.some((c) => c.path === "/personnel/timesheet?month=2026-11&search=ali")).toBe(
      true,
    );
  });

  it("hücre diyaloğu kodu kaydeder ve elle kaydı otomatiğe döndürür", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Ali Veli, 03.11.2026: boş" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Otomatik: boş")).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText("Not"), { target: { value: "Ofiste" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(
        calls.find((c) => c.method === "PUT" && c.path === "/personnel/timesheet/d1/2026-11-03")
          ?.body,
      ).toEqual({ code: "WORKED", note: "Ofiste" }),
    );

    fireEvent.click(
      await screen.findByRole("button", { name: "Ali Veli, 02.11.2026: Rapor (elle)" }),
    );
    const second = await screen.findByRole("dialog");
    fireEvent.click(within(second).getByRole("button", { name: "Otomatiğe döndür" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "DELETE" && c.path === "/personnel/timesheet/d1/2026-11-02"),
      ).toBe(true),
    );
  });

  it("yalnız görüntüleme izninde hücre düğmesi yok; Excel dökümü süzgeçle", async () => {
    login(["PERSONNEL_VIEW"]);
    renderPage();
    await screen.findByRole("table", { name: /Aylık puantaj/ });
    expect(screen.queryByRole("button", { name: /Ali Veli, 01\.11\.2026/ })).toBeNull();
    expect(screen.getByText(/Personel düzenleme izni/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Excel indir" }));
    await waitFor(() =>
      expect(
        calls.some(
          (c) =>
            c.method === "DOWNLOAD" &&
            c.path === "/personnel/timesheet/export?month=2026-11&format=xlsx",
        ),
      ).toBe(true),
    );
  });

  it("sürücü yoksa boş durum ve ekleme bağlantısı", async () => {
    rows = [];
    renderPage();
    expect(await screen.findByText("Bu süzgece uyan sürücü yok.")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Sürücü ekle" })).toBeTruthy();
  });
});
