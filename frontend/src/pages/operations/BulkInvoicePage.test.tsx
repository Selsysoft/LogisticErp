// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let invoiced = false;
/** Sunucudaki toplu faturanın durumu (kalıcı liste); null = hiç kesilmedi. */
let bulkStatus: "ISSUED" | "CANCELLED" | null = null;
let uploadFails = false;
const downloads: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
    apiUpload: async (path: string, form: FormData) => {
      calls.push({ method: "UPLOAD", path, body: form });
      if (uploadFails) throw new Error("disk dolu");
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { useCompanyStore } from "../../auth/companyStore";
import { BulkInvoicePage } from "./BulkInvoicePage";

const money = (amount: string) => ({ amount, currency: "TRY" });

function shipment(id: string, number: string, total: string, masked: boolean) {
  return {
    id,
    number,
    origin: "İstanbul",
    destination: "Ankara",
    plannedPickup: "2026-11-10T08:00:00Z",
    plannedDelivery: "2026-11-11T08:00:00Z",
    branchId: "b1",
    branchName: "Merkez",
    plates: "34 AB 1",
    net: masked ? null : money(total),
    vat: masked ? null : money("0"),
    withholding: masked ? null : money("0"),
    total: masked ? null : money(total),
    charges: masked ? null : money(id === "s1" ? "2150" : "0"),
  };
}

let masked = false;

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path === "/shipment/options") {
    return {
      customers: [
        { id: "a1", label: "Acme Lojistik" },
        { id: "a2", label: "Beta Gıda" },
      ],
      carriers: [],
      costAccounts: [],
      tariffs: [],
      taxRates: [{ id: "k20", label: "KDV %20" }],
      acceptedQuoteLines: [],
    };
  }
  if (method === "GET" && path.startsWith("/shipment/shipments/uninvoiced?")) {
    if (invoiced) return { shipments: [shipment("s2", "S-2", "2000.00", masked)], rebills: [] };
    return {
      shipments: [
        shipment("s1", "S-1", "1000.00", masked),
        shipment("s2", "S-2", "2000.00", masked),
      ],
      rebills: [
        {
          shareId: "r1",
          tripCostId: "c1",
          shipmentId: "s1",
          shipmentNumber: "S-1",
          kind: "TOLL",
          description: "Köprü",
          amount: masked ? null : money("150.00"),
          paidOn: "2026-11-10",
        },
      ],
    };
  }
  if (method === "GET" && path.startsWith("/shipment/freight-invoices?")) {
    const content = bulkStatus
      ? [
          {
            id: "f1",
            number: "F-001",
            shipmentId: null,
            accountId: "a1",
            companyId: "c1",
            invoiceDate: "2026-11-22",
            dueDate: "2026-12-22",
            net: money("1150.00"),
            vat: money("0"),
            withholding: money("0"),
            total: money("1150.00"),
            status: bulkStatus,
            kind: "BULK",
          },
        ]
      : [];
    return { content, page: 0, size: 50, totalElements: content.length, totalPages: 1 };
  }
  if (method === "POST" && path === "/shipment/freight-invoices/bulk") {
    invoiced = true;
    bulkStatus = "ISSUED";
    return {
      id: "f1",
      number: "F-001",
      shipmentId: null,
      accountId: "a1",
      companyId: "c1",
      invoiceDate: "2026-11-22",
      dueDate: "2026-12-22",
      net: money("1150.00"),
      vat: money("0"),
      withholding: money("0"),
      total: money("1150.00"),
      status: "ISSUED",
      kind: "FREIGHT",
    };
  }
  if (method === "POST" && path === "/shipment/invoices/f1/cancel") {
    invoiced = false;
    bulkStatus = "CANCELLED";
    return { id: "f1", number: "F-001", status: "CANCELLED", total: money("1150.00") };
  }
  return {};
}

function renderPage(permissions: string[]) {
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
      companies: [
        {
          id: "c1",
          code: "A",
          shortName: "Alfa",
          title: "Alfa A.Ş.",
          defaultCompany: true,
          active: true,
        },
      ],
    },
  });
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <BulkInvoicePage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

async function pickCustomer(label: string) {
  const input = await screen.findByRole("combobox", { name: "Müşteri" });
  fireEvent.change(input, { target: { value: label.slice(0, 4) } });
  fireEvent.click(await screen.findByRole("option", { name: label }));
}

const selectedTotal = () => screen.getByTestId("toplu-secili-toplam").textContent ?? "";

