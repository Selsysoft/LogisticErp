// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
// Zil sayacı (Paket 15) için uyarı özeti ucu; kabuk testleri başka ağ isteği yapmaz.
vi.mock("../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/client")>()),
  apiGet: async () => ({ overdue: 0, critical: 0, missing: 0, upcoming: 0, badgeCount: 0 }),
}));

import "../i18n";
import { Me, useAuthStore } from "../auth/authStore";
import { TOKENS } from "../theme";
import { AppShell, RAIL_STORAGE_KEY } from "./AppShell";

const me: Me = {
  id: "u1",
  email: "a@b.test",
  fullName: "Ayşe Yılmaz",
  tenant: "acme",
  permissions: ["FINANCE_VIEW", "FLEET_VIEW", "USER_VIEW"],
  roles: [],
  landingPath: "/",
  twoFactorEnabled: false,
};

/** Emotion'ın ürettiği `@media print` kuralları (seçici → bildirimler). */
function printRules(): Array<{ selector: string; style: CSSStyleDeclaration }> {
  const rules: Array<{ selector: string; style: CSSStyleDeclaration }> = [];
  for (const sheet of Array.from(document.styleSheets)) {
    for (const rule of Array.from(sheet.cssRules)) {
      if (rule instanceof CSSMediaRule && rule.media.mediaText.includes("print")) {
        for (const inner of Array.from(rule.cssRules)) {
          if (inner instanceof CSSStyleRule) {
            rules.push({ selector: inner.selectorText, style: inner.style });
          }
        }
      }
    }
  }
  return rules;
}

/** Öğenin kendi sınıfına bağlı yazdırma kuralındaki bildirim (yoksa ""). */
function printValue(element: Element, property: string): string {
  const classes = Array.from(element.classList).map((name) => `.${name}`);
  const rule = printRules().find(
    (candidate) =>
      classes.includes(candidate.selector) && candidate.style.getPropertyValue(property),
  );
  return rule?.style.getPropertyValue(property) ?? "";
}

/** Belgedeki bütün Emotion stil metni (boşluksuz). */
function styleText(): string {
  return Array.from(document.querySelectorAll("style"))
    .map((style) => style.textContent ?? "")
    .join("")
    .replace(/\s+/g, "");
}

function emotionClass(element: Element): string {
  return Array.from(element.classList).find((name) => name.startsWith("css-")) ?? "";
}

