// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const requests: { method: string; path: string; body: unknown }[] = [];
let percent: number | null = -5;

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    if (path === "/crm/customers/a1") {
      return {
        id: "a1",
        code: "M1",
        name: "Müşteri A.Ş.",
        type: "CUSTOMER",
        taxNumber: null,
        segment: null,
        tags: [],
        missing: [],
        priceAdjustmentPercent: percent,
      };
    }
    if (path === "/crm/customers/a1/contacts") return [];
    if (path.startsWith("/crm/customers/a1/activities")) {
      return { content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 };
    }
    if (path.startsWith("/files")) return [];
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body: unknown) => {
    requests.push({ method, path, body });
    return {};
  },
}));

import i18n from "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { CustomerDetailPage } from "./CustomersPage";
import { PriceBreakdownTable } from "./PriceBreakdownTable";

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

function renderDetail() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/crm/customers/a1"]}>
        <Routes>
          <Route path="/crm/customers/:id" element={<CustomerDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  requests.length = 0;
  percent = -5;
});

afterEach(cleanup);

describe("Müşteri fiyat çarpanı (P9-B4)", { timeout: 30_000 }, () => {
  it("iskonto kartta görünür; düzenleme yüzdeyi işaretli sayı olarak gönderir", async () => {
    login(["CRM_VIEW", "CRM_EDIT", "FINANCIAL_VIEW"]);
    renderDetail();
    expect((await screen.findByTestId("price-adjustment")).textContent).toBe(
      i18n.t("crm.priceAdjustment.discount", { value: "5,00" }),
    );
    fireEvent.click(screen.getByRole("button", { name: i18n.t("crm.priceAdjustment.edit") }));
    const field = await screen.findByLabelText(i18n.t("crm.priceAdjustment.percent"));
    expect((field as HTMLInputElement).value).toBe("-5");
    fireEvent.change(field, { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: i18n.t("common.save") }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0]).toEqual({
      method: "PUT",
      path: "/crm/customers/a1/price-adjustment",
      body: { percent: 10 },
    });
  });

  it("boş yüzde çarpanı kaldırır; çarpansız kartta 'Yok' yazar", async () => {
    percent = null;
    login(["CRM_VIEW", "CRM_EDIT", "FINANCIAL_VIEW"]);
    renderDetail();
    expect((await screen.findByTestId("price-adjustment")).textContent).toBe(
      i18n.t("crm.priceAdjustment.none"),
    );
    fireEvent.click(screen.getByRole("button", { name: i18n.t("crm.priceAdjustment.edit") }));
    await screen.findByLabelText(i18n.t("crm.priceAdjustment.percent"));
    fireEvent.click(screen.getByRole("button", { name: i18n.t("common.save") }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0].body).toEqual({ percent: null });
  });

  it("mali izin yoksa çarpan satırı yok; düzenleme izni yoksa düğme yok", async () => {
    login(["CRM_VIEW", "CRM_EDIT"]);
    const view = renderDetail();
    expect(await screen.findByText(/Müşteri A\.Ş\./)).toBeTruthy();
    expect(screen.queryByTestId("price-adjustment")).toBeNull();
    view.unmount();

    percent = 10;
    login(["CRM_VIEW", "FINANCIAL_VIEW"]);
    renderDetail();
    expect((await screen.findByTestId("price-adjustment")).textContent).toBe(
      i18n.t("crm.priceAdjustment.surcharge", { value: "10,00" }),
    );
    expect(screen.queryByRole("button", { name: i18n.t("crm.priceAdjustment.edit") })).toBeNull();
  });
});

describe("Fiyat önerisi kırılımı (P9-B4)", () => {
  const base = {
    source: "GENERAL",
    tariffId: "t1",
    tariffCode: "GENEL",
    contractId: null,
    tariffLineId: "l1",
    currency: "TRY",
    components: [
      { code: "BASE_ROUTE", basis: "TRIP x 1000", amount: 1000 },
      { code: "CUSTOMER_ADJUSTMENT", basis: "%-5", amount: -50 },
    ],
    net: 950,
    vatPercent: 0,
    vat: 0,
    withholding: 0,
    total: 950,
  };

  it("çarpan uygulandıysa tarife, çarpan ve öneri ayrı gösterilir; kalem çevrilir", () => {
    render(
      <PriceBreakdownTable
        price={{ ...base, tariffPrice: 1000, priceMultiplier: 0.95, suggestedPrice: 950 }}
      />,
    );
    const line = screen.getByTestId("price-suggestion").textContent ?? "";
    expect(line).toContain(i18n.t("crm.priceAdjustment.tariffPrice"));
    expect(line).toContain("×0,95");
    expect(line).toContain(`${i18n.t("crm.priceAdjustment.suggestedPrice")}: 950,00 TRY`);
    expect(screen.getByText(i18n.t("crm.component.CUSTOMER_ADJUSTMENT"))).toBeTruthy();
  });

  it("çarpan 1 ya da alan yoksa öneri satırı çizilmez", () => {
    const view = render(
      <PriceBreakdownTable
        price={{ ...base, tariffPrice: 1000, priceMultiplier: 1, suggestedPrice: 1000 }}
      />,
    );
    expect(screen.queryByTestId("price-suggestion")).toBeNull();
    view.unmount();
    render(<PriceBreakdownTable price={base} />);
    expect(screen.queryByTestId("price-suggestion")).toBeNull();
  });
});
