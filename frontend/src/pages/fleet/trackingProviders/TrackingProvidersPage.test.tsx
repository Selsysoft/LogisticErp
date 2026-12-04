// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { TrackingProvidersPage } from "./TrackingProvidersPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let pollResult: unknown;

const ARVENTO = {
  id: "p1",
  name: "Arvento",
  kind: "ARVENTO",
  enabled: true,
  endpointUrl: null,
  username: "zto",
  hasPassword: true,
  pollingEnabled: true,
  pollMinutes: 5,
  lastPolledAt: "2026-12-04T08:00:00Z",
  lastStatus: "FAILED",
  lastMessage: "Arvento hata döndü: PIN hatalı",
  lastCount: null,
  vehicleCount: 12,
  vehiclesWithDevice: 10,
};

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return path.startsWith("/integration/tracking-providers") ? [ARVENTO] : [];
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      if (path.endsWith("/poll")) return pollResult;
      return { ...ARVENTO, id: "p2", ...(body as object) };
    },
  };
});

function renderAt(url = "/fleet/tracking-providers") {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <TrackingProvidersPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  pollResult = {
    ok: true,
    message: null,
    received: 12,
    stored: 9,
    duplicates: 1,
    unknownVehicles: 2,
    events: 0,
  };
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

describe("TrackingProvidersPage", () => {
  it("sağlayıcıyı araç sayısı, çekme aralığı ve son durumla listeler", async () => {
    renderAt();
    expect(await screen.findByText("Arvento", { selector: "span" })).toBeTruthy();
    expect(screen.getByText("12 (10)")).toBeTruthy();
    expect(screen.getByText("5 dk'da bir")).toBeTruthy();
    expect(screen.getByText("Hatalı")).toBeTruthy();
  });

  it("yeni Arvento sağlayıcısı PIN çiftiyle kaydedilir; tek PIN reddedilir", async () => {
    renderAt("/fleet/tracking-providers?saglayici=yeni");
    fireEvent.change(await screen.findByLabelText("Kullanıcı adı"), { target: { value: "zto" } });
    fireEvent.change(screen.getByLabelText("PIN1"), { target: { value: "1111" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText("PIN1 ve PIN2 birlikte girilmeli.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);

    fireEvent.change(screen.getByLabelText("PIN2"), { target: { value: "2222" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.path).toBe("/integration/tracking-providers");
    expect(post?.body).toMatchObject({
      name: "Arvento",
      kind: "ARVENTO",
      username: "zto",
      password: "1111",
      password2: "2222",
      pollingEnabled: true,
      pollMinutes: 5,
    });
  });

  it("kayıtlı PIN korunur bilgisi ve şimdi çek sonucu gösterilir", async () => {
    renderAt("/fleet/tracking-providers?saglayici=p1");
    expect(
      await screen.findByText("Kayıtlı PIN korunur; değiştirmek için ikisini de yazın."),
    ).toBeTruthy();
    expect(screen.getByText(/PIN hatalı/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Şimdi çek" }));
    expect(await screen.findByText(/12 konum alındı: 9 yeni, 1 zaten vardı/)).toBeTruthy();
    expect(screen.getByText(/2 cihaz hiçbir araçla eşleşmedi/)).toBeTruthy();
    expect(calls.some((c) => c.path === "/integration/tracking-providers/p1/poll")).toBe(true);
  });

  it("Seyir türünde bağlantı alanları gizlenir ve çekme kapalı gönderilir", async () => {
    renderAt("/fleet/tracking-providers?saglayici=yeni");
    fireEvent.change(await screen.findByLabelText("Ad *"), { target: { value: "Seyir" } });
    fireEvent.mouseDown(screen.getByLabelText("Tür"));
    fireEvent.click(await screen.findByRole("option", { name: "Seyir" }));
    expect(screen.queryByLabelText("PIN1")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")?.body).toMatchObject({
      name: "Seyir",
      kind: "SEYIR",
      pollingEnabled: false,
      password: null,
    });
  });
});
