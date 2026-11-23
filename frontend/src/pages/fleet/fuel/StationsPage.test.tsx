// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { useCompanyStore } from "../../../auth/companyStore";
import { StationsPage } from "./StationsPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let stations: unknown[] = [];

const station = (
  id: string,
  name: string,
  brand: string,
  city: string,
  accountId: string | null,
) => ({
  id,
  name,
  brand,
  city,
  district: null,
  accountId,
  accountName: accountId ? `${brand} A.Ş.` : null,
  discountRate: 2.5,
  agreementNote: null,
  active: true,
});

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/fuel-stations")) return page(stations);
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "new1", ...(body as object) };
    },
  };
});

function Where() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

function renderAt(url = "/fleet/stations") {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <StationsPage />
        <Where />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  stations = [
    station("s1", "Opet Gebze", "Opet", "Kocaeli", "a1"),
    station("s2", "Shell Bursa", "Shell", "Bursa", null),
  ];
  useCompanyStore.setState({ activeCompanyId: null });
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

describe("StationsPage", () => {
  it("istasyonları listeler ve marka/il/cari süzgeçlerini sunar", async () => {
    renderAt();
    expect(await screen.findByText("Opet Gebze")).toBeTruthy();
    expect(screen.getByText("Shell Bursa")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Marka" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "İl" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Cari" })).toBeTruthy();
  });

  it("aramayı sunucuya gönderir", async () => {
    renderAt();
    await screen.findByText("Opet Gebze");
    fireEvent.change(screen.getByLabelText("İstasyon ara"), { target: { value: "shell" } });
    await waitFor(() =>
      expect(
        calls.some(
          (c) => c.path.includes("search=shell") && c.path.includes("includeInactive=true"),
        ),
      ).toBe(true),
    );
  });

  it("süzgeçten sonra boş durumu gösterir; hiç istasyon yokken ekleme düğmesi sunar", async () => {
    stations = [];
    renderAt();
    expect(await screen.findByText("Henüz istasyon yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "İstasyon ekle" }).length).toBeGreaterThan(0);
  });

  it("satıra tıklayınca kart çekmecesini açar ve kaydı günceller", async () => {
    renderAt();
    fireEvent.click(await screen.findByText("Opet Gebze"));
    expect((await screen.findByLabelText(/İstasyon adı/)) as HTMLInputElement).toBeTruthy();
    expect(screen.getByTestId("adres").textContent).toContain("istasyon=s1");
    fireEvent.change(screen.getByLabelText(/İstasyon adı/), { target: { value: "Opet Gebze 2" } });
    fireEvent.change(screen.getByLabelText(/İskonto oranı/), { target: { value: "3,5" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => {
      const put = calls.find((c) => c.method === "PUT");
      expect(put?.path).toBe("/fleet/fuel-stations/s1");
      expect(put?.body).toMatchObject({ name: "Opet Gebze 2", discountRate: 3.5, accountId: "a1" });
    });
    expect(await screen.findByText("İstasyon kaydedildi.")).toBeTruthy();
  });

  it("yeni istasyonda adı ve iskonto aralığını doğrular, sonra POST eder", async () => {
    renderAt();
    await screen.findByText("Opet Gebze");
    fireEvent.click(screen.getAllByRole("button", { name: "İstasyon ekle" })[0]);
    await screen.findByLabelText(/İstasyon adı/);
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText("İstasyon adı zorunlu.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/İstasyon adı/), { target: { value: "BP Izmit" } });
    fireEvent.change(screen.getByLabelText(/İskonto oranı/), { target: { value: "120" } });
    expect(await screen.findByText("İskonto 0 ile 100 arasında olmalı.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/İskonto oranı/), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => {
      const post = calls.find((c) => c.method === "POST");
      expect(post?.path).toBe("/fleet/fuel-stations");
      expect(post?.body).toMatchObject({ name: "BP Izmit", active: true, discountRate: null });
    });
  });
});
