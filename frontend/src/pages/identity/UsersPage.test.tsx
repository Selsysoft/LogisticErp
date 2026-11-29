// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { Me, useAuthStore } from "../../auth/authStore";
import type { Page, Role, User } from "./types";
import { UsersPage } from "./UsersPage";

vi.mock("../../api/client", async (original) => ({
  ...(await original<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

const get = vi.mocked(apiGet);
const request = vi.mocked(apiRequest);

const role = (id: string, code: string, name: string): Role => ({
  id,
  code,
  name,
  locked: false,
  priority: 1,
  landingPath: "/",
  permissions: [],
});
const OWNER = role("r0", "PATRON", "Patron");
const FINANCE = role("r1", "FINANCE", "Finans");
const DRIVER = role("r2", "DRIVER", "Sürücü");

const user = (id: string, email: string, over: Partial<User> = {}): User => ({
  id,
  email,
  fullName: `Ad ${id}`,
  status: "ACTIVE",
  twoFactorEnabled: false,
  roles: [FINANCE],
  mailIssue: null,
  branchScope: "ALL",
  mustChangePassword: false,
  ...over,
});

const ME: Me = {
  id: "me",
  email: "yonetici@acme.test",
  fullName: "Yönetici",
  tenant: "acme",
  permissions: ["USER_VIEW", "USER_MANAGE"],
  roles: ["Finans"],
  landingPath: "/users",
  twoFactorEnabled: false,
};

let rows: User[];
let search = "";

function Location() {
  search = useLocation().search;
  return null;
}

function renderPage(entry = "/users") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <UsersPage />
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  rows = [
    user("me", "yonetici@acme.test"),
    user("u1", "surucu@acme.test", { roles: [DRIVER], status: "INVITED" }),
    user("u2", "patron@acme.test", { roles: [OWNER] }),
    user("u3", "kapali@acme.test", { status: "DISABLED", branchScope: "LIMITED" }),
  ];
  get.mockReset();
  request.mockReset();
  get.mockImplementation(async (path: string) => {
    if (path.startsWith("/identity/users?")) {
      return {
        content: rows,
        page: 0,
        size: 200,
        totalElements: rows.length,
        totalPages: 1,
      } satisfies Page<User>;
    }
    if (path === "/identity/roles") return [OWNER, FINANCE, DRIVER];
    throw new Error(`beklenmeyen istek ${path}`);
  });
  request.mockResolvedValue(undefined);
  useAuthStore.setState({ status: "authenticated", me: ME });
});

afterEach(() => {
  cleanup();
  search = "";
});

async function openMenu(email: string) {
  const row = (await screen.findByText(email)).closest("tr")!;
  fireEvent.click(within(row).getByRole("button", { name: "Diğer işlemler" }));
  return screen.getByRole("menu");
}

describe("Kullanıcılar (DA 3.14)", { timeout: 30_000 }, () => {
  it("listeyi tek istekte (200) çeker; durum çipi ve rol kartı süzer, süzgeç adreste", async () => {
    renderPage();
    await screen.findByText("surucu@acme.test");
    expect(get).toHaveBeenCalledWith("/identity/users?page=0&size=200&sort=email");

    const chips = screen.getByRole("group", { name: "Durum" });
    fireEvent.click(within(chips).getByRole("button", { name: "Davet edildi 1" }));
    await waitFor(() => expect(search).toBe("?durum=INVITED"));
    expect(screen.queryByText("yonetici@acme.test")).toBeNull();
    expect(screen.getByText("surucu@acme.test")).toBeTruthy();
  });

  it("adresteki rol süzgeciyle açılır", async () => {
    renderPage("/users?rol=Patron");
    await screen.findByText("patron@acme.test");
    expect(screen.queryByText("surucu@acme.test")).toBeNull();
  });

  it("şifre tanımla diyaloğu newPassword + mustChangePassword gövdesini gönderir", async () => {
    renderPage();
    const menu = await openMenu("surucu@acme.test");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /Şifre tanımla/ }));
    const dialog = await screen.findByRole("dialog");
    expect(
      (within(dialog).getByRole("checkbox", { name: /İlk girişte/ }) as HTMLInputElement).checked,
    ).toBe(true);
    fireEvent.change(within(dialog).getByLabelText("Yeni şifre"), {
      target: { value: "Gizli12345" },
    });
    fireEvent.change(within(dialog).getByLabelText("Yeni şifre (tekrar)"), {
      target: { value: "Gizli12345" },
    });
    fireEvent.click(within(dialog).getByRole("checkbox", { name: /İlk girişte/ }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));

    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("PUT", "/identity/users/u1/password", {
        newPassword: "Gizli12345",
        mustChangePassword: false,
      }),
    );
    expect(await screen.findByText("Şifre tanımlandı.")).toBeTruthy();
  });

  it("şifreler uyuşmazsa istek gitmez", async () => {
    renderPage();
    const menu = await openMenu("surucu@acme.test");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /Şifre tanımla/ }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText("Yeni şifre"), { target: { value: "a1" } });
    fireEvent.change(within(dialog).getByLabelText("Yeni şifre (tekrar)"), {
      target: { value: "b2" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText("Şifreler aynı değil.")).toBeTruthy();
    expect(request).not.toHaveBeenCalled();
  });

  it("kendi satırında şifre, devre dışı ve sil pasif; nedeni yazılı", async () => {
    renderPage();
    const menu = await openMenu("yonetici@acme.test");
    const password = within(menu).getByRole("menuitem", { name: /Şifre tanımla/ });
    const disable = within(menu).getByRole("menuitem", { name: /Devre dışı bırak/ });
    const remove = within(menu).getByRole("menuitem", { name: /Sil/ });
    for (const item of [password, disable, remove]) {
      expect(item.getAttribute("aria-disabled")).toBe("true");
    }
    expect(within(disable).getByText("Kendi hesabınızı devre dışı bırakamazsınız.")).toBeTruthy();
    expect(within(password).getByText(/Hesabım sayfasından/)).toBeTruthy();
  });

  it("kendi hesabını düzenlerken 'Hesap etkin' anahtarı pasif", async () => {
    renderPage();
    const row = (await screen.findByText("yonetici@acme.test")).closest("tr")!;
    fireEvent.click(within(row).getByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog");
    expect(
      (within(dialog).getByRole("checkbox", { name: "Hesap etkin" }) as HTMLInputElement).disabled,
    ).toBe(true);
    expect(within(dialog).getByText("Kendi hesabınızı devre dışı bırakamazsınız.")).toBeTruthy();
  });

  it("patron olmayan yönetici patronun şifresini tanımlayamaz; devre dışı kullanıcıya da", async () => {
    renderPage();
    let menu = await openMenu("patron@acme.test");
    expect(
      within(menu)
        .getByRole("menuitem", { name: /Şifre tanımla/ })
        .getAttribute("aria-disabled"),
    ).toBe("true");
    expect(within(menu).getByText(/yalnız patron tanımlar/)).toBeTruthy();
    fireEvent.keyDown(menu, { key: "Escape" });
    await waitFor(() => expect(screen.queryByRole("menu")).toBeNull());

    menu = await openMenu("kapali@acme.test");
    expect(within(menu).getByText(/önce etkinleştirin/)).toBeTruthy();
  });

  it("patron yönetici patronun şifresini tanımlayabilir", async () => {
    rows[0] = user("me", "yonetici@acme.test", { roles: [OWNER] });
    renderPage();
    const menu = await openMenu("patron@acme.test");
    expect(
      within(menu)
        .getByRole("menuitem", { name: /Şifre tanımla/ })
        .getAttribute("aria-disabled"),
    ).toBeNull();
  });

  it("devre dışı bırakma onaylıdır ve enabled=false ile günceller; kapalıyı etkinleştirir", async () => {
    renderPage();
    let menu = await openMenu("surucu@acme.test");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /Devre dışı bırak/ }));
    let dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/surucu@acme.test giriş yapamaz/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Devre dışı bırak" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("PUT", "/identity/users/u1", {
        fullName: "Ad u1",
        roleIds: ["r2"],
        enabled: false,
      }),
    );
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    menu = await openMenu("kapali@acme.test");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /Etkinleştir/ }));
    dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Etkinleştir" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("PUT", "/identity/users/u3", {
        fullName: "Ad u3",
        roleIds: ["r1"],
        enabled: true,
      }),
    );
  });

  it("ilk girişte değiştirecek kullanıcıyı işaretler", async () => {
    rows[1] = { ...rows[1], mustChangePassword: true };
    renderPage();
    const row = (await screen.findByText("surucu@acme.test")).closest("tr")!;
    expect(within(row).getByText("İlk girişte değiştirecek")).toBeTruthy();
  });
  it("düzenlemede kullanıcı kodu ve cep telefonu mevcut değerle gelir, PUT gövdesine yazılır", async () => {
    rows[1] = { ...rows[1], userCode: "SRC01", mobilePhone: "0532 000 00 00" };
    renderPage();
    const row = (await screen.findByText("surucu@acme.test")).closest("tr")!;
    fireEvent.click(within(row).getByRole("button", { name: "Düzenle" }));
    const dialog = await screen.findByRole("dialog");
    const code = within(dialog).getByLabelText("Kullanıcı kodu") as HTMLInputElement;
    expect(code.value).toBe("SRC01");
    fireEvent.change(code, { target: { value: "SRC02" } });
    fireEvent.change(within(dialog).getByLabelText("Cep telefonu"), { target: { value: "" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("PUT", "/identity/users/u1", {
        fullName: "Ad u1",
        roleIds: ["r2"],
        enabled: true,
        userCode: "SRC02",
        mobilePhone: "",
      }),
    );
  });

  it("davette boş kod ve telefon null gider; geçersiz kod isteği engeller", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Kullanıcı davet et" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText("E-posta"), {
      target: { value: "y@acme.test" },
    });
    fireEvent.change(within(dialog).getByLabelText("Ad soyad"), { target: { value: "Yeni Kişi" } });
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Finans" }));
    fireEvent.change(within(dialog).getByLabelText("Kullanıcı kodu"), { target: { value: "a b" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(await within(dialog).findByText(/Harf, rakam/)).toBeTruthy();
    expect(request).not.toHaveBeenCalled();
    fireEvent.change(within(dialog).getByLabelText("Kullanıcı kodu"), { target: { value: "" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(request).toHaveBeenCalledWith("POST", "/identity/users", {
        email: "y@acme.test",
        fullName: "Yeni Kişi",
        roleIds: ["r1"],
        userCode: null,
        mobilePhone: null,
      }),
    );
  });
});
