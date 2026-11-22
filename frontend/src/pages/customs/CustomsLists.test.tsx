// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { Me, useAuthStore } from "../../auth/authStore";
import { CrossingsPage } from "./CrossingsPage";
import { TransitsPage } from "./TransitsPage";
import type { Crossing, Transit } from "./types";

vi.mock("../../api/client", async (original) => ({
  ...(await original<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

const get = vi.mocked(apiGet);
const request = vi.mocked(apiRequest);

const CROSSINGS: Crossing[] = [
  {
    id: "x1",
    shipmentId: "s1",
    shipmentNumber: "SF-0001",
    gate: "Kapıkule",
    direction: "EXIT",
    crossedOn: "2026-11-10",
    fee: null,
    accountName: null,
    posted: false,
    note: null,
  },
  {
    id: "x2",
    shipmentId: "s2",
    shipmentNumber: "SF-0002",
    gate: "Habur",
    direction: "ENTRY",
    crossedOn: "2026-11-12",
    fee: null,
    accountName: null,
    posted: false,
    note: null,
  },
];

const TRANSIT: Transit = {
  id: "t1",
  shipmentId: "s1",
  shipmentNumber: "SF-0001",
  kind: "T1",
  documentNo: "T1-77",
  departureOffice: "Halkalı",
  destinationOffice: "Kapıkule",
  guarantee: { amount: "1000", currency: "EUR" },
  issuedOn: "2026-11-01",
  deadline: "2026-11-09",
  dischargedOn: null,
  status: "OPEN",
  overdue: true,
};

let data: { crossings: Crossing[]; transits: Transit[] };

function renderPage(node: React.ReactNode, url = "/") {
  const me: Me = {
    id: "u1",
    email: "a@b.test",
    fullName: "A",
    tenant: "acme",
    permissions: ["CUSTOMS_VIEW", "CUSTOMS_EDIT"],
    roles: [],
    landingPath: "/",
    twoFactorEnabled: false,
    companies: [],
  };
  useAuthStore.setState({ status: "authenticated", me });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>{node}</MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  data = { crossings: CROSSINGS, transits: [TRANSIT] };
  get.mockReset();
  request.mockReset();
  get.mockImplementation(async (path: string) => {
    if (path === "/customs/crossings") return data.crossings;
    if (path === "/customs/transits") return data.transits;
    if (path === "/customs/options") return { shipments: [], feeAccounts: [] };
    if (path.startsWith("/finance/currencies")) return [];
    throw new Error(`beklenmeyen istek ${path}`);
  });
  request.mockResolvedValue(undefined);
});

afterEach(cleanup);

describe("Gümrük listeleri (P4b-F6)", { timeout: 20_000 }, () => {
  it("sınır geçişi listesi süzgeç çubuğu ve aramayla süzülür", async () => {
    renderPage(<CrossingsPage />, "/?ara=habur");
    expect(await screen.findByText("SF-0002")).toBeTruthy();
    expect(screen.queryByText("SF-0001")).toBeNull();
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
  });

  it("geçiş silme onay ister; Vazgeç istek atmaz, onay DELETE atar", async () => {
    renderPage(<CrossingsPage />);
    await screen.findByText("SF-0001");
    const row = screen.getByText("SF-0001").closest("tr")!;
    fireEvent.click(within(row).getByRole("button", { name: "Sil" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("SF-0001 seferinin Kapıkule geçişi silinsin mi?")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(request).not.toHaveBeenCalled();

    fireEvent.click(within(row).getByRole("button", { name: "Sil" }));
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Evet, sil" }),
    );
    await waitFor(() => expect(request).toHaveBeenCalledWith("DELETE", "/customs/crossings/x1"));
  });

  it("boş listede açıklama ve birincil eylem görünür", async () => {
    data.crossings = [];
    renderPage(<CrossingsPage />);
    expect(await screen.findByText("Henüz sınır geçişi yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Geçiş ekle" })).toHaveLength(2);
  });

  it("süzgeç her şeyi elerse 'Süzgece uyan kayıt yok' görünür", async () => {
    renderPage(<CrossingsPage />, "/?ara=yok-boyle");
    expect(await screen.findByText("Süzgece uyan kayıt yok.")).toBeTruthy();
  });

  it("transit iptali onaysız çalışmaz; süresi geçen belge çipte ayrı sayılır", async () => {
    renderPage(<TransitsPage />);
    await screen.findByText("T1-77");
    expect(screen.getByRole("button", { name: "Süresi geçti 1" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "İptal" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Evet, iptal et" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("POST", "/customs/transits/t1/cancel"),
    );
  });
});
