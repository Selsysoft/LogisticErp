import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { useAuthStore } from "../../../auth/authStore";
import { useCompanyStore } from "../../../auth/companyStore";

/** Test yardımcıları (P7-F4): sağlayıcılı çizim, izinli oturum, sayfa yanıtı, seçim kutusu. */
export const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

export function signIn(permissions: string[]) {
  useCompanyStore.setState({ activeCompanyId: null });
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

export function renderPage(ui: ReactNode, url = "/") {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>{ui}</MemoryRouter>
    </QueryClientProvider>,
  );
}

/** MUI seçim kutusunda seçeneği seçer (`name` etiket metni ya da düzenli ifade). */
export async function pick(scope: HTMLElement, name: string | RegExp, option: string | RegExp) {
  fireEvent.mouseDown(within(scope).getByRole("combobox", { name }));
  const listbox = await screen.findByRole("listbox");
  fireEvent.click(within(listbox).getByRole("option", { name: option }));
}

export const branch = {
  id: "b1",
  code: "B1",
  name: "Merkez",
  companyId: "c1",
  companyName: "ZTO",
  active: true,
};
export const vehicle = { id: "v1", plate: "34 ABC 123", branchId: "b1", odometerKm: 120000 };
