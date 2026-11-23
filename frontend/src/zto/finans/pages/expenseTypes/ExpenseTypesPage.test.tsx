// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../../i18n";
import { fakeApi, headers, renderAt, signIn } from "../definitions/definitionTestUtils";
import { ExpenseTypeFormPage } from "./ExpenseTypeFormPage";
import { ExpenseTypesPage } from "./ExpenseTypesPage";
import { codeFromName, findDuplicate, uniqueCode } from "./expenseTypesLogic";

vi.mock("../../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../../api/client")>()),
  apiGet: (path: string) => fakeApi.request("GET", path),
  apiRequest: (method: string, path: string, body?: unknown) => fakeApi.request(method, path, body),
}));

const MANAGER = ["FINANCE_VIEW", "FINANCE_MANAGE"];
const TYPES = [
  { id: "t1", code: "GENEL_GIDER", name: "Genel Gider" },
  { id: "t2", code: "OTOPARK", name: "Otopark" },
];
const ROUTES = {
  "tanimlar/masraf-turleri": <ExpenseTypesPage />,
  "tanimlar/masraf-turleri/yeni": <ExpenseTypeFormPage />,
};

beforeEach(() => fakeApi.reset());
afterEach(cleanup);
vi.setConfig({ testTimeout: 20_000 });

describe("ExpenseTypesPage", () => {
  it("türleri listeler; düzenle/sil düğmesi yok", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    renderAt("/zto-finans/tanimlar/masraf-turleri", ROUTES);
    expect(await screen.findByRole("heading", { name: /Masraf Türleri Listesi/ })).toBeTruthy();
    expect(await screen.findByText("Genel Gider")).toBeTruthy();
    expect(screen.getByText("Otopark")).toBeTruthy();
    expect(headers()).toEqual(["Ad", "Anahtar"]);
    expect(screen.queryByTitle("Sil")).toBeNull();
    expect(screen.queryByTitle("Düzenle")).toBeNull();
    expect(screen.getByRole("link", { name: /Yeni Kayıt/ })).toBeTruthy();
  });

  it("yalnız FINANCE_VIEW: Yeni Kayıt yok", async () => {
    signIn(["FINANCE_VIEW"]);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    renderAt("/zto-finans/tanimlar/masraf-turleri", ROUTES);
    await screen.findByText("Genel Gider");
    expect(screen.queryByRole("link", { name: /Yeni Kayıt/ })).toBeNull();
  });

  it("boş durumda ekleme bağlantısı gösterir", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", []);
    renderAt("/zto-finans/tanimlar/masraf-turleri", ROUTES);
    expect(await screen.findByText(/Henüz masraf türü yok/)).toBeTruthy();
    expect(screen.getByRole("link", { name: /İlk masraf türünü ekleyin/ })).toBeTruthy();
  });
});

describe("ExpenseTypeFormPage", () => {
  it("yeni tür oluşturur (anahtar addan türetilir)", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    fakeApi.on("POST", "/finance/expense-types", { id: "t3", code: "YIKAMA", name: "Yıkama" });
    renderAt("/zto-finans/tanimlar/masraf-turleri/yeni", ROUTES);
    const input = await screen.findByLabelText(/Ad:/);
    fireEvent.change(input, { target: { value: "Yıkama" } });
    expect(await screen.findByText(/kullanılabilir/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Yeni Masraf Türü Oluştur/ }));
    await waitFor(() =>
      expect(fakeApi.calls.find((c) => c.method === "POST")?.body).toEqual({
        name: "Yıkama",
        code: "YIKAMA",
      }),
    );
    expect(await screen.findByText("Masraf Türleri Listesi")).toBeTruthy();
  });

  it("aynı ad (Türkçe harf duyarsız) engellenir", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    renderAt("/zto-finans/tanimlar/masraf-turleri/yeni", ROUTES);
    const input = await screen.findByLabelText(/Ad:/);
    await screen.findByRole("button", { name: /Yeni Masraf Türü Oluştur/ });
    await waitFor(() => expect(fakeApi.calls.some((c) => c.method === "GET")).toBe(true));
    fireEvent.change(input, { target: { value: "genel gider" } });
    fireEvent.blur(input);
    expect(await screen.findByText(/zaten mevcut/)).toBeTruthy();
    const button = screen.getByRole("button", { name: /Yeni Masraf Türü Oluştur/ });
    expect((button as HTMLButtonElement).disabled).toBe(true);
    expect(fakeApi.calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("boş ad blur'da uyarı verir", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    renderAt("/zto-finans/tanimlar/masraf-turleri/yeni", ROUTES);
    const input = await screen.findByLabelText(/Ad:/);
    fireEvent.blur(input);
    expect(await screen.findByText(/Lütfen bir masraf türü adı girin/)).toBeTruthy();
  });

  it("sunucu hatasında hata iletisi gösterir", async () => {
    signIn(MANAGER);
    fakeApi.on("GET", "/finance/expense-types", TYPES);
    fakeApi.on("POST", "/finance/expense-types", () => {
      throw new Error("Sunucu hatası");
    });
    renderAt("/zto-finans/tanimlar/masraf-turleri/yeni", ROUTES);
    fireEvent.change(await screen.findByLabelText(/Ad:/), { target: { value: "Ceza" } });
    fireEvent.click(await screen.findByRole("button", { name: /Yeni Masraf Türü Oluştur/ }));
    expect(await screen.findByText(/Hata oluştu: Sunucu hatası/)).toBeTruthy();
  });
});

describe("expenseTypesLogic", () => {
  it("anahtar türetme ve çakışma", () => {
    expect(codeFromName("Köprü Geçiş Ücreti")).toBe("KOPRU_GECIS_UCRETI");
    expect(codeFromName("---")).toBe("TUR");
    expect(codeFromName("a".repeat(80)).length).toBe(50);
    expect(uniqueCode(TYPES, "Otopark")).toBe("OTOPARK_2");
    expect(uniqueCode([...TYPES, { id: "x", code: "OTOPARK_2", name: "x" }], "Otopark")).toBe(
      "OTOPARK_3",
    );
    expect(findDuplicate(TYPES, "  OTOPARK ")?.id).toBe("t2");
    expect(findDuplicate(TYPES, "  ")).toBeNull();
  });
});
