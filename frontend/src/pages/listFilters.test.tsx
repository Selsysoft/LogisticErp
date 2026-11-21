// @vitest-environment jsdom
/**
 * P4-UI1a: MUI liste ekranlarının istemci modlu süzgeç kartları (teklif, alış faturası, araç masrafı,
 * CRM cari, finans cari). Her liste tek istekte (size=200) yüklenir; süzgeç adrese yazılır, adetler
 * istemcide hesaplanır, tablo süzülür.
 */
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let respond: (path: string) => unknown = () => undefined;

vi.mock("../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return respond(path);
    },
  };
});

import "../i18n";
import { useAuthStore } from "../auth/authStore";
import { useCompanyStore } from "../auth/companyStore";
import { CustomersPage } from "./crm/CustomersPage";
import { QuotesPage } from "./crm/QuotesPage";
import { AccountsPage } from "./finance/AccountsPage";
import { InvoicesPage } from "./finance/InvoicesPage";
import { ExpensesPage } from "./fleet/ExpensesPage";

const page = <T,>(content: T[], total = content.length) => ({
  content,
  page: 0,
  size: 200,
  totalElements: total,
  totalPages: 1,
});
const money = (amount: number) => ({ amount, currency: "TRY" });

const BRANCHES = page([
  { id: "b1", code: "M", name: "Merkez", companyId: "A", companyName: "Alfa", active: true },
  { id: "b2", code: "I", name: "İzmir", companyId: "A", companyName: "Alfa", active: true },
]);
const CUSTOMERS = page([
  { id: "c1", code: "M1", name: "Akın Gıda", type: "CUSTOMER", segment: "Gıda", tags: ["vip"] },
  { id: "c2", code: "M2", name: "Bora Tekstil", type: "LEAD", segment: null, tags: [] },
]);

function common(path: string): unknown {
  if (path.startsWith("/organization/branches")) return BRANCHES;
  if (path.startsWith("/crm/customers?size=200")) return CUSTOMERS;
  if (path.startsWith("/finance/accounts?size=200")) {
    return page([
      { id: "s1", code: "T1", name: "Demir Tedarik", type: "SUPPLIER" },
      { id: "s2", code: "T2", name: "Yıldız Nakliye", type: "CARRIER" },
    ]);
  }
  if (path.startsWith("/finance/currencies")) return [{ code: "TRY", name: "TL" }];
  if (path.startsWith("/finance/invoice-gaps")) return [];
  if (path.startsWith("/crm/tariffs") || path.startsWith("/crm/tax-rates")) return [];
  if (path.startsWith("/fleet/vehicles")) {
    return page([
      { id: "v1", plate: "34 ABC 1" },
      { id: "v2", plate: "35 XYZ 2" },
    ]);
  }
  return undefined;
}

let location = "";
function Probe() {
  location = useLocation().search;
  return null;
}

function renderList(element: ReactElement, url: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        {element}
        <Probe />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

/** Tablo gövdesindeki satır sayısı (başlık hariç). */
const bodyRows = () => screen.getAllByRole("row").length - 1;

beforeEach(() => {
  calls.length = 0;
  location = "";
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FINANCE_VIEW", "CRM_VIEW", "FLEET_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [
        {
          id: "A",
          code: "A",
          shortName: "Alfa",
          title: "Alfa A.Ş.",
          defaultCompany: true,
          active: true,
        },
      ],
    },
  } as never);
});
afterEach(cleanup);

