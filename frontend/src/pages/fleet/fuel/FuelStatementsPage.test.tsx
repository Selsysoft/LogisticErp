// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { ApiError } from "../../../api/client";
import { useAuthStore } from "../../../auth/authStore";
import { useCompanyStore } from "../../../auth/companyStore";
import { FuelStatementsPage } from "./FuelStatementsPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let previewResult: unknown;
let saveError: ApiError | null = null;

const STATION = {
  id: "s1",
  name: "Opet Gebze",
  brand: "Opet",
  city: "Kocaeli",
  district: null,
  accountId: "a1",
  accountName: "Opet A.Ş.",
  discountRate: null,
  agreementNote: null,
  active: true,
};

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/fuel-stations")) {
        const search = new URLSearchParams(path.split("?")[1]).get("search");
        return page(search && !"opet".includes(search.toLowerCase()) ? [] : [STATION]);
      }
      if (path.startsWith("/organization/branches")) {
        return page([{ id: "b1", name: "Merkez", companyId: "c1", active: true }]);
      }
      if (path.startsWith("/fleet/fuel-statements")) {
        return page([
          {
            id: "st1",
            stationId: "s1",
            stationName: "Opet Gebze",
            branchId: "b1",
            periodFrom: "2026-11-01",
            periodTo: "2026-11-30",
            totalAmount: 3430.5,
            currency: "TRY",
            totalLiters: 85.75,
            lineCount: 3,
            description: "Kasım ekstresi",
          },
        ]);
      }
      if (path.startsWith("/fleet/vehicles")) return page([{ id: "v1", plate: "34ABC123" }]);
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      if (path.endsWith("/preview")) return previewResult;
      if (saveError) throw saveError;
      return {
        id: "e1",
        lineCount: 3,
        totalAmount: 3430.5,
        totalLiters: 85.75,
        currency: "TRY",
        warnings: ["Satır 2: Girilen litre depo kapasitesini aşıyor."],
      };
    },
  };
});

const PASTE = [
  "34ABC123\t05.11.2026\t45,5\t1.820,00\t120500\tF-001",
  "34ABC124\t06.11.2026\t30\t1200,5\t\tF-002",
  "06XYZ99\t07.11.2026\t10,25\t410\t99000\t",
].join("\n");

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <FuelStatementsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function paste(target: Element, text: string) {
  fireEvent.paste(target, { clipboardData: { getData: () => text } });
}

async function pickStation() {
  const input = await screen.findByRole("combobox", { name: /İstasyon/ });
  fireEvent.mouseDown(input);
  fireEvent.click(await screen.findByRole("option", { name: /Opet Gebze/ }));
}

