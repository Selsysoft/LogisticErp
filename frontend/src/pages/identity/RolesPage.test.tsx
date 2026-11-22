// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) =>
      path === "/identity/roles"
        ? [
            {
              id: "r1",
              code: "MUHASEBE",
              name: "Muhasebe",
              locked: false,
              priority: 5,
              landingPath: "/",
              permissions: [],
            },
          ]
        : [
            { code: "FINANCIAL_VIEW", module: "finance" },
            { code: "PAYROLL_VIEW", module: "payroll" },
            { code: "PAYROLL_MANAGE", module: "payroll" },
            { code: "PERSONNEL_VIEW", module: "personnel" },
          ],
    apiRequest: vi.fn(),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { RolesPage } from "./RolesPage";

function renderAs(roles: string[]) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["ROLE_MANAGE"],
      roles,
      landingPath: "/",
      twoFactorEnabled: false,
    },
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <RolesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const box = (name: RegExp) => screen.getByRole("checkbox", { name }) as HTMLInputElement;

afterEach(cleanup);

describe("Rol ekranı korumalı izinler (P5-F3)", { timeout: 30_000 }, () => {
  it("sahip değilse maaş izinleri pasif ve açıklamalı; diğer yeni izinler açık", async () => {
    renderAs(["MUHASEBE"]);
    await screen.findByRole("checkbox", { name: /Maaş görme/ });
    expect(box(/Maaş görme/).disabled).toBe(true);
    expect(box(/Maaş girme/).disabled).toBe(true);
    expect(screen.getAllByText(/yalnız firma sahibi verebilir/).length).toBe(2);
    expect(box(/Fiyat, maliyet/).disabled).toBe(false);
    expect(box(/Personel kartını görme/).disabled).toBe(false);
  });

  it("sahipte maaş izinleri açık", async () => {
    renderAs(["PATRON"]);
    await screen.findByRole("checkbox", { name: /Maaş görme/ });
    expect(box(/Maaş görme/).disabled).toBe(false);
    expect(screen.queryByText(/yalnız firma sahibi verebilir/)).toBeNull();
  });
});