describe("MUI liste süzgeçleri (P4-UI1a)", { timeout: 60_000 }, () => {
  it("teklif: durum çipi ve cari kartı adresten uygulanır, tarih aralığı süzer", async () => {
    respond = (path) => {
      if (path.startsWith("/crm/quotes")) {
        return page([
          {
            id: "q1",
            number: "TK-1",
            version: 1,
            accountId: "c1",
            currency: "TRY",
            validUntil: "2026-11-30",
            status: "DRAFT",
            total: money(100),
            companyId: "A",
          },
          {
            id: "q2",
            number: "TK-2",
            version: 1,
            accountId: "c2",
            currency: "TRY",
            validUntil: "2026-12-15",
            status: "SENT",
            total: money(200),
            companyId: "A",
          },
          {
            id: "q3",
            number: "TK-3",
            version: 2,
            accountId: "c1",
            currency: "EUR",
            validUntil: "2027-01-10",
            status: "SENT",
            total: money(300),
            companyId: "A",
          },
        ]);
      }
      return common(path);
    };
    renderList(<QuotesPage />, "/crm/quotes?durum=SENT");
    await screen.findByText("TK-2 / v1");
    expect(calls).toContain("/crm/quotes?page=0&size=200&sort=createdAt,desc");
    expect(screen.queryByText("TK-1 / v1")).toBeNull();
    expect(bodyRows()).toBe(2);
    const chips = screen.getByRole("group", { name: "Durum" });
    expect(within(chips).getByRole("button", { name: "Taslak 1" })).toBeTruthy();
    expect(within(chips).getByRole("button", { name: "Gönderildi 2" })).toBeTruthy();
    // Cari kartı durum süzgecinden geçen satırları sayar (kaskad).
    await screen.findByRole("checkbox", { name: "Akın Gıda (1)" });

    fireEvent.change(screen.getByLabelText("Bitiş"), { target: { value: "2026-12-31" } });
    await waitFor(() => expect(location).toBe("?durum=SENT&bitis=2026-12-31"));
    expect(bodyRows()).toBe(1);
    expect(screen.getByText("TK-2 / v1")).toBeTruthy();
  });

  it("alış faturası: cari kartı seçimi adrese yazılır; serbest arama numarada arar", async () => {
    respond = (path) => {
      if (path.startsWith("/finance/purchase-invoices")) {
        return page([
          {
            id: "i1",
            number: "F-001",
            accountId: "s1",
            branchId: "b1",
            invoiceDate: "2026-11-01",
            dueDate: "2026-11-30",
            total: money(10),
            status: "OPEN",
            description: null,
            companyId: "A",
          },
          {
            id: "i2",
            number: "F-002",
            accountId: "s2",
            branchId: "b2",
            invoiceDate: "2026-11-02",
            dueDate: "2026-11-30",
            total: money(20),
            status: "CANCELLED",
            description: "Mazot",
            companyId: "A",
          },
        ]);
      }
      return common(path);
    };
    renderList(<InvoicesPage />, "/finance/invoices");
    await screen.findByText("F-001");
    expect(calls).toContain("/finance/purchase-invoices?page=0&size=200&sort=invoiceDate,desc");
    fireEvent.click(await screen.findByRole("checkbox", { name: "Yıldız Nakliye (1)" }));
    await waitFor(() => expect(location).toBe("?cari=s2"));
    expect(screen.queryByText("F-001")).toBeNull();
    expect(screen.getByText("F-002")).toBeTruthy();
    expect(screen.getByRole("checkbox", { name: "İzmir (1)" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Temizle" }));
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "mazot" } });
    await waitFor(() => expect(location).toBe("?ara=mazot"));
    expect(bodyRows()).toBe(1);
    expect(screen.getByText("F-002")).toBeTruthy();
  });

  it("araç masrafı: tür çipi ve plaka kartı istemcide süzer, iş yeri kartı yanıttan okunur", async () => {
    respond = (path) => {
      if (path.startsWith("/fleet/expenses")) {
        return page([
          {
            id: "e1",
            vehicleId: "v1",
            kind: "FUEL",
            expenseDate: "2026-11-01",
            description: "Opet",
            money: money(1000),
            branchId: "b1",
          },
          {
            id: "e2",
            vehicleId: "v2",
            kind: "FUEL",
            expenseDate: "2026-11-03",
            description: "Shell",
            money: money(900),
            branchId: "b2",
          },
          {
            id: "e3",
            vehicleId: "v1",
            kind: "TIRE",
            expenseDate: "2026-11-05",
            description: "Lastik",
            money: money(5000),
            branchId: "b1",
          },
        ]);
      }
      return common(path);
    };
    renderList(<ExpensesPage />, "/fleet/expenses?tur=FUEL");
    await screen.findByText("Opet");
    expect(calls).toContain("/fleet/expenses?page=0&size=200&sort=expenseDate,desc");
    expect(screen.queryByText("Lastik")).toBeNull();
    expect(screen.getByRole("checkbox", { name: "İzmir (1)" })).toBeTruthy();
    fireEvent.click(await screen.findByRole("checkbox", { name: "35 XYZ 2 (1)" }));
    await waitFor(() => expect(location).toBe("?tur=FUEL&plaka=v2"));
    expect(bodyRows()).toBe(1);
    expect(screen.getByText("Shell")).toBeTruthy();
  });

  it("CRM cari: arama sunucuya gider, tür/segment/etiket istemcide süzülür", async () => {
    respond = (path) => {
      if (path.startsWith("/crm/customers?page=0")) return CUSTOMERS;
      return common(path);
    };
    renderList(<CustomersPage />, "/crm/customers?ara=a");
    await screen.findByText("Akın Gıda");
    expect(calls).toContain("/crm/customers?page=0&size=200&sort=name&search=a");
    const chips = screen.getByRole("group", { name: "Tür" });
    fireEvent.click(within(chips).getByRole("button", { name: "Aday 1" }));
    await waitFor(() => expect(location).toBe("?ara=a&tur=LEAD"));
    expect(screen.queryByText("Akın Gıda")).toBeNull();
    expect(screen.getByText("Bora Tekstil")).toBeTruthy();
    // Etiket kartı süzülmüş satırlarda yok: vip değeri elenir.
    expect(screen.queryByRole("checkbox", { name: /vip/ })).toBeNull();
  });

  it("finans cari: 200'ü aşan listede süzgeç sunucuya gider (durum → active), kısmi uyarısı", async () => {
    const row = (
      id: string,
      name: string,
      type: string,
      branchId: string | null,
      active = true,
    ) => ({
      id,
      code: id.toUpperCase(),
      name,
      type,
      branchId,
      balances: [],
      subGroup: type === "SUPPLIER" ? "320" : "120",
      subGroupName: type === "SUPPLIER" ? "Satıcılar" : "Alıcılar",
      active,
    });
    const akin = row("a1", "Akın Gıda", "CUSTOMER", "b1");
    const eski = row("a2", "Eski Müşteri", "CUSTOMER", null, false);
    const demir = row("a3", "Demir Tedarik", "SUPPLIER", "b2");
    respond = (path) => {
      if (path.startsWith("/finance/accounts?page=0")) {
        if (path.includes("active=false")) return page([eski]);
        if (path.includes("branchIds=b2")) return page([demir]);
        return page([akin, eski, demir], 450);
      }
      return common(path);
    };
    renderList(<AccountsPage />, "/finance/accounts?durum=passive");
    await screen.findByText("Eski Müşteri");
    expect(calls).toContain("/finance/accounts?page=0&size=200&sort=name&search=");
    expect(calls).toContain("/finance/accounts?page=0&size=200&sort=name&search=&active=false");
    expect(screen.queryByText("Akın Gıda")).toBeNull();
    // Süzülmüş küme sığdı: istemci kipi, uyarı yok.
    expect(screen.queryByTestId("cari-suzgec-kismi")).toBeNull();
    expect(screen.getByRole("checkbox", { name: "Pasif (1)" })).toHaveProperty("checked", true);

    fireEvent.click(screen.getByRole("button", { name: "Temizle" }));
    await waitFor(() => expect(location).toBe(""));
    const note = await screen.findByTestId("cari-suzgec-kismi");
    expect(note.textContent).toContain("sunucudan sayfalayarak");
    expect(bodyRows()).toBe(3);
    fireEvent.click(screen.getByRole("checkbox", { name: "İzmir (1)" }));
    await waitFor(() => expect(location).toBe("?isyeri=b2"));
    await waitFor(() =>
      expect(calls).toContain("/finance/accounts?page=0&size=200&sort=name&search=&branchIds=b2"),
    );
    await waitFor(() => expect(bodyRows()).toBe(1));
    expect(screen.getByText("Demir Tedarik")).toBeTruthy();
  });

  it("araç masrafı: 200'ü aşan süzülmüş liste sunucu sayfalı; eski kayıtlara ulaşılır", async () => {
    const rows = (prefix: string, count: number) =>
      Array.from({ length: count }, (_, i) => ({
        id: `${prefix}${i}`,
        vehicleId: "v1",
        kind: "FUEL",
        expenseDate: "2026-11-01",
        description: `${prefix} ${i}`,
        money: money(10),
        branchId: "b1",
      }));
    respond = (path) => {
      if (path.startsWith("/fleet/expenses?page=10&size=20") && path.includes("kind=FUEL")) {
        return { ...page(rows("Eski yakıt", 1), 250), page: 10, size: 20 };
      }
      if (path.startsWith("/fleet/expenses?page=0&size=200")) {
        return path.includes("kind=FUEL")
          ? page(rows("Süzülmüş", 200), 250)
          : page(rows("Masraf", 200), 450);
      }
      return common(path);
    };
    renderList(<ExpensesPage />, "/fleet/expenses?tur=FUEL&baslangic=2026-01-01");
    await screen.findByText("Süzülmüş 0");
    expect(calls).toContain("/fleet/expenses?page=0&size=200&sort=expenseDate,desc");
    expect(calls).toContain(
      "/fleet/expenses?page=0&size=200&sort=expenseDate,desc&kind=FUEL&from=2026-01-01",
    );
    expect((await screen.findByTestId("masraf-suzgec-kismi")).textContent).toContain(
      "tarih aralığı",
    );
    expect(bodyRows()).toBe(20);
    expect(screen.getByText("1–20 of 250")).toBeTruthy();
    // Yüklü 200 kaydın içindeki sayfalar ek istek atmaz; 11. sayfa sunucudan gelir.
    for (let i = 0; i < 10; i++) {
      fireEvent.click(screen.getByRole("button", { name: /next page/i }));
    }
    await screen.findByText("Eski yakıt 0");
    expect(calls).toContain(
      "/fleet/expenses?page=10&size=20&sort=expenseDate,desc&kind=FUEL&from=2026-01-01",
    );
    expect(calls.filter((path) => path.startsWith("/fleet/expenses?page=1&"))).toEqual([]);
  });
});
