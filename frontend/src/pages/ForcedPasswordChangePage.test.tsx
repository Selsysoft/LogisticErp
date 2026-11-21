// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../i18n";
import { apiRequest } from "../api/client";
import { Me, useAuthStore } from "../auth/authStore";
import { RequireAuth } from "../auth/guards";
import { session } from "../auth/session";
import { LoginPage } from "./LoginPage";

vi.mock("../api/client", async (original) => ({
  ...(await original<typeof import("../api/client")>()),
  apiRequest: vi.fn(),
}));

const request = vi.mocked(apiRequest);

const ME: Me = {
  id: "u1",
  email: "surucu@acme.test",
  fullName: "Sürücü",
  tenant: "acme",
  permissions: [],
  roles: ["Sürücü"],
  landingPath: "/driver",
  twoFactorEnabled: false,
  mustChangePassword: true,
};

function renderApp() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/driver"]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<RequireAuth />}>
            <Route path="/driver" element={<div>sürücü ekranı</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  request.mockReset();
  request.mockResolvedValue(undefined);
  session.setAccessToken("tok");
  useAuthStore.setState({ status: "authenticated", me: ME });
});

afterEach(() => {
  cleanup();
  session.clear();
});

describe("ilk girişte şifre değiştirme (DA 3.14)", { timeout: 30_000 }, () => {
  it("bayrak açıkken ekran yerine zorunlu şifre formu açılır", () => {
    renderApp();
    expect(screen.getByRole("heading", { name: "Şifrenizi değiştirin" })).toBeTruthy();
    expect(screen.queryByText("sürücü ekranı")).toBeNull();
  });

  it("bayrak kapalıyken normal akış sürer", () => {
    useAuthStore.setState({ me: { ...ME, mustChangePassword: false } });
    renderApp();
    expect(screen.getByText("sürücü ekranı")).toBeTruthy();
  });

  it("şifre değişince oturum kapanır ve girişe 'yeniden giriş' notuyla döner", async () => {
    renderApp();
    fireEvent.change(screen.getByLabelText("Size verilen şifre"), {
      target: { value: "Gecici12345" },
    });
    fireEvent.change(screen.getByLabelText("Yeni şifre"), { target: { value: "Yeni123456" } });
    fireEvent.change(screen.getByLabelText("Yeni şifre (tekrar)"), {
      target: { value: "Yeni123456" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Şifreyi değiştir" }));

    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("POST", "/auth/password", {
        currentPassword: "Gecici12345",
        newPassword: "Yeni123456",
      }),
    );
    expect(await screen.findByText(/Yeni şifrenizle giriş yapın/)).toBeTruthy();
    expect(useAuthStore.getState().status).toBe("anonymous");
    expect(session.hasSession()).toBe(false);
  });

  it("sunucu PASSWORD_CHANGE_REQUIRED dönünce açık oturumda zorunlu ekrana geçilir", async () => {
    useAuthStore.setState({ me: { ...ME, mustChangePassword: false } });
    const { apiRequest: realRequest } =
      await vi.importActual<typeof import("../api/client")>("../api/client");
    const fetchMock = vi.fn(
      async () =>
        new Response(
          JSON.stringify({
            code: "PASSWORD_CHANGE_REQUIRED",
            message: "Devam etmek için önce şifrenizi değiştirin.",
            details: [],
            traceId: null,
          }),
          { status: 403, headers: { "Content-Type": "application/json" } },
        ),
    );
    vi.stubGlobal("fetch", fetchMock);
    try {
      renderApp();
      expect(screen.getByText("sürücü ekranı")).toBeTruthy();
      await expect(realRequest("GET", "/shipments")).rejects.toMatchObject({ status: 403 });
      expect(await screen.findByRole("heading", { name: "Şifrenizi değiştirin" })).toBeTruthy();
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