function renderShell(path = "/dashboard") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route element={<AppShell />}>
            <Route path="/dashboard" element={<div>pano içeriği</div>} />
            <Route path="/fleet" element={<div>filo içeriği</div>} />
            <Route path="*" element={<div>diğer içerik</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

function stubMatchMedia(matches: boolean) {
  vi.stubGlobal(
    "matchMedia",
    (query: string) =>
      ({
        matches,
        media: query,
        onchange: null,
        addListener: () => undefined,
        removeListener: () => undefined,
        addEventListener: () => undefined,
        removeEventListener: () => undefined,
        dispatchEvent: () => false,
      }) as MediaQueryList,
  );
}

beforeEach(() => {
  // Geniş ekran: kalıcı Drawer çizilir (useMediaQuery → matchMedia).
  stubMatchMedia(true);
  window.localStorage.clear();
  useAuthStore.setState({ status: "authenticated", me });
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("AppShell yazdırma (12.8 §5.3, OK-12.8-14)", () => {
  it("AppBar, kalıcı Drawer ve main içindeki üst boşluk yazdırmada gizlenir; main dolgusuz", () => {
    renderShell();
    expect(screen.getByText("pano içeriği")).toBeTruthy();

    const appBar = document.querySelector("header.MuiAppBar-root") as HTMLElement;
    expect(appBar).not.toBeNull();
    expect(printValue(appBar, "display")).toBe("none");

    const drawer = document.querySelector(".MuiDrawer-docked") as HTMLElement;
    expect(drawer).not.toBeNull();
    expect(printValue(drawer, "display")).toBe("none");

    const main = screen.getByRole("main");
    const spacer = main.firstElementChild as HTMLElement;
    expect(printValue(spacer, "display")).toBe("none");
    expect(printValue(main, "padding")).toMatch(/^0(px)?$/);
    // İçerik dolgusu her genişlikte 16 px (DA-T T2, eskiden md'de 24 px); yazdırma dolgusu sonra gelir.
    const mainClass = emotionClass(main);
    const order = styleText();
    const screenAt = order.indexOf(`.${mainClass}{`);
    const printAt = order.indexOf(`@mediaprint{.${mainClass}{padding:0px;}}`);
    expect(getComputedStyle(main).padding).toBe(`${TOKENS.content.padding}px`);
    expect(order).not.toContain(`@media(min-width:900px){.${mainClass}{padding:24px;}}`);
    expect(screenAt).toBeGreaterThanOrEqual(0);
    expect(printAt).toBeGreaterThan(screenAt);

    const outer = main.parentElement as HTMLElement;
    expect(printValue(outer, "display")).toBe("block");
  });

  it("ekranda (print dışı) kabuk görünür kalır: içerik bölgesi ve menü çizilir", () => {
    renderShell();
    expect(screen.getByRole("banner")).toBeTruthy();
    expect(screen.getAllByRole("navigation").length).toBeGreaterThan(0);
    expect(screen.getAllByRole("link", { name: /Finans/ }).length).toBeGreaterThan(0);
  });
});

describe("AppShell kabuk (DA-T T2)", () => {
  it("üst çubuk 56 px; logo kutusu menü genişliğinde ve koyu mavi", () => {
    renderShell();
    const bar = screen.getByTestId("app-top-bar");
    expect(getComputedStyle(bar).height).toBe(`${TOKENS.topBar.height}px`);
    const logoBox = screen.getByTestId("app-logo-box");
    expect(getComputedStyle(logoBox).width).toBe(`${TOKENS.sideMenu.width}px`);
    expect(getComputedStyle(logoBox).backgroundColor).toBe("rgb(0, 98, 204)");
  });

  it("İçeriğe atla bağlantısı header'dan önce; tek main#icerik", () => {
    renderShell();
    const skip = screen.getByRole("link", { name: "İçeriğe atla" });
    expect(skip.getAttribute("href")).toBe("#icerik");
    const header = screen.getByRole("banner");
    expect(skip.compareDocumentPosition(header) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getAllByRole("main")).toHaveLength(1);
    expect(screen.getByRole("main").id).toBe("icerik");
  });

  it("menü gruplu: bölüm başlıkları, menü adı ve etkin bağlantıda aria-current", () => {
    renderShell("/fleet");
    const nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(within(nav).getByText("Genel")).toBeTruthy();
    expect(within(nav).getByText("Mali işler")).toBeTruthy();
    expect(within(nav).getByText("Lojistik")).toBeTruthy();
    expect(within(nav).getByText("Yönetim")).toBeTruthy();
    // Görünür öğesi olmayan grubun başlığı da çizilmez.
    expect(within(nav).queryByText("Analiz ve entegrasyon")).toBeNull();

    const fleet = within(nav).getByRole("link", { name: "Filo" });
    expect(fleet.getAttribute("aria-current")).toBe("page");
    expect(fleet.getAttribute("href")).toBe("/fleet");
    expect(
      within(nav).getByRole("link", { name: "Ana Sayfa" }).getAttribute("aria-current"),
    ).toBeNull();
    // Bağlantı metinleri ve hedefleri değişmez (e2e seçicileri).
    expect(within(nav).getByRole("link", { name: "ZTO Finans" }).getAttribute("href")).toBe(
      "/zto-finans",
    );
    expect(within(nav).getByRole("link", { name: "Kullanıcılar" }).getAttribute("href")).toBe(
      "/users",
    );
  });

  it("ikon rayına daralır: tercih saklanır, ray öğelerinde erişilebilir ad", () => {
    renderShell();
    const toggle = screen.getByRole("button", { name: "Menüyü küçült" });
    expect(toggle.getAttribute("aria-expanded")).toBe("true");
    expect(toggle.getAttribute("aria-controls")).toBe("ana-menu");
    fireEvent.click(toggle);

    const expand = screen.getByRole("button", { name: "Menüyü genişlet" });
    expect(expand.getAttribute("aria-expanded")).toBe("false");
    expect(window.localStorage.getItem(RAIL_STORAGE_KEY)).toBe("1");

    const nav = screen.getByRole("navigation", { name: "Ana menü" });
    const finance = within(nav).getByRole("link", { name: "Finans" });
    expect(finance.getAttribute("aria-label")).toBe("Finans");
    // Görünür metin yok; ikon ekran okuyucudan gizli.
    expect(finance.textContent).toBe("");
    expect(finance.querySelector("svg")?.getAttribute("aria-hidden")).toBe("true");
    expect(getComputedStyle(screen.getByTestId("app-logo-box")).width).toBe(
      `${TOKENS.sideMenu.railWidth}px`,
    );

    // Yeniden açılışta tercih okunur.
    cleanup();
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Menüyü genişlet" }));
    expect(window.localStorage.getItem(RAIL_STORAGE_KEY)).toBe("0");
    expect(
      within(screen.getByRole("navigation", { name: "Ana menü" })).getByText("Ana Sayfa"),
    ).toBeTruthy();
  });

  it("yerel depo erişilemezse kabuk geniş menüyle çalışır", () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new Error("engelli");
    });
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new Error("engelli");
    });
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Menüyü küçült" }));
    expect(screen.getByRole("button", { name: "Menüyü genişlet" })).toBeTruthy();
  });

  it("kullanıcı menüsü: Hesabım, sürüm bilgisi ve Çıkış", () => {
    const logout = vi.fn(() => Promise.resolve());
    useAuthStore.setState({ logout });
    renderShell();
    const button = screen.getByRole("button", { name: "Ayşe Yılmaz" });
    expect(button.getAttribute("aria-haspopup")).toBe("true");
    fireEvent.click(button);
    const menu = screen.getByRole("menu");
    expect(within(menu).getByRole("menuitem", { name: "Hesabım" }).getAttribute("href")).toBe(
      "/account",
    );
    expect(within(menu).getByText(/^Sürüm /)).toBeTruthy();
    fireEvent.click(within(menu).getByRole("menuitem", { name: "Çıkış" }));
    expect(logout).toHaveBeenCalledTimes(1);
  });

  it("Lojistik: Operasyon · Araçlar · Sürücüler · Sefer Hesabı · Şoför Masası · Filo sırası; /driver ofis menüsünde yok (P4b-F0, K12b)", () => {
    useAuthStore.setState({
      me: {
        ...me,
        permissions: [...me.permissions, "SHIPMENT_VIEW", "CRM_VIEW", "DRIVER_APP"],
      },
    });
    renderShell("/fleet/drivers");
    const nav = screen.getByRole("navigation", { name: "Ana menü" });
    const logistics = within(nav).getByText("Lojistik").closest("ul") as HTMLElement;
    expect(
      within(logistics)
        .getAllByRole("link")
        .map((link) => [link.textContent, link.getAttribute("href")]),
    ).toEqual([
      ["Operasyon", "/operations"],
      ["Araçlar", "/fleet/vehicles"],
      ["Sürücüler", "/fleet/drivers"],
      ["Sefer Hesabı", "/fleet/tours"],
      ["Şoför Masası", "/driver-desk"],
      ["Filo", "/fleet"],
      ["Satış/CRM", "/crm"],
    ]);
    // En uzun eşleşme: /fleet/drivers'ta yalnız "Sürücüler" seçili, "Filo" değil.
    const current = within(nav)
      .getAllByRole("link")
      .filter((link) => link.getAttribute("aria-current") === "page");
    expect(current.map((link) => link.textContent)).toEqual(["Sürücüler"]);
    expect(within(nav).queryByRole("link", { name: /Sürücü uygulaması/ })).toBeNull();
    expect(within(nav).queryByRole("link", { name: "Sürücü" })).toBeNull();
  });

  it("/fleet ve alt sayfası /fleet/expenses'te Filo seçili; /fleet/vehicles/x'te Araçlar", () => {
    renderShell("/fleet");
    let nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(within(nav).getByRole("link", { name: "Filo" }).getAttribute("aria-current")).toBe(
      "page",
    );
    cleanup();
    renderShell("/fleet/expenses");
    nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(within(nav).getByRole("link", { name: "Filo" }).getAttribute("aria-current")).toBe(
      "page",
    );
    cleanup();
    renderShell("/fleet/vehicles/v1");
    nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(within(nav).getByRole("link", { name: "Araçlar" }).getAttribute("aria-current")).toBe(
      "page",
    );
    expect(within(nav).getByRole("link", { name: "Filo" }).getAttribute("aria-current")).toBeNull();
    cleanup();
    // K12b: tur kartı alt sayfası da "Sefer Hesabı" kısayolunu seçer.
    renderShell("/fleet/tours/t1");
    nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(
      within(nav).getByRole("link", { name: "Sefer Hesabı" }).getAttribute("aria-current"),
    ).toBe("page");
    expect(within(nav).getByRole("link", { name: "Filo" }).getAttribute("aria-current")).toBeNull();
  });

  it("Maaş tanımı / Maaş hesapla / Harcırah tarifesi yalnız PAYROLL_VIEW ile (P8)", () => {
    const labels = ["Maaş tanımı", "Maaş hesapla", "Harcırah tarifesi"];
    renderShell();
    for (const name of labels) expect(screen.queryByRole("link", { name })).toBeNull();
    cleanup();
    useAuthStore.setState({ me: { ...me, permissions: [...me.permissions, "PAYROLL_VIEW"] } });
    renderShell();
    for (const name of labels) expect(screen.getByRole("link", { name })).toBeTruthy();
  });

  it("kullanıcı menüsünde Sürücü uygulaması yalnız DRIVER_APP izniyle", () => {
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Ayşe Yılmaz" }));
    expect(
      within(screen.getByRole("menu")).queryByRole("menuitem", { name: "Sürücü uygulaması" }),
    ).toBeNull();
    cleanup();
    useAuthStore.setState({ me: { ...me, permissions: [...me.permissions, "DRIVER_APP"] } });
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Ayşe Yılmaz" }));
    expect(
      within(screen.getByRole("menu"))
        .getByRole("menuitem", { name: "Sürücü uygulaması" })
        .getAttribute("href"),
    ).toBe("/driver");
  });

  it("kullanıcı menüsünde Sürücü hesabım yalnız bağlı sürücü + DRIVER_APP ile (P4b-F3b)", () => {
    const driverSelfItem = () =>
      within(screen.getByRole("menu")).queryByRole("menuitem", { name: "Sürücü hesabım" });
    useAuthStore.setState({ me: { ...me, permissions: [...me.permissions, "DRIVER_APP"] } });
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Ayşe Yılmaz" }));
    expect(driverSelfItem()).toBeNull();
    cleanup();
    useAuthStore.setState({ me: { ...me, linkedDriverId: "d1" } });
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Ayşe Yılmaz" }));
    expect(driverSelfItem()).toBeNull();
    cleanup();
    useAuthStore.setState({
      me: { ...me, linkedDriverId: "d1", permissions: [...me.permissions, "DRIVER_APP"] },
    });
    renderShell();
    fireEvent.click(screen.getByRole("button", { name: "Ayşe Yılmaz" }));
    expect(driverSelfItem()?.getAttribute("href")).toBe("/hesabim");
  });

  it("raydaki gizli bölüm başlığı 1 px (sayfayı taşırmaz)", () => {
    window.localStorage.setItem(RAIL_STORAGE_KEY, "1");
    renderShell();
    const heading = document.getElementById("ana-menu-general") as HTMLElement;
    expect(getComputedStyle(heading).width).toBe("1px");
    expect(getComputedStyle(heading).position).toBe("absolute");
  });

  it("dar ekranda Menü düğmesi geçici çekmeceyi açar; ray düğmesi yok", () => {
    stubMatchMedia(false);
    renderShell();
    expect(screen.queryByRole("button", { name: "Menüyü küçült" })).toBeNull();
    expect(screen.queryByRole("navigation", { name: "Ana menü" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Menü" }));
    const nav = screen.getByRole("navigation", { name: "Ana menü" });
    expect(within(nav).getByRole("link", { name: "Finans" })).toBeTruthy();
    expect(within(nav).getByText("Mali işler")).toBeTruthy();
  });
});

describe("AppShell uyarı zili (Paket 15)", () => {
  it("FLEET_VIEW izni olan kullanıcıda zil görünür, izni olmayanda görünmez", async () => {
    renderShell();
    expect(
      await screen.findByRole("button", { name: "Gecikmiş ya da kritik uyarı yok" }),
    ).toBeTruthy();
    cleanup();
    useAuthStore.setState({ status: "authenticated", me: { ...me, permissions: ["USER_VIEW"] } });
    renderShell();
    expect(screen.queryByRole("button", { name: /uyarı/ })).toBeNull();
  });
});
