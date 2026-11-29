// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; file?: string };
const calls: Call[] = [];
let previewResult: unknown;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string) => {
      calls.push({ method: "DOWNLOAD", path });
    },
    apiUpload: async (path: string, form: FormData) => {
      calls.push({ method: "UPLOAD", path, file: (form.get("file") as File).name });
      if (path.startsWith("/fleet/import/preview")) return previewResult;
      return { ...(previewResult as object), applied: true };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { FleetImportPage } from "./FleetImportPage";
import type { FleetImportResult } from "./importTypes";

const VALID: FleetImportResult = {
  applied: false,
  valid: true,
  vehicles: 2,
  drivers: 1,
  documents: 3,
  odometerReadings: 1,
  assignments: 1,
  updated: 0,
  rows: [
    {
      sheet: "DRIVER",
      line: 2,
      key: "D1",
      name: "Ali Veli",
      action: "CREATE",
      status: "READY",
      error: null,
      warning: null,
    },
    {
      sheet: "VEHICLE",
      line: 2,
      key: "34AB123",
      name: "Volvo",
      action: "CREATE",
      status: "READY",
      error: null,
      warning: null,
    },
    {
      sheet: "VEHICLE",
      line: 3,
      key: "34DR001",
      name: null,
      action: "CREATE",
      status: "READY",
      error: null,
      warning: null,
    },
  ],
};
const INVALID: FleetImportResult = {
  ...VALID,
  valid: false,
  rows: [
    VALID.rows[0],
    {
      sheet: "VEHICLE",
      line: 2,
      key: "34AB123",
      name: "Volvo",
      action: "CREATE",
      status: "ERROR",
      error: "Tür geçersiz: UÇAK.",
      warning: null,
    },
  ],
};

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <FleetImportPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function pick(name = "filo.xlsx") {
  const input = screen.getByLabelText("Dosya seç (.xlsx)") as HTMLInputElement;
  fireEvent.change(input, { target: { files: [new File(["x"], name)] } });
}

beforeEach(() => {
  calls.length = 0;
  previewResult = VALID;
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

describe("Filo toplu içe aktarma (DA-2 2.6)", { timeout: 30_000 }, () => {
  it("şablon indirilir; dosya seçilmeden önizleme ve kayıt yapılamaz", async () => {
    renderPage();
    expect(screen.getByRole("heading", { name: "Toplu içe aktarma" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Şablonu indir" }));
    await waitFor(() =>
      expect(calls).toContainEqual({ method: "DOWNLOAD", path: "/fleet/import/template" }),
    );
    expect(screen.getByRole("button", { name: "Önizle" }).hasAttribute("disabled")).toBe(true);
    expect(screen.getByRole("button", { name: "Kaydet" }).hasAttribute("disabled")).toBe(true);
  });

  it("hatalı önizlemede satır hatası görünür ve kayıt kapalı kalır", async () => {
    previewResult = INVALID;
    renderPage();
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText("Tür geçersiz: UÇAK.")).toBeTruthy();
    expect(screen.getByText(/1 satırda hata var/)).toBeTruthy();
    expect(screen.getByText("Hatalı")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Kaydet" }).hasAttribute("disabled")).toBe(true);
    expect(calls).toContainEqual({
      method: "UPLOAD",
      path: "/fleet/import/preview",
      file: "filo.xlsx",
    });

    // Yalnız hatalı satırlar süzgeci hazır satırı gizler.
    expect(screen.getByText("Ali Veli")).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "Yalnız hatalı satırlar" }));
    expect(screen.queryByText("Ali Veli")).toBeNull();
  });

  it("hatasız önizleme kaydedilir; yeni dosya seçimi sonucu sıfırlar", async () => {
    renderPage();
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText("Dosya hatasız; kaydetmeye hazır.")).toBeTruthy();
    expect(screen.getByText(/2 araç, 1 sürücü, 3 belge, 1 km kaydı, 1 eşleme/)).toBeTruthy();
    const save = screen.getByRole("button", { name: "Kaydet" });
    expect(save.hasAttribute("disabled")).toBe(false);
    fireEvent.click(save);
    expect(await screen.findByText("İçe aktarma tamamlandı.")).toBeTruthy();
    expect(calls).toContainEqual({ method: "UPLOAD", path: "/fleet/import", file: "filo.xlsx" });
    expect(screen.getByRole("button", { name: "Kaydet" }).hasAttribute("disabled")).toBe(true);

    pick("yeni.xlsx");
    expect(screen.queryByText("İçe aktarma tamamlandı.")).toBeNull();
    expect(screen.getByText("Seçilen dosya: yeni.xlsx")).toBeTruthy();
  });

  it("mevcut eşlemeyi kapatacak satır uyarıyla gösterilir, kayıt açık kalır", async () => {
    previewResult = {
      ...VALID,
      rows: [
        {
          sheet: "VEHICLE",
          line: 2,
          key: "34NEW01",
          name: null,
          action: "CREATE",
          status: "READY",
          error: null,
          warning: "S001 sürücüsü şu an 34XYZ01 aracında; kayıtta o eşleme kapanır.",
        },
      ],
    };
    renderPage();
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(
      await screen.findByText("S001 sürücüsü şu an 34XYZ01 aracında; kayıtta o eşleme kapanır."),
    ).toBeTruthy();
    expect(screen.getByText("Hazır, uyarılı")).toBeTruthy();
    expect(screen.getByText(/1 satırda uyarı var/)).toBeTruthy();
    expect(screen.getByRole("button", { name: "Kaydet" }).hasAttribute("disabled")).toBe(false);
  });

  it("eşleşirse güncelle açıkken istekler updateExisting taşır ve güncelleme sayısı görünür", async () => {
    previewResult = {
      ...VALID,
      updated: 2,
      rows: [{ ...VALID.rows[0], action: "UPDATE" }],
    };
    renderPage();
    pick();
    fireEvent.click(screen.getByRole("checkbox", { name: /Eşleşirse güncelle/ }));
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    expect(await screen.findByText(/2 kayıt güncellenecek/)).toBeTruthy();
    expect(screen.getByText("Güncelle")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText("İçe aktarma tamamlandı.")).toBeTruthy();
    expect(calls.map((c) => c.path)).toEqual([
      "/fleet/import/preview?updateExisting=true",
      "/fleet/import?updateExisting=true",
    ]);
  });
});
