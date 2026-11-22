// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: { method: string; path: string }[] = [];
let previewResult: unknown;

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string) => {
      calls.push({ method: "DOWNLOAD", path });
    },
    apiUpload: async (path: string) => {
      calls.push({ method: "UPLOAD", path });
      if (path.includes("/preview")) return previewResult;
      return { ...(previewResult as object), applied: true };
    },
  };
});

import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { CrmImportPanel, type CrmImportResult } from "./CrmImportPanel";

const OK: CrmImportResult = {
  type: "CUSTOMERS",
  applied: false,
  updateExisting: false,
  created: 2,
  updated: 0,
  skipped: 0,
  errors: 0,
  rows: [{ line: 2, key: "C1", name: "Acme", action: "CREATE", message: null }],
};
const BAD: CrmImportResult = {
  ...OK,
  errors: 1,
  rows: [{ line: 3, key: "C2", name: null, action: "ERROR", message: "Vergi no geçersiz." }],
};

function setPermissions(permissions: string[]) {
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
function renderPanel() {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <CrmImportPanel kind="customers" />
    </QueryClientProvider>,
  );
}
function pick() {
  const input = screen.getByLabelText("Dosya seç (.csv)") as HTMLInputElement;
  fireEvent.change(input, { target: { files: [new File(["x"], "m.csv")] } });
}

beforeEach(() => {
  calls.length = 0;
  previewResult = OK;
  setPermissions(["CRM_VIEW", "CRM_EDIT"]);
});
afterEach(cleanup);

describe("CrmImportPanel", () => {
  it("şablonu indirir", async () => {
    renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "Şablonu indir (.csv)" }));
    await waitFor(() => expect(calls[0].path).toBe("/crm/import/customers/template"));
  });

  it("önizleme sonrası yükler ve sonucu gösterir", async () => {
    renderPanel();
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    await screen.findByText("Önizleme hatasız; yükleyebilirsiniz.");
    fireEvent.click(screen.getByRole("button", { name: "Yükle" }));
    await screen.findByText("Yükleme tamamlandı.");
    expect(calls.map((c) => c.path)).toEqual([
      "/crm/import/customers/preview?updateExisting=false",
      "/crm/import/customers/commit?updateExisting=false",
    ]);
  });

  it("hatalı satırı nedeniyle gösterir ve yüklemeyi kapatır", async () => {
    previewResult = BAD;
    renderPanel();
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    await screen.findByText("Vergi no geçersiz.");
    expect(screen.getByText("1 satırda hata var; düzeltip yeniden önizleyin.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Yükle" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
  });

  it("eşleşirse güncelle seçeneğini uca iletir", async () => {
    renderPanel();
    fireEvent.click(screen.getByLabelText("Eşleşirse güncelle"));
    pick();
    fireEvent.click(screen.getByRole("button", { name: "Önizle" }));
    await screen.findByText("Önizleme hatasız; yükleyebilirsiniz.");
    expect(calls[0].path).toBe("/crm/import/customers/preview?updateExisting=true");
  });

  it("izinsiz kullanıcıda düğme yoktur", () => {
    setPermissions(["CRM_VIEW"]);
    renderPanel();
    expect(screen.queryByRole("button", { name: "Yükle" })).toBeNull();
    expect(screen.getByText("Bu ekranı kullanma yetkiniz yok.")).toBeTruthy();
  });
});
