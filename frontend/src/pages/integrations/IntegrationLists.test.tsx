// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { Me, useAuthStore } from "../../auth/authStore";
import { BankPage } from "./BankPage";
import { DistancesPage } from "./DistancesPage";
import { IntegrationsLayout } from "./IntegrationsLayout";
import type { IntegrationOptions, RouteDistance, StatementLine } from "./types";

vi.mock("../../api/client", async (original) => ({
  ...(await original<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

const get = vi.mocked(apiGet);
const request = vi.mocked(apiRequest);

const LINES: StatementLine[] = [
  {
    id: "l1",
    date: "2026-11-02",
    amount: 1500,
    description: "Navlun tahsilatı",
    reference: "R1",
    status: "UNMATCHED",
    matchedDescription: null,
  },
  {
    id: "l2",
    date: "2026-11-03",
    amount: -200,
    description: "Masraf",
    reference: "R2",
    status: "MATCHED",
    matchedDescription: "Ödeme",
  },
];
const DISTANCES: RouteDistance[] = [
  { id: "d1", origin: "İstanbul", destination: "Ankara", distanceKm: 450, minutes: 300 },
  { id: "d2", origin: "İzmir", destination: "Bursa", distanceKm: 330, minutes: 240 },
];

let options: IntegrationOptions;

function Where() {
  const location = useLocation();
  return <div data-testid="konum">{location.pathname}</div>;
}

function renderAt(node: ReactNode, permissions: string[], url = "/") {
  const me: Me = {
    id: "u1",
    email: "a@b.test",
    fullName: "A",
    tenant: "acme",
    permissions,
    roles: [],
    landingPath: "/",
    twoFactorEnabled: false,
    companies: [],
  };
  useAuthStore.setState({ status: "authenticated", me });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        {node}
        <Where />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  options = {
    shipments: [],
    accounts: [],
    bankAccounts: [{ id: "f1", label: "Ziraat TL", companyId: null }],
  };
  get.mockReset();
  request.mockReset();
  get.mockImplementation(async (path: string) => {
    if (path === "/integration/options") return options;
    if (path === "/integration/bank/f1/lines") return LINES;
    if (path === "/integration/bank/f1/summary")
      return { matched: 1, unmatched: 1, ignored: 0, unmatchedTotal: 1500 };
    if (path === "/integration/distances") return DISTANCES;
    throw new Error(`beklenmeyen istek ${path}`);
  });
  request.mockResolvedValue(undefined);
});

afterEach(cleanup);

describe("Entegrasyon listeleri (P4b-F6)", { timeout: 20_000 }, () => {
  it("yetkisiz ilk sekme açılabilen ilk sekmeye yönlenir", async () => {
    renderAt(
      <Routes>
        <Route path="/integrations/*" element={<IntegrationsLayout />} />
      </Routes>,
      ["FINANCE_VIEW"],
      "/integrations",
    );
    await waitFor(() => expect(screen.getByTestId("konum").textContent).toBe("/integrations/bank"));
  });

  it("hiç sekme yetkisi yoksa açıklama görünür", async () => {
    renderAt(
      <Routes>
        <Route path="/integrations/*" element={<IntegrationsLayout />} />
      </Routes>,
      [],
      "/integrations",
    );
    expect(
      await screen.findByText("Entegrasyon sekmelerinden hiçbirini görme yetkiniz yok."),
    ).toBeTruthy();
  });

  it("tek banka hesabı kendiliğinden seçilir; yok sayma onay ister", async () => {
    renderAt(<BankPage />, ["FINANCE_VIEW", "FINANCE_MANAGE"]);
    expect(await screen.findByText("Navlun tahsilatı")).toBeTruthy();
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Yoksay" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(request).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Yoksay" }));
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Evet, yok say" }),
    );
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("POST", "/integration/bank/lines/l1/ignore"),
    );
  });

  it("ekstre satırları durum çipiyle süzülür", async () => {
    renderAt(<BankPage />, ["FINANCE_VIEW"], "/?durum=MATCHED");
    expect(await screen.findByText("Masraf")).toBeTruthy();
    expect(screen.queryByText("Navlun tahsilatı")).toBeNull();
  });

  it("birden çok hesapta seçim istenir; yükleme düğmesi pasif ve nedeni yazılı", async () => {
    options.bankAccounts = [
      { id: "f1", label: "Ziraat TL", companyId: null },
      { id: "f2", label: "Garanti TL", companyId: null },
    ];
    renderAt(<BankPage />, ["FINANCE_VIEW", "FINANCE_MANAGE"]);
    expect(await screen.findByText("Banka hesabı seçin")).toBeTruthy();
    const upload = screen.getByText("Ekstre yükle").closest("label")!;
    expect(upload.getAttribute("aria-disabled")).toBe("true");
    expect(screen.getByLabelText("Ekstre yüklemek için önce banka hesabını seçin.")).toBeTruthy();
  });

  it("banka hesabı yoksa bankalara yönlendiren boş durum görünür", async () => {
    options.bankAccounts = [];
    renderAt(<BankPage />, ["FINANCE_VIEW"]);
    expect(await screen.findByText("Banka hesabı yok")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Bankalara git" }).getAttribute("href")).toBe(
      "/zto-finans/bankalar",
    );
  });

  it("mesafe silme onay ister; arama listeyi süzer", async () => {
    renderAt(<DistancesPage />, ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"], "/?ara=ankara");
    expect(await screen.findByText("Ankara")).toBeTruthy();
    expect(screen.queryByText("Bursa")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Sil" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("İstanbul → Ankara güzergâhı silinsin mi?")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Evet, sil" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("DELETE", "/integration/distances/d1"),
    );
  });
});
