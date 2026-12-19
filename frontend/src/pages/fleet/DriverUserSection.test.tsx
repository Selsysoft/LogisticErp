// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let linkedEmail: string | null = null;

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
import { DriverUserSection } from "./DriverUserSection";

function respond(call: Call): unknown {
  if (call.method === "GET") return { email: linkedEmail };
  if (call.method === "POST") {
    linkedEmail = (call.body as { email: string }).email;
    return { email: linkedEmail, status: "INVITED" };
  }
  if (call.method === "DELETE") {
    linkedEmail = null;
    return undefined;
  }
  return {};
}

function login(permissions: string[]) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "filo@x.test",
      fullName: "Filo",
      tenant: "acme",
      permissions,
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
}

function renderSection() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <DriverUserSection driverId="d1" />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  linkedEmail = null;
});

afterEach(cleanup);

describe("Şoför hesabı dar yolu (SFR-005)", { timeout: 30_000 }, () => {
  it("izinli kullanıcı karttan hesap açar ve kapatır", async () => {
    login(["FLEET_VIEW", "FLEET_EDIT", "DRIVER_ACCOUNT_MANAGE"]);
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: "Hesap aç" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Kullanıcı e-postası/), {
      target: { value: "surucu@x.test" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Davet gönder" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/fleet/drivers/d1/account",
        body: { email: "surucu@x.test" },
      }),
    );
    expect(await screen.findByText(/surucu@x\.test/)).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Hesabı kapat" }));
    const confirm = await screen.findByRole("dialog");
    fireEvent.click(within(confirm).getByRole("button", { name: "Hesabı kapat" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "DELETE",
        path: "/fleet/drivers/d1/account",
        body: undefined,
      }),
    );
  });

  it("izni olmayan kullanıcı hesap düğmelerini görmez", async () => {
    login(["FLEET_VIEW", "FLEET_EDIT"]);
    renderSection();
    expect(await screen.findByText(/Bağlı değil/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Hesap aç" })).toBeNull();
    expect(screen.getByRole("button", { name: "Düzenle" })).toBeTruthy();
  });
});
