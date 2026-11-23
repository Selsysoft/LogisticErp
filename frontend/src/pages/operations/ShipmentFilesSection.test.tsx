// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
const revoked: string[] = [];
let blobFails = false;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return respond(path);
    },
    apiRequest: async (method: string, path: string) => {
      calls.push({ method, path });
      return {};
    },
    apiUpload: async (path: string, form: FormData) => {
      calls.push({ method: "UPLOAD", path, body: (form.get("file") as File).name });
      return {};
    },
    apiBlobUrl: async (path: string) => {
      calls.push({ method: "BLOB", path });
      if (blobFails) throw new Error("x");
      return "blob:onizleme";
    },
    apiDownload: async (path: string) => {
      calls.push({ method: "DOWNLOAD", path });
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { ShipmentFilesSection } from "./ShipmentFilesSection";

const FILES = [
  {
    id: "f1",
    fileName: "irsaliye.pdf",
    contentType: "application/pdf",
    sizeBytes: 2048,
    previewable: true,
    documentTypeId: "t1",
    documentTypeCode: "WAYBILL",
    documentTypeName: "İrsaliye",
    documentNo: "IR-9",
    description: "Teslim irsaliyesi",
    createdBy: "u1",
    createdByName: "Ayşe Kaya",
    createdAt: "2026-11-10T09:00:00Z",
  },
  {
    id: "f2",
    fileName: "eski.xlsx",
    contentType: "application/vnd.ms-excel",
    sizeBytes: 100,
    previewable: false,
    documentTypeId: null,
    documentTypeCode: null,
    documentTypeName: null,
    documentNo: null,
    description: null,
    createdBy: "u1",
    createdByName: null,
    createdAt: "2026-11-10T09:00:00Z",
  },
];
let files = FILES;

function respond(path: string): unknown {
  if (path.startsWith("/shipment/file-types")) {
    return [
      { id: "t1", code: "WAYBILL", name: "İrsaliye", builtin: true, active: true },
      { id: "t9", code: "FIRMA", name: "Gümrük evrakı", builtin: false, active: true },
    ];
  }
  if (path === "/shipment/shipments/s1/files") return files;
  throw new Error(`beklenmeyen ${path}`);
}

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

function renderSection() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ShipmentFilesSection shipmentId="s1" />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  revoked.length = 0;
  blobFails = false;
  files = FILES;
  login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
  vi.spyOn(URL, "revokeObjectURL").mockImplementation((url) => {
    revoked.push(url);
  });
});
afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("ShipmentFilesSection", () => {
  it("tür, belge no, açıklama ve yükleyeni listeler; türsüz eski dosya 'Türsüz' yazar", async () => {
    renderSection();
    expect(await screen.findByText("İrsaliye")).toBeTruthy();
    expect(screen.getByText("IR-9")).toBeTruthy();
    expect(screen.getByText("Teslim irsaliyesi")).toBeTruthy();
    expect(screen.getByText("Ayşe Kaya")).toBeTruthy();
    expect(screen.getByText("Türsüz")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "eski.xlsx önizle" })).toBeNull();
  });

  it("yükleme: tür (firma türleri dahil) + belge no + açıklama + dosya ile gönderir", async () => {
    renderSection();
    await screen.findByText("İrsaliye");
    fireEvent.click(screen.getByRole("button", { name: "Belge yükle" }));
    const dialog = await screen.findByRole("dialog");
    // zorunlu alanlar boşken gönderim yapılmaz
    fireEvent.click(within(dialog).getByRole("button", { name: "Yükle" }));
    expect(calls.some((c) => c.method === "UPLOAD")).toBe(false);
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Belge türü/ }));
    expect(await screen.findByText("Firma belge türleri")).toBeTruthy();
    fireEvent.click(screen.getByRole("option", { name: "Gümrük evrakı" }));
    fireEvent.change(within(dialog).getByLabelText("Belge no"), { target: { value: "GM-5" } });
    fireEvent.change(within(dialog).getByLabelText("Açıklama"), { target: { value: "Çıkış" } });
    const input = dialog.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, {
      target: { files: [new File(["x"], "gumruk.pdf", { type: "application/pdf" })] },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Yükle" }));
    await waitFor(() => expect(calls.some((c) => c.method === "UPLOAD")).toBe(true));
    const upload = calls.find((c) => c.method === "UPLOAD");
    expect(upload?.path).toBe(
      "/shipment/shipments/s1/files?documentTypeId=t9&documentNo=GM-5&description=%C3%87%C4%B1k%C4%B1%C5%9F",
    );
    expect(upload?.body).toBe("gumruk.pdf");
  }, 20000);

  it("PDF önizleme diyaloğu ucu açar ve kapanınca adresi bırakır", async () => {
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: "irsaliye.pdf önizle" }));
    const dialog = await screen.findByRole("dialog");
    await waitFor(() => expect(dialog.querySelector("iframe")).not.toBeNull());
    expect(calls.some((c) => c.method === "BLOB" && c.path === "/files/f1/preview")).toBe(true);
    fireEvent.click(within(dialog).getByRole("button", { name: "Kapat" }));
    await waitFor(() => expect(revoked).toContain("blob:onizleme"));
  });

  it("önizleme açılamazsa uyarı yazar", async () => {
    blobFails = true;
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: "irsaliye.pdf önizle" }));
    expect(await screen.findByText("Önizleme açılamadı.")).toBeTruthy();
  });

  it("yetki yoksa yükle ve sil düğmeleri görünmez; boş durum ekleme düğmesi taşır", async () => {
    login(["SHIPMENT_VIEW"]);
    renderSection();
    await screen.findByText("İrsaliye");
    expect(screen.queryByRole("button", { name: "Belge yükle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /^Sil/ })).toBeNull();
    cleanup();
    login(["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"]);
    files = [];
    renderSection();
    expect(await screen.findByText("Bu sefere yüklenmiş belge yok.")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Belge yükle" }).length).toBe(2);
  });

  it("indirme ve silme ilgili uçları çağırır", async () => {
    renderSection();
    fireEvent.click(await screen.findByRole("button", { name: "irsaliye.pdf indir" }));
    await waitFor(() => expect(calls.some((c) => c.method === "DOWNLOAD")).toBe(true));
    fireEvent.click(screen.getByRole("button", { name: "Sil irsaliye.pdf" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "DELETE" && c.path === "/files/f1")).toBe(true),
    );
  });
});
