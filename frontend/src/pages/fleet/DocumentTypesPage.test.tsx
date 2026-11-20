// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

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
import { DocumentTypesPage } from "./DocumentTypesPage";

const TACHO = {
  id: "t1",
  code: "TACHOGRAPH_CARD",
  name: "Takograf kartı",
  hasExpiry: true,
  warningDays: 30,
  required: true,
  driverOnly: true,
  active: true,
};
const OLD = { ...TACHO, id: "t9", code: "OLD", name: "Eski belge", active: false };

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.endsWith("activeOnly=true")) return [TACHO];
  if (method === "GET" && path.endsWith("activeOnly=false")) return [OLD, TACHO];
  if (method === "POST" || method === "PUT" || method === "DELETE") return {};
  throw new Error(`yanıt yok ${method} ${path}`);
}

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <DocumentTypesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FLEET_VIEW", "FLEET_EDIT"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(cleanup);

describe("Personel belge tipleri (DA-2 2.9)", { timeout: 30_000 }, () => {
  it("etkin tipler listelenir; anahtarla etkin olmayanlar da gelir", async () => {
    renderPage();
    const table = await screen.findByRole("table");
    expect(within(table).getByText("Takograf kartı")).toBeTruthy();
    expect(within(table).queryByText("Eski belge")).toBeNull();
    fireEvent.click(screen.getByRole("checkbox", { name: "Etkin olmayanları da göster" }));
    expect(await screen.findByText("Eski belge")).toBeTruthy();
  });

  it("yeni tip kodu büyük harfle, bayraklarla gönderilir", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Belge tipi ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Kod/ }), {
      target: { value: "adr_card" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /^Ad/ }), {
      target: { value: "ADR kartı" },
    });
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Zorunlu" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")).toMatchObject({
      path: "/fleet/personnel-document-types",
      body: {
        code: "ADR_CARD",
        name: "ADR kartı",
        hasExpiry: true,
        warningDays: 30,
        required: true,
        driverOnly: false,
      },
    });
  });

  it("düzenlemede kod gönderilmez, etkinlik bayrağı gider", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Takograf kartı Düzenle" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByRole("textbox", { name: /Kod/ })).toBeNull();
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Etkin" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "PUT")).toBe(true));
    const put = calls.find((c) => c.method === "PUT");
    expect(put?.path).toBe("/fleet/personnel-document-types/t1");
    expect(put?.body).toMatchObject({ name: "Takograf kartı", active: false, required: true });
    expect(put?.body).not.toHaveProperty("code");
  });
});
