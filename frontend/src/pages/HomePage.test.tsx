// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

vi.mock("../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/client")>()),
  apiGet: async (path: string) => {
    if (path === "/ping") return { status: "ok" };
    if (path === "/reports/dashboard") {
      return { operations: null, finance: null, fleet: null, customs: null };
    }
    throw new Error(`yanıt yok ${path}`);
  },
}));

import "../i18n";
import { useAuthStore } from "../auth/authStore";
import { HomePage } from "./HomePage";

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

function renderHome() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <HomePage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

afterEach(cleanup);

describe("Ana sayfa hızlı işlemleri (P4b-F1)", () => {
  it("izne göre hızlı işlem bağlantıları", () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "CRM_VIEW", "CRM_EDIT", "FLEET_VIEW"]);
    renderHome();
    const group = screen.getByRole("group", { name: "Hızlı işlemler" });
    const href = (name: string) => within(group).getByRole("link", { name }).getAttribute("href");
    expect(href("Yeni sefer")).toBe("/operations?yeni=1");
    expect(href("Müşteri ekle")).toBe("/crm/customers?yeni=1");
    expect(href("Araçlar")).toBe("/fleet/vehicles");
    expect(href("Sürücüler")).toBe("/fleet/drivers");
  });

  it("yeni katman (P5-F2b): h1 karşılama, metinli sistem durumu, kutularda hızlı işlem ve modüller", async () => {
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "FLEET_VIEW"]);
    renderHome();
    expect(screen.getByRole("heading", { level: 1, name: "Hoş geldiniz, X" })).toBeTruthy();
    expect(await screen.findByText("Sistem çalışıyor")).toBeTruthy();
    const quick = screen.getByRole("region", { name: "Hızlı işlemler" });
    expect(within(quick).getByRole("heading", { level: 2, name: "Hızlı işlemler" })).toBeTruthy();
    const modules = screen.getByRole("region", { name: "Modüller" });
    expect(within(modules).getByRole("heading", { level: 3, name: "Operasyon" })).toBeTruthy();
    expect(
      within(modules)
        .getByRole("link", { name: /Operasyon/ })
        .getAttribute("href"),
    ).toBe("/operations");
  });

  it("yetki yoksa hızlı işlem çizilmez", () => {
    login(["SHIPMENT_VIEW", "CRM_VIEW"]);
    renderHome();
    expect(screen.queryByRole("group", { name: "Hızlı işlemler" })).toBeNull();
  });
});
