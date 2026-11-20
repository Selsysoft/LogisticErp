// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { DriverDetailPage, DriversPage } from "./DriversPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

const DRIVER = {
  id: "d1",
  code: "S1",
  fullName: "Ali Veli",
  phone: null,
  licenseClass: "E",
  status: "ACTIVE",
  accountId: "a1",
  branchId: "b1",
  hireDate: "2026-01-05",
  nationality: "TR",
  nationalIdMasked: "100******46",
  hasAddress: true,
  missingDocumentTypes: ["TACHOGRAPH_CARD", "SGK_ENTRY"],
};

const TYPES = [
  { id: "t1", code: "TACHOGRAPH_CARD", name: "Takograf kartı", hasExpiry: true },
  { id: "t2", code: "SGK_ENTRY", name: "SGK girişi", hasExpiry: false },
];

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.startsWith("/fleet/drivers?")) {
    return page([DRIVER, { ...DRIVER, id: "d2", code: "S2", missingDocumentTypes: [] }]);
  }
  if (method === "GET" && path === "/fleet/drivers/d1") return DRIVER;
  if (method === "GET" && path === "/fleet/drivers/d1/personal-data") {
    return { driverId: "d1", nationalId: "10000000146", address: "Ankara" };
  }
  if (method === "GET" && path.startsWith("/fleet/drivers/d1/")) return [];
  if (method === "GET" && path.startsWith("/fleet/personnel-document-types")) return TYPES;
  if (method === "GET" && path.startsWith("/organization/branches")) {
    return page([{ id: "b1", name: "Merkez", companyId: "A", active: true }]);
  }
  if (method === "GET") return [];
  if (method === "POST" && path === "/fleet/drivers") return { id: "d9" };
  throw new Error(`yanıt yok ${method} ${path}`);
}

function renderAt(url: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/fleet/drivers" element={<DriversPage />} />
          <Route path="/fleet/drivers/:id" element={<DriverDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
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
      companies: [
        {
          id: "A",
          code: "A",
          shortName: "Alfa",
          title: "Alfa",
          defaultCompany: true,
          active: true,
        },
      ],
    },
  });
});

afterEach(cleanup);

describe("Sürücü listesi (DA-2 2.4, 2.9, 2.10)", { timeout: 30_000 }, () => {
  it("T.C. no yalnız maskeli; eksik belge rozeti sayı ve tip adlarıyla", async () => {
    renderAt("/fleet/drivers");
    const table = await screen.findByRole("table");
    expect(within(table).getAllByText("100******46")).toHaveLength(2);
    expect(table.textContent).not.toContain("10000000146");

    const badge = within(table).getByText("2 eksik belge");
    expect(within(table).getByText("Belgeler tam")).toBeTruthy();
    // İpucu metni ekran okuyucuya açıklama olarak bağlı (describeChild); tip adları çözülür.
    const chip = badge.closest("[tabindex='0']") as HTMLElement;
    // Tip adları yüklenince koddan ada çözülür.
    await waitFor(() =>
      expect(chip.getAttribute("title")).toBe("Eksik: Takograf kartı, SGK girişi"),
    );
    fireEvent.mouseOver(chip);
    expect((await screen.findByRole("tooltip")).textContent).toBe(
      "Eksik: Takograf kartı, SGK girişi",
    );

    // Kolonlar kararlı kimlik taşır.
    expect(table.querySelector("th[data-column-id='documents']")).not.toBeNull();
    expect(table.querySelector("th[data-column-id='nationalId']")).not.toBeNull();
  });

  it("11 haneli arama boşluksuz T.C. no olarak gider", async () => {
    renderAt("/fleet/drivers");
    await screen.findByRole("table");
    fireEvent.change(screen.getByRole("textbox", { name: "Ara" }), {
      target: { value: "100 000 001 46" },
    });
    await waitFor(() =>
      expect(calls.some((c) => c.path.includes("search=10000000146"))).toBe(true),
    );
  });

  it("iş yeri seçilmeden sürücü kaydedilmez; seçilince gövdede gider", async () => {
    renderAt("/fleet/drivers");
    fireEvent.click(await screen.findByRole("button", { name: "Sürücü ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Kod/ }), {
      target: { value: "S3" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /Ad soyad/ }), {
      target: { value: "Ayşe Kaya" },
    });
    fireEvent.change(within(dialog).getByRole("textbox", { name: /T.C. kimlik no/ }), {
      target: { value: "10000000146" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));

    const branch = within(dialog).getByRole("combobox", { name: /Şube/ });
    await waitFor(() => expect(branch.getAttribute("aria-invalid")).toBe("true"));
    expect(calls.some((c) => c.method === "POST")).toBe(false);

    fireEvent.mouseDown(branch);
    fireEvent.click(await screen.findByRole("option", { name: /Merkez/ }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST");
    expect(post?.body).toMatchObject({
      code: "S3",
      fullName: "Ayşe Kaya",
      branchId: "b1",
      nationality: "TR",
      nationalId: "10000000146",
      address: null,
    });
  });
});

describe("Sürücü detayı", { timeout: 30_000 }, () => {
  it("maskeli değer gösterilir; düz kişisel veri yalnız istekle okunur", async () => {
    renderAt("/fleet/drivers/d1");
    expect(await screen.findByText("100******46")).toBeTruthy();
    expect(screen.getByText("Adres kayıtlı")).toBeTruthy();
    expect(calls.some((c) => c.path.endsWith("/personal-data"))).toBe(false);

    fireEvent.click(screen.getByRole("button", { name: "Kişisel veriyi göster" }));
    expect(await screen.findByText("10000000146")).toBeTruthy();
    expect(screen.getByText("Ankara")).toBeTruthy();
  });
});
