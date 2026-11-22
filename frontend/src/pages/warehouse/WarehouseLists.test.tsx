// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { Me, useAuthStore } from "../../auth/authStore";
import { contractState } from "./common";
import { CountsPage } from "./CountsPage";
import { StockPage } from "./StockPage";
import type { CountSummary, Warehouse } from "./types";

vi.mock("../../api/client", async (original) => ({
  ...(await original<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

const get = vi.mocked(apiGet);
const request = vi.mocked(apiRequest);

const WAREHOUSE: Warehouse = {
  id: "w1",
  code: "D1",
  name: "Merkez Depo",
  branchId: "b1",
  address: null,
  bonded: false,
  customsNo: null,
};
const COUNTS: CountSummary[] = [
  {
    id: "c1",
    number: "SY-1",
    warehouseId: "w1",
    warehouseName: "Merkez Depo",
    date: "2026-11-01",
    status: "OPEN",
  },
  {
    id: "c2",
    number: "SY-2",
    warehouseId: "w1",
    warehouseName: "Merkez Depo",
    date: "2026-10-01",
    status: "POSTED",
  },
];

let warehouses: Warehouse[];

function renderAt(node: ReactNode, url = "/") {
  const me: Me = {
    id: "u1",
    email: "a@b.test",
    fullName: "A",
    tenant: "acme",
    permissions: ["WAREHOUSE_VIEW", "WAREHOUSE_EDIT"],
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
  warehouses = [WAREHOUSE];
  get.mockReset();
  request.mockReset();
  get.mockImplementation(async (path: string) => {
    if (path === "/warehouse/warehouses") return warehouses;
    if (path.startsWith("/warehouse/balances")) return { content: [], totalElements: 0 };
    if (path === "/warehouse/counts") return COUNTS;
    throw new Error(`beklenmeyen istek ${path}`);
  });
});

afterEach(cleanup);

describe("Depo listeleri (P4b-F6)", { timeout: 20_000 }, () => {
  it("depo yokken stok boş durumu 'Depo ekle' ile tanımlara götürür", async () => {
    warehouses = [];
    renderAt(<StockPage />);
    expect(await screen.findByText("Henüz depo yok")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Depo ekle" }).getAttribute("href")).toBe(
      "/warehouse/definitions?ekle=depo",
    );
    expect(screen.queryByRole("button", { name: "Mal kabul" })).toBeNull();
  });

  it("depo varken boş stokta 'Mal kabul' başlangıç eylemi görünür", async () => {
    renderAt(<StockPage />);
    expect(await screen.findByText("Stokta mal yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Mal kabul" })).toHaveLength(2);
  });

  it("'bu tarihe kadar bitenler' adresten uca gider", async () => {
    renderAt(<StockPage />, "/?skt=2026-12-31");
    await screen.findByText("Süzgece uyan kayıt yok.");
    expect(get).toHaveBeenCalledWith(expect.stringContaining("expiresBy=2026-12-31"));
  });

  it("sayımlar durum çipiyle süzülür", async () => {
    renderAt(<CountsPage />);
    expect(await screen.findByText("SY-2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Açık 1" }));
    await waitFor(() => expect(screen.queryByText("SY-2")).toBeNull());
    const table = screen.getByRole("table");
    expect(within(table).getByText("SY-1")).toBeTruthy();
    expect(request).not.toHaveBeenCalled();
  });

  it("sözleşme geçerliliği bugüne göre hesaplanır", () => {
    const c = { startDate: "2026-01-01", endDate: "2026-12-31" };
    expect(contractState(c, "2026-06-01")).toBe("ACTIVE");
    expect(contractState(c, "2025-12-31")).toBe("UPCOMING");
    expect(contractState(c, "2027-01-01")).toBe("EXPIRED");
  });
});
