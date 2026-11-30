// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    if (path.startsWith("/organization/branches")) {
      return {
        content: [
          { id: "b1", name: "Merkez", companyId: "c1", companyName: "Alfa", active: true },
          { id: "b2", name: "Depo", companyId: "c2", companyName: "Beta", active: true },
        ],
      };
    }
    throw new Error(`yanıt yok ${path}`);
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ReportFilterBar, useReportFilters } from "./ReportFilterBar";

function login(companies: Array<{ id: string; shortName: string }>) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: [],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: companies.map((company) => ({ ...company, active: true })),
    },
  } as never);
}

function Probe({
  scope,
  dateBases,
  onChange,
}: {
  scope?: "branch" | "company" | "none";
  dateBases?: readonly string[];
  onChange?: () => void;
}) {
  const filters = useReportFilters({ dateBasis: dateBases?.[0], today: "2026-11-21" });
  const location = useLocation();
  return (
    <>
      <ReportFilterBar filters={filters} scope={scope} dateBases={dateBases} onChange={onChange} />
      <output data-testid="search">{location.search}</output>
      <output data-testid="values">
        {[filters.from, filters.to, filters.branchId, filters.companyId, filters.basis].join("|")}
      </output>
    </>
  );
}

function renderBar(entry: string, props: Parameters<typeof Probe>[0] = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <Probe {...props} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const search = () => screen.getByTestId("search").textContent ?? "";
const values = () => screen.getByTestId("values").textContent ?? "";

afterEach(cleanup);

describe("ReportFilterBar (P11-F1)", () => {
  it("URL'deki süzgeci okur; dönem çipi URL'yi günceller", () => {
    login([]);
    const onChange = vi.fn();
    renderBar("/r?from=2026-10-01&to=2026-10-31&branchId=b1", { onChange });
    expect(values()).toBe("2026-10-01|2026-10-31|b1||");
    const lastMonth = screen.getByRole("button", { name: "Geçen ay" });
    expect(lastMonth.getAttribute("aria-pressed")).toBe("true");
    fireEvent.click(screen.getByRole("button", { name: "Bu yıl" }));
    expect(search()).toContain("from=2026-01-01");
    expect(search()).toContain("to=2026-11-21");
    expect(search()).toContain("branchId=b1");
    expect(onChange).toHaveBeenCalled();
  });

  it("tarih alanı değişikliği URL'ye yazılır", () => {
    login([]);
    renderBar("/r?from=2026-10-01&to=2026-10-31");
    const from = screen.getByRole("textbox", { name: "Başlangıç" });
    fireEvent.change(from, { target: { value: "05.10.2026" } });
    fireEvent.blur(from);
    expect(search()).toContain("from=2026-10-05");
  });

  it("kapsam menüsünden iş yeri seçimi URL'ye yazılır, tümü temizler", async () => {
    login([]);
    renderBar("/r");
    fireEvent.click(await screen.findByRole("button", { name: /Kapsam: Tüm iş yerleri/ }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Depo" }));
    expect(search()).toContain("branchId=b2");
    fireEvent.click(screen.getByRole("button", { name: /Kapsam: Depo/ }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Tüm iş yerleri" }));
    expect(search()).not.toContain("branchId");
  });

  it("çok şirkette şirket kapsamı seçilir; iş yeri seçimi şirketi temizler", async () => {
    login([
      { id: "c1", shortName: "Alfa" },
      { id: "c2", shortName: "Beta" },
    ]);
    renderBar("/r", { scope: "company" });
    fireEvent.click(await screen.findByRole("button", { name: /Kapsam/ }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Beta (tüm iş yerleri)" }));
    expect(search()).toContain("companyId=c2");
    fireEvent.click(screen.getByRole("button", { name: /Kapsam: Beta/ }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Merkez" }));
    expect(search()).toContain("branchId=b1");
    expect(search()).not.toContain("companyId");
  });

  it("tarih tabanı seçimi URL'de; kapsam 'none' ise menü yok", async () => {
    login([]);
    renderBar("/r", { scope: "none", dateBases: ["DOCUMENT", "DUE"] });
    expect(screen.queryByRole("button", { name: /Kapsam/ })).toBeNull();
    expect(values().endsWith("|DOCUMENT")).toBe(true);
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Tarih tabanı" }));
    fireEvent.click(await screen.findByRole("option", { name: "Vade tarihi" }));
    expect(search()).toContain("basis=DUE");
  });

  it("varsayılan dönem bu aydır", () => {
    login([]);
    renderBar("/r");
    expect(screen.getByRole("button", { name: "Bu ay" }).getAttribute("aria-pressed")).toBe("true");
  });
});
