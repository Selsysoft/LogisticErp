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
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// Paralel koşuda ilk çizim 1 sn varsayılanını aşabilir.
configure({ asyncUtilTimeout: 5000 });

const calls: string[] = [];
let groups: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return groups;
    },
  };
});

import "../../i18n";
import { cardPath, CompletenessReportPage } from "./CompletenessReportPage";

const GROUPS = [
  {
    subject: "SHIPMENT",
    total: 1,
    truncated: false,
    rows: [{ id: "s1", name: "SF-1", missing: [{ code: "POD_MISSING", severity: "WARNING" }] }],
  },
  {
    subject: "VEHICLE",
    total: 250,
    truncated: true,
    rows: [
      {
        id: "v1",
        name: "34ABC01",
        missing: [
          { code: "ODOMETER_MISSING", severity: "WARNING" },
          { code: "VEHICLE_DOCUMENT_MISSING", severity: "CRITICAL" },
        ],
      },
    ],
  },
  { subject: "DRIVER", total: 0, truncated: false, rows: [] },
];

function Location() {
  return <div data-testid="adres">{decodeURIComponent(useLocation().search)}</div>;
}

function renderPage(url = "/reports/completeness") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <CompletenessReportPage />
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  groups = GROUPS;
});
afterEach(cleanup);

describe("CompletenessReportPage (P5-F4)", { timeout: 30_000 }, () => {
  it("varlık türüne göre gruplar; boş grup gizli; satırdan karta bağlantı", async () => {
    renderPage();
    expect(await screen.findByRole("heading", { name: "Seferler" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Araçlar" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Sürücüler" })).toBeNull();
    expect(screen.getByText("250 kayıt")).toBeTruthy();
    expect(screen.getByRole("status").textContent).toContain("İlk kayıtlar gösteriliyor");
    expect(screen.getByRole("link", { name: "SF-1: Kartı aç" }).getAttribute("href")).toBe(
      "/operations/shipments/s1",
    );
    expect(screen.getByRole("link", { name: "34ABC01: Kartı aç" }).getAttribute("href")).toBe(
      "/fleet/vehicles?arac=v1",
    );
    // Kritik eksik önce.
    const row = screen.getByRole("link", { name: "34ABC01: Kartı aç" }).closest("tr")!;
    const chips = within(row).getAllByText(/\((Kritik|Uyarı)\)/);
    expect(chips[0].textContent).toBe("Zorunlu belge eksik ya da süresi dolmuş (Kritik)");
    expect(calls).toEqual(["/reports/completeness"]);
  });

  it("arama ve süzgeç adrese yazılır, sorguya gider; Temizle sıfırlar", async () => {
    renderPage();
    await screen.findByRole("heading", { name: "Seferler" });
    fireEvent.change(screen.getByRole("textbox", { name: /Ara/ }), { target: { value: "SF" } });
    await waitFor(() => expect(calls).toContain("/reports/completeness?search=SF"));
    expect(screen.getByTestId("adres").textContent).toBe("?ara=SF");

    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Varlık türü" }));
    fireEvent.click(screen.getByRole("option", { name: "Araçlar" }));
    fireEvent.keyDown(screen.getByRole("listbox"), { key: "Escape" });
    await waitFor(() => expect(calls).toContain("/reports/completeness?subject=VEHICLE&search=SF"));
    expect(screen.getByTestId("adres").textContent).toContain("tur=VEHICLE");

    fireEvent.click(screen.getByRole("button", { name: "Süzgeci temizle" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toBe(""));
  });

  it("eksik türü seçimi code parametresi olarak gider", async () => {
    renderPage();
    await screen.findByRole("heading", { name: "Seferler" });
    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Eksik türü" }));
    fireEvent.click(screen.getByRole("option", { name: "Km kaydı yok" }));
    await waitFor(() => expect(calls).toContain("/reports/completeness?code=ODOMETER_MISSING"));
  });

  it("eksik yoksa boş durum; süzgeçliyken temizleme düğmesi", async () => {
    groups = [];
    renderPage();
    expect(await screen.findByText("Eksik bilgi bulunamadı.")).toBeTruthy();
    cleanup();
    renderPage("/reports/completeness?ara=zzz");
    expect(await screen.findByText("Süzgece uyan eksik yok.")).toBeTruthy();
    const empty = screen.getByText("Süzgece uyan eksik yok.").parentElement as HTMLElement;
    fireEvent.click(within(empty).getByRole("button", { name: "Süzgeci temizle" }));
    await waitFor(() => expect(screen.getByTestId("adres").textContent).toBe(""));
  });
});

describe("cardPath", () => {
  it("her varlık türü için kart adresi", () => {
    expect(cardPath("DRIVER", "d1")).toBe("/fleet/drivers?surucu=d1");
    expect(cardPath("ACCOUNT", "a1")).toBe("/crm/customers/a1");
    expect(cardPath("EXPENSE", "e1")).toBe("/fleet/expenses");
    expect(cardPath("PERSONNEL", "p1")).toBe("/personnel");
    expect(cardPath("PAYMENT_EVIDENCE", "pe1")).toBe(
      "/zto-finans/odeme-onay?statusFilter=completed",
    );
  });
});
