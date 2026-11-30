// @vitest-environment jsdom
/**
 * D-27: MUI liste ekranlarındaki Excel/PDF düğmeleri ekrandaki süzgeci (adres) ve aktif şirketi
 * sunucu dışa aktarım ucuna aynen taşır.
 */
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

const downloads: string[] = [];

vi.mock("../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: async (path: string) => {
      if (path.startsWith("/organization/branches")) return page([]);
      if (path.startsWith("/finance/currencies")) return [];
      if (path.includes("gap")) return [];
      return page([]);
    },
  };
});

import "../i18n";
import { useAuthStore } from "../auth/authStore";
import { useCompanyStore } from "../auth/companyStore";
import { AccountsPage } from "./finance/AccountsPage";
import { ExpensesPage } from "./fleet/ExpensesPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

function renderList(element: ReactElement, url: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>{element}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  downloads.length = 0;
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FINANCE_VIEW", "FLEET_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  } as never);
});
afterEach(cleanup);

describe("liste dışa aktarım düğmeleri (D-27)", { timeout: 30_000 }, () => {
  it("araç masrafları: adresteki süzgeç dosya ucuna gider", async () => {
    renderList(
      <ExpensesPage />,
      "/fleet/expenses?tur=FUEL&plaka=v1&baslangic=2026-11-01&ara=shell",
    );
    fireEvent.click(await screen.findByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/fleet/expenses/export");
    expect(url.searchParams.get("kind")).toBe("FUEL");
    expect(url.searchParams.get("vehicleId")).toBe("v1");
    expect(url.searchParams.get("from")).toBe("2026-11-01");
    expect(url.searchParams.get("search")).toBe("shell");
    expect(url.searchParams.get("format")).toBe("XLSX");
    expect(name).toBe("arac-giderleri.xlsx");
  });

  it("cari kartlar: durum active=false'a çevrilir, aktif şirket eklenir; PDF biçimi", async () => {
    useCompanyStore.setState({ activeCompanyId: "c9" });
    renderList(<AccountsPage />, "/finance/accounts?durum=passive&tur=SUPPLIER");
    fireEvent.click(await screen.findByRole("button", { name: "PDF" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/finance/accounts/export");
    expect(url.searchParams.get("active")).toBe("false");
    expect(url.searchParams.getAll("types")).toEqual(["SUPPLIER"]);
    expect(url.searchParams.get("companyId")).toBe("c9");
    expect(url.searchParams.get("format")).toBe("PDF");
    expect(name).toBe("cari-kartlar.pdf");
  });
});
