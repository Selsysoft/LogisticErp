// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { BulkDriverAccounts } from "./BulkDriverAccounts";

vi.setConfig({ testTimeout: 30_000 });

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiRequest: vi.fn(),
}));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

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

function renderButton() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <BulkDriverAccounts />
    </QueryClientProvider>,
  );
}

describe("Toplu şoför hesabı (SFR-F12-003)", () => {
  it("izin yoksa düğme görünmez", () => {
    login(["FLEET_EDIT"]);
    renderButton();
    expect(screen.queryByRole("button", { name: "Toplu hesap aç" })).toBeNull();
  });

  it("açılan kullanıcı adlarını ve açılamayanların gerekçesini listeler", async () => {
    login(["DRIVER_ACCOUNT_MANAGE"]);
    vi.mocked(apiRequest).mockResolvedValue({
      created: [{ driverId: "d1", driverName: "Ali Şoför", username: "sofor5321234567" }],
      skipped: [
        {
          driverId: "d2",
          driverName: "Veli Şoför",
          code: "PHONE_INVALID",
          message: "Cep telefonu yok ya da 5XXXXXXXXX biçiminde değil.",
        },
      ],
    });
    renderButton();

    fireEvent.click(screen.getByRole("button", { name: "Toplu hesap aç" }));
    fireEvent.click(screen.getByRole("button", { name: "Hesapları aç" }));

    expect(await screen.findByText("Kullanıcı adı ve ilk şifre: sofor5321234567")).toBeTruthy();
    expect(screen.getByText("Cep telefonu yok ya da 5XXXXXXXXX biçiminde değil.")).toBeTruthy();
    expect(apiRequest).toHaveBeenCalledWith("POST", "/fleet/driver-accounts/bulk");
  });
});
