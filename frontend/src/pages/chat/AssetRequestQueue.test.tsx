// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import type { AssetRequestResponse } from "../selfservice/types";
import { AssetRequestQueue, bodyFor } from "./AssetRequestQueue";

vi.setConfig({ testTimeout: 30_000 });

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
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

const loss: AssetRequestResponse = {
  id: "r1",
  assignmentId: "a1",
  assetName: "Telsiz",
  driverId: "d1",
  driverName: "Ali Şoför",
  kind: "LOSS",
  note: "Kayboldu",
  fileId: null,
  status: "PENDING",
  deduction: null,
  chargeDriver: false,
  outcome: null,
  decisionNote: null,
  createdAt: "2026-12-01T08:00:00Z",
  quotedAt: null,
  decidedAt: null,
};

function renderQueue() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <AssetRequestQueue />
    </QueryClientProvider>,
  );
}

describe("bodyFor", () => {
  it("boş kesinti tutarı kesinti yok demektir; virgül noktaya çevrilir", () => {
    expect(bodyFor("quote", { amount: "", currency: "TRY" }, {})).toEqual({
      deduction: null,
      chargeDriver: false,
      note: null,
    });
    expect(
      bodyFor("quote", { amount: "750,50", currency: "EUR" }, { chargeDriver: true }).deduction,
    ).toEqual({ amount: "750.50", currency: "EUR" });
  });
});

describe("AssetRequestQueue", () => {
  it("FLEET_VIEW yoksa hiç sorgu atmaz ve görünmez", () => {
    login(["DRIVER_APP"]);
    const { container } = renderQueue();
    expect(container.textContent).toBe("");
    expect(vi.mocked(apiGet)).not.toHaveBeenCalled();
  });

  it("salt görüntüleyen karar düğmesi görmez; düzenleyen reddeder", async () => {
    vi.mocked(apiGet).mockResolvedValue([loss]);
    login(["FLEET_VIEW"]);
    const first = renderQueue();
    expect(await screen.findByText("Ali Şoför · Telsiz")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Reddet" })).toBeNull();
    first.unmount();

    login(["FLEET_VIEW", "FLEET_EDIT"]);
    vi.mocked(apiRequest).mockResolvedValue({});
    renderQueue();
    fireEvent.click(await screen.findByRole("button", { name: "Reddet" }));
    fireEvent.change(screen.getByRole("textbox", { name: /Açıklama/ }), {
      target: { value: "Depoya getirin" },
    });
    const buttons = screen.getAllByRole("button", { name: "Reddet" });
    fireEvent.click(buttons[buttons.length - 1]);
    await waitFor(() =>
      expect(vi.mocked(apiRequest)).toHaveBeenCalledWith(
        "POST",
        "/fleet/asset-requests/r1/reject",
        { note: "Depoya getirin" },
      ),
    );
  });
});