beforeEach(() => {
  calls.length = 0;
  saveError = null;
  previewResult = {
    valid: true,
    currency: "TRY",
    totalAmount: 3430.5,
    totalLiters: 85.75,
    lines: [],
  };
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

describe("FuelStatementsPage", () => {
  it("Excel'den yapıştırılan sekme ayraçlı metni üç satıra böler ve toplamı gösterir", async () => {
    renderPage();
    const first = await screen.findByLabelText("Plaka 1");
    paste(first, PASTE);
    expect(await screen.findByTestId("ekstre-satir-3")).toBeTruthy();
    expect((screen.getByLabelText("Litre 1") as HTMLInputElement).value).toBe("45,5");
    expect((screen.getByLabelText("Tutar 2") as HTMLInputElement).value).toBe("1200,5");
    expect((screen.getByLabelText("Plaka 2") as HTMLInputElement).value).toBe("34ABC124");
    expect(screen.queryByTestId("ekstre-satir-4")).toBeNull();
    const total = screen.getByTestId("ekstre-toplam").textContent ?? "";
    expect(total).toContain("3 satır");
    expect(total).toContain("85,75 L");
    expect(total).toContain("3.430,50 TRY");
  });

  it("satır ekler ve siler", async () => {
    renderPage();
    await screen.findByLabelText("Plaka 1");
    fireEvent.click(screen.getByRole("button", { name: "Satır ekle" }));
    expect(await screen.findByTestId("ekstre-satir-2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "2. satırı sil" }));
    await waitFor(() => expect(screen.queryByTestId("ekstre-satir-2")).toBeNull());
  });

  it("istasyonu yazarak arar ve seçer", async () => {
    renderPage();
    const input = await screen.findByRole("combobox", { name: /İstasyon/ });
    fireEvent.change(input, { target: { value: "ope" } });
    await waitFor(() =>
      expect(
        calls.some((c) => c.path.includes("/fleet/fuel-stations") && c.path.includes("search=ope")),
      ).toBe(true),
    );
    fireEvent.click(await screen.findByRole("option", { name: /Opet Gebze/ }));
    expect((input as HTMLInputElement).value).toContain("Opet Gebze");
  });

  it("önizleme hatasını ve mükerrer satırı o satırda gösterir, kaydı engeller", async () => {
    previewResult = {
      valid: false,
      currency: "TRY",
      totalAmount: 3430.5,
      totalLiters: 85.75,
      lines: [
        {
          lineNo: 1,
          plate: "34ABC123",
          date: "2026-11-05",
          liters: 45.5,
          amount: 1820,
          error: null,
          duplicate: false,
          warnings: [],
        },
        {
          lineNo: 2,
          plate: "34ABC124",
          date: "2026-11-06",
          liters: 30,
          amount: 1200.5,
          error: "Plaka sistemde yok",
          duplicate: false,
          warnings: [],
        },
        {
          lineNo: 3,
          plate: "06XYZ99",
          date: "2026-11-07",
          liters: 10.25,
          amount: 410,
          error: null,
          duplicate: true,
          warnings: [],
        },
      ],
    };
    renderPage();
    paste(await screen.findByLabelText("Plaka 1"), PASTE);
    await screen.findByTestId("ekstre-satir-3");
    await pickStation();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    const row2 = await screen.findByTestId("ekstre-satir-2");
    expect(row2.textContent).toContain("Plaka sistemde yok");
    expect(screen.getByTestId("ekstre-satir-3").textContent).toContain("Daha önce girilmiş");
    expect(screen.getByTestId("ekstre-satir-1").textContent).toContain("Uygun");
    const preview = calls.find((c) => c.path.endsWith("/preview"));
    expect(preview?.body).toMatchObject({
      stationId: "s1",
      branchId: "b1",
      lines: [{ plate: "34ABC123", liters: 45.5, amount: 1820, odometerKm: 120500 }, {}, {}],
    });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText("Kaydetmeden önce önizleyin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST" && c.path === "/fleet/fuel-statements")).toBe(
      false,
    );
  });

  it("temiz önizlemeden sonra kaydeder ve uyarıları gösterir", async () => {
    renderPage();
    paste(await screen.findByLabelText("Plaka 1"), PASTE);
    await screen.findByTestId("ekstre-satir-3");
    await pickStation();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText("Önizleme temiz; kaydedebilirsiniz.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText(/Ekstre kaydedildi: 3 satır/)).toBeTruthy();
    expect(screen.getByText(/depo kapasitesini aşıyor/)).toBeTruthy();
  });

  it("kayıttaki 409 çift satırı satırda gösterir", async () => {
    saveError = new ApiError(409, {
      code: "FUEL_STATEMENT_DUPLICATE_LINE",
      message: "Ekstrede daha önce girilmiş satır ya da fiş var.",
      details: ["line=2: 34ABC124"],
      traceId: null,
    });
    renderPage();
    paste(await screen.findByLabelText("Plaka 1"), PASTE);
    await screen.findByTestId("ekstre-satir-3");
    await pickStation();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    await screen.findByText("Önizleme temiz; kaydedebilirsiniz.");
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(screen.getByTestId("ekstre-satir-2").textContent).toContain("Daha önce girilmiş"),
    );
    expect(screen.getByText("Ekstrede daha önce girilmiş satır ya da fiş var.")).toBeTruthy();
  });

  it("istasyonsuz önizlemeyi istek atmadan reddeder; eksik satırı işaretler", async () => {
    renderPage();
    await screen.findByLabelText("Plaka 1");
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText("İstasyon seçin.")).toBeTruthy();
    await pickStation();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText("Plaka, tarih, litre ve tutar zorunlu.")).toBeTruthy();
    expect(calls.some((c) => c.path.endsWith("/preview"))).toBe(false);
  });

  it("kaydedilmiş yakıt ekstrelerini listeler ve iptal çağrısı yapar", async () => {
    renderPage();
    expect(await screen.findByText("Kasım ekstresi")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "İptal et" }));
    fireEvent.click(await screen.findByRole("button", { name: "Evet, iptal et" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/fleet/fuel-statements/st1/reverse"),
      ).toBe(true),
    );
  });
});
