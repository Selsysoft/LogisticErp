// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let rows: unknown[] = [];

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

const ROW = {
  id: "p1",
  fullName: "Ali Veli",
  position: "Muhasebe",
  companyId: "c1",
  companyName: "Alfa AŞ",
  branchId: "b1",
  branchName: "Merkez",
  hireDate: "2024-01-02",
  exitDate: null,
  status: "ACTIVE",
  nationalIdMasked: "123*****901",
  ibanMasked: "TR12**********34",
  hasAddress: true,
  userId: null,
  driverId: null,
  driver: false,
  accountId: "a1",
  missing: [{ code: "NATIONAL_ID", severity: "CRITICAL" }],
};
const OTHER = {
  ...ROW,
  id: "p2",
  fullName: "Zeynep Kaya",
  position: "Şoför",
  driver: true,
  missing: [],
};

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.startsWith("/personnel?")) return page(rows);
    if (path === "/personnel/p1") return ROW;
    if (path === "/personnel/p1/personal-data")
      return {
        id: "p1",
        nationalId: "12345678901",
        iban: "TR120000000000000000000034",
        address: "X",
      };
    if (path.startsWith("/organization/branches"))
      return {
        content: [{ id: "b1", code: "M", name: "Merkez", companyId: "c1", companyName: "Alfa AŞ" }],
      };
    throw new Error(`yanıt yok ${path}`);
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    if (path === "/personnel/from-drivers")
      return { created: 3, existing: 1, skippedDriverCodes: ["S9"] };
    return ROW;
  },
}));

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { PersonnelPage } from "./PersonnelPage";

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

function renderPage(url = "/personnel") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <PersonnelPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const nameButton = (name: string) => screen.findByRole("button", { name: `${name} kartını aç` });

beforeEach(() => {
  calls.length = 0;
  rows = [ROW, OTHER];
  login(["PERSONNEL_VIEW", "PERSONNEL_EDIT"]);
});
afterEach(cleanup);

describe("Personel listesi", () => {
  it("satırları ve eksik ikonunu gösterir, süzgeç çubuğu vardır", async () => {
    renderPage();
    await nameButton("Ali Veli");
    await nameButton("Zeynep Kaya");
    expect(screen.getAllByRole("img", { name: /eksik/i }).length).toBe(1);
    expect(document.getElementById("personel-suzgec")).toBeTruthy();
  });

  it("eksik durumu süzgeci eksikli satırı bırakır", async () => {
    renderPage("/personnel?eksik=COMPLETE");
    await nameButton("Zeynep Kaya");
    expect(screen.queryByRole("button", { name: "Ali Veli kartını aç" })).toBeNull();
  });

  it("boş listede Personel ekle düğmesi çekmeceyi açar", async () => {
    rows = [];
    renderPage();
    expect(await screen.findByText("Henüz personel kaydı yok.")).toBeTruthy();
    const buttons = screen.getAllByRole("button", { name: "Personel ekle" });
    fireEvent.click(buttons[buttons.length - 1]);
    expect(await screen.findByRole("heading", { name: "Yeni personel" })).toBeTruthy();
  });

  it("düzenleme izni yoksa ekle ve üret düğmeleri görünmez", async () => {
    login(["PERSONNEL_VIEW"]);
    rows = [];
    renderPage();
    expect(await screen.findByText("Henüz personel kaydı yok.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Personel ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Sürücülerden personel üret" })).toBeNull();
  });

  it("kart maskeli açılır; göster düğmesi personal-data ucunu çağırır", async () => {
    renderPage();
    fireEvent.click(await nameButton("Ali Veli"));
    const tc = (await screen.findByLabelText("T.C. kimlik no")) as HTMLInputElement;
    expect(tc.value).toBe("123*****901");
    fireEvent.click(screen.getByRole("button", { name: "T.C. kimlik no göster" }));
    await waitFor(() => expect(tc.value).toBe("12345678901"));
    expect(calls.some((c) => c.path === "/personnel/p1/personal-data")).toBe(true);
    expect((screen.getByLabelText("IBAN") as HTMLInputElement).value).toBe(
      "TR120000000000000000000034",
    );
  });

  it("izinsiz kullanıcıda göster düğmesi yoktur ve alanlar salt okunurdur", async () => {
    login(["PERSONNEL_VIEW"]);
    renderPage();
    fireEvent.click(await nameButton("Ali Veli"));
    const tc = (await screen.findByLabelText("T.C. kimlik no")) as HTMLInputElement;
    expect(tc.readOnly).toBe(true);
    expect(screen.queryByRole("button", { name: /göster/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Kaydet" })).toBeNull();
  });

  it("yeni kartta ad ve iş yeri zorunludur, geçerliyse POST gider", async () => {
    renderPage();
    await nameButton("Ali Veli");
    fireEvent.click(screen.getByRole("button", { name: "Personel ekle" }));
    const drawer = await screen.findByRole("region", { name: "Yeni personel" });
    fireEvent.click(within(drawer).getByRole("button", { name: "Kaydet" }));
    expect((await within(drawer).findAllByText("Bu alan zorunlu.")).length).toBeGreaterThan(0);
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(drawer).getByLabelText(/Ad soyad/), { target: { value: "Yeni Kişi" } });
    fireEvent.mouseDown(within(drawer).getByLabelText(/İş yeri/));
    fireEvent.click(await screen.findByRole("option", { name: /Merkez/ }));
    fireEvent.click(within(drawer).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.some((c) => c.method === "POST" && c.path === "/personnel")).toBe(true),
    );
    const post = calls.find((c) => c.method === "POST")!.body as Record<string, unknown>;
    expect(post.fullName).toBe("Yeni Kişi");
    expect(post.branchId).toBe("b1");
    expect(post.nationalId).toBeNull();
  });

  it("sürücülerden üret: onay sonrası uç çağrılır ve sonuç bildirilir", async () => {
    renderPage();
    await nameButton("Ali Veli");
    fireEvent.click(screen.getByRole("button", { name: "Sürücülerden personel üret" }));
    expect(await screen.findByText(/Kartı olmayan her sürücü/)).toBeTruthy();
    expect(calls.some((c) => c.path === "/personnel/from-drivers")).toBe(false);
    fireEvent.click(screen.getByRole("button", { name: "Üret" }));
    expect(
      await screen.findByText(/3 kart açıldı, 1 kart zaten vardı, 1 sürücü atlandı/),
    ).toBeTruthy();
    expect(calls.some((c) => c.method === "POST" && c.path === "/personnel/from-drivers")).toBe(
      true,
    );
  });

  it("onay diyalogunda vazgeçilirse uç çağrılmaz", async () => {
    renderPage();
    await nameButton("Ali Veli");
    fireEvent.click(screen.getByRole("button", { name: "Sürücülerden personel üret" }));
    fireEvent.click(await screen.findByRole("button", { name: "Vazgeç" }));
    await waitFor(() => expect(screen.queryByText(/Kartı olmayan her sürücü/)).toBeNull());
    expect(calls.some((c) => c.path === "/personnel/from-drivers")).toBe(false);
  });
});