beforeEach(() => {
  calls.length = 0;
  bulkStatus = null;
  invoiced = false;
  uploadFails = false;
  masked = false;
  useCompanyStore.setState({ activeCompanyId: null });
});

afterEach(cleanup);

describe("Toplu fatura (P6-F1)", { timeout: 30_000 }, () => {
  it("müşteri seçilmeden boş durum ve yönlendirme gösterir", async () => {
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    expect(await screen.findByRole("heading", { level: 1, name: "Toplu Fatura" })).toBeTruthy();
    expect(await screen.findByText(/müşteri, şirket ve para birimi seçilince/)).toBeTruthy();
    expect(calls.some((call) => call.path.startsWith("/shipment/shipments/uninvoiced"))).toBe(
      false,
    );
  });

  it("kesilen fatura listesinin Excel düğmesi şirket, müşteri ve durum süzgecini taşır", async () => {
    downloads.length = 0;
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    fireEvent.click(await screen.findByRole("button", { name: "Excel" }));
    await waitFor(() => expect(downloads).toHaveLength(1));
    const [path, name] = downloads[0].split("|");
    const url = new URL(path, "http://x");
    expect(url.pathname).toBe("/shipment/freight-invoices/export");
    expect(url.searchParams.get("kind")).toBe("BULK");
    expect(url.searchParams.get("companyId")).toBe("c1");
    expect(url.searchParams.get("accountId")).toBe("a1");
    expect(url.searchParams.get("format")).toBe("XLSX");
    expect(name).toBe("navlun-faturalari.xlsx");
  });

  it("seçim değiştikçe toplam anında güncellenir; tümünü seç", async () => {
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    const box = await screen.findByRole("checkbox", { name: "S-1 seferini seç" });
    const query = calls.find((call) => call.path.startsWith("/shipment/shipments/uninvoiced"));
    expect(query?.path).toContain("accountId=a1");
    expect(query?.path).toContain("companyId=c1");
    expect(query?.path).toContain("currency=TRY");
    expect(selectedTotal()).toContain("0,00");

    // Sefer toplamı + bekleme/durak kalemleri (S-1: 1000 + 2150): kesilen fatura bunları içerir.
    fireEvent.click(box);
    expect(selectedTotal()).toContain("3.150,00");
    expect(screen.getByText("Bekleme + durak (KDV hariç): 2.150,00 TRY")).toBeTruthy();
    expect(screen.getByText(/bekleme ve durak kalemlerinin KDV'si/)).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "S-1 · Geçiş kalemini seç" }));
    expect(selectedTotal()).toContain("3.300,00");
    fireEvent.click(screen.getByRole("checkbox", { name: "Tümünü seç" }));
    expect(selectedTotal()).toContain("5.300,00");
    fireEvent.click(screen.getByRole("checkbox", { name: "Tümünü seç" }));
    expect(selectedTotal()).toContain("150,00");
    expect(selectedTotal()).not.toContain("5.300,00");

    // Arama satırları süzer (seçimi bozmaz).
    fireEvent.change(screen.getByLabelText("Seferlerde ara"), { target: { value: "S-2" } });
    expect(screen.queryByRole("checkbox", { name: "S-1 seferini seç" })).toBeNull();
    expect(screen.getByRole("checkbox", { name: "S-2 seferini seç" })).toBeTruthy();
  });

  it("belge yüklenmeden kesilince sarı uyarı; faturalanan sefer listeden çıkar; iptal", async () => {
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    fireEvent.click(await screen.findByRole("checkbox", { name: "S-1 seferini seç" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "S-1 · Geçiş kalemini seç" }));

    // Önizleme: kalem listesi + toplam.
    const preview = screen.getByRole("region", { name: "Önizleme" });
    expect(within(preview).getByText(/S-1 · İstanbul → Ankara/)).toBeTruthy();
    expect(within(preview).getByText("S-1 · Geçiş")).toBeTruthy();

    // Numara boşken kesilmez, alan hatası gösterilir.
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));
    expect(await screen.findByText("Fatura numarası zorunludur.")).toBeTruthy();
    expect(calls.some((call) => call.path === "/shipment/freight-invoices/bulk")).toBe(false);

    fireEvent.change(screen.getByLabelText(/Fatura no/), { target: { value: "F-001" } });
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));

    const warning = await screen.findByText(/belge yüklenmeden kesildi/);
    expect(warning.closest(".MuiAlert-standardWarning")).not.toBeNull();
    const post = calls.find((call) => call.path === "/shipment/freight-invoices/bulk");
    expect(post?.body).toMatchObject({
      accountId: "a1",
      companyId: "c1",
      currency: "TRY",
      number: "F-001",
      shipmentIds: ["s1"],
      rebillShareIds: ["r1"],
    });
    expect(calls.some((call) => call.method === "UPLOAD")).toBe(false);

    // Faturalanan sefer listede yok.
    await waitFor(() =>
      expect(screen.queryByRole("checkbox", { name: "S-1 seferini seç" })).toBeNull(),
    );
    expect(screen.getByRole("checkbox", { name: "S-2 seferini seç" })).toBeTruthy();

    // Kesilen fatura satırında iptal eylemi.
    fireEvent.click(screen.getByRole("button", { name: "F-001 faturasını iptal et" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(calls.some((call) => call.path === "/shipment/invoices/f1/cancel")).toBe(true),
    );
    expect(await screen.findByText("İptal edildi")).toBeTruthy();
    expect(await screen.findByRole("checkbox", { name: "S-1 seferini seç" })).toBeTruthy();
  });

  it("belge seçilince her seferin belgelerine yüklenir; uyarı çıkmaz", async () => {
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    fireEvent.click(await screen.findByRole("checkbox", { name: "Tümünü seç" }));
    fireEvent.change(screen.getByLabelText(/Fatura no/), { target: { value: "F-001" } });
    const file = new File(["pdf"], "fatura.pdf", { type: "application/pdf" });
    fireEvent.change(screen.getByTestId("toplu-belge"), { target: { files: [file] } });
    expect(screen.getByText("fatura.pdf")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));
    expect(await screen.findByText("F-001 numaralı fatura kesildi.")).toBeTruthy();
    const uploads = calls.filter((call) => call.method === "UPLOAD").map((call) => call.path);
    expect(uploads).toEqual([
      "/files?ownerType=SHIPMENT&ownerId=s1",
      "/files?ownerType=SHIPMENT&ownerId=s2",
    ]);
    expect(screen.queryByText(/belge yüklenmeden/)).toBeNull();
  });

  it("belge yüklenemezse fatura kesilmiş kalır, uyarı gösterilir", async () => {
    uploadFails = true;
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    fireEvent.click(await screen.findByRole("checkbox", { name: "S-1 seferini seç" }));
    fireEvent.change(screen.getByLabelText(/Fatura no/), { target: { value: "F-001" } });
    fireEvent.change(screen.getByTestId("toplu-belge"), {
      target: { files: [new File(["x"], "f.pdf", { type: "application/pdf" })] },
    });
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));
    expect(await screen.findByText(/belge yüklenemedi: disk dolu/)).toBeTruthy();
  });

  it("hiç kalem seçilmeden kesilmez", async () => {
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    await screen.findByRole("checkbox", { name: "S-1 seferini seç" });
    fireEvent.change(screen.getByLabelText(/Fatura no/), { target: { value: "F-001" } });
    fireEvent.click(screen.getByRole("button", { name: "Faturayı kes" }));
    expect(await screen.findByText("En az bir sefer ya da kalem seçin.")).toBeTruthy();
    expect(calls.some((call) => call.path === "/shipment/freight-invoices/bulk")).toBe(false);
  });

  it("FINANCIAL_VIEW yoksa tutar sütunları ve toplam gizli", async () => {
    masked = true;
    renderPage(["SHIPMENT_INVOICE"]);
    await pickCustomer("Acme Lojistik");
    fireEvent.click(await screen.findByRole("checkbox", { name: "S-1 seferini seç" }));
    expect(screen.queryByRole("columnheader", { name: "Toplam" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Tutar" })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Bekleme + durak" })).toBeNull();
    expect(screen.queryByTestId("toplu-secili-toplam")).toBeNull();
    expect(screen.getByText(/Tutarları görme izniniz yok/)).toBeTruthy();
    expect(screen.getAllByText("1 kalem seçili").length).toBeGreaterThan(0);
  });
});

describe("bekleme ve durak masrafı (P9-B2)", () => {
  it("aday seferde faturaya ayrı kalem girecek ek alacak gösterilir", async () => {
    masked = false;
    renderPage(["SHIPMENT_INVOICE", "FINANCIAL_VIEW"]);
    await pickCustomer("Acme Lojistik");
    await screen.findByRole("checkbox", { name: "S-1 seferini seç" });
    expect(screen.getByRole("columnheader", { name: "Bekleme + durak" })).toBeTruthy();
    expect(screen.getByText("2.150,00 TRY")).toBeTruthy();
  });
});
