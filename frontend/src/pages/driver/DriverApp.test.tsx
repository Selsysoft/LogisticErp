// @vitest-environment jsdom
import { Button, TextField, ThemeProvider } from "@mui/material";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { theme } from "../../theme";
import { DriverLayout } from "./DriverApp";

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(async () => []),
  apiRequest: vi.fn(async () => undefined),
}));

vi.mock("./driverQueue", () => {
  const state = {
    ops: [],
    syncing: false,
    sentCount: 0,
    owner: "acme|u1",
    init: async () => undefined,
    sync: async () => undefined,
    retry: async () => undefined,
    discard: async () => undefined,
    clear: async () => undefined,
    store: {
      saveCache: async () => undefined,
      readCache: async () => undefined,
      clearOwner: async () => undefined,
    },
  };
  return {
    useDriverQueue: (select?: (s: typeof state) => unknown) => (select ? select(state) : state),
    currentPosition: async () => null,
    locationEnabled: () => false,
    setLocationEnabled: () => undefined,
    queueOwner: (me: { tenant: string; id: string } | null) =>
      me ? `${me.tenant}|${me.id}` : null,
  };
});

/** Sürücü kökünün altındaki bir sayfa: alan ve düğme varsayılan boyutla. */
function Probe({ suffix }: { suffix: string }) {
  return (
    <>
      <TextField label={`Tutar ${suffix}`} />
      <Button>Kaydet {suffix}</Button>
      <Button size="small">Tekrar {suffix}</Button>
    </>
  );
}

function renderDriver() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ThemeProvider theme={theme}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={["/driver"]}>
          <Routes>
            <Route path="/driver" element={<DriverLayout />}>
              <Route index element={<Probe suffix="sürücü" />} />
            </Route>
          </Routes>
          {/* Sürücü kökü dışında: ana temanın sıkı ölçüsü (karşılaştırma). */}
          <Probe suffix="kabuk" />
        </MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>,
  );
}

const minHeight = (name: string) =>
  getComputedStyle(screen.getByRole("button", { name })).minHeight;

describe("sürücü kökü teması (dokunma hedefi)", () => {
  beforeEach(() => {
    useAuthStore.setState({
      status: "authenticated",
      me: {
        id: "u1",
        email: "s@b.test",
        fullName: "Sürücü Bir",
        tenant: "acme",
        permissions: ["DRIVER_APP"],
        roles: [],
        landingPath: "/driver",
        twoFactorEnabled: false,
      },
    });
  });
  afterEach(() => cleanup());

  it("sürücü kökü altında alan medium, düğmeler en az 48 px; kök dışında ana tema sıkı", async () => {
    renderDriver();
    const driverInput = await screen.findByLabelText("Tutar sürücü");
    const shellInput = screen.getByLabelText("Tutar kabuk");
    expect(driverInput.closest(".MuiInputBase-root")?.className).not.toMatch(/sizeSmall/);
    expect(shellInput.closest(".MuiInputBase-root")?.className).toMatch(/sizeSmall/);

    expect(minHeight("Kaydet sürücü")).toBe("48px");
    expect(minHeight("Tekrar sürücü")).toBe("48px");
    expect(minHeight("Kaydet kabuk")).toBe("34px");
    // Kabuk düğmeleri (sefer/masraf gezinmesi, çıkış) da 48 px.
    expect(minHeight("Çıkış")).toBe("48px");
  });
});
