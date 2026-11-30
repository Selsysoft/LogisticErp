// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const exported: Array<{ headers: string[]; rows: unknown[][]; title?: string }> = [];
vi.mock("../../zto/export/excel", () => ({
  exportExcel: async (options: { headers: string[]; rows: unknown[][]; title?: string }) => {
    exported.push(options);
  },
}));

import "../../i18n";
import { GridColumn, GridTable } from "./GridTable";
import { loadGridPrefs, resolveColumnOrder } from "./gridPrefs";

type Row = { id: string; plate: string; driver: string; km: number };
const ROWS: Row[] = [
  { id: "1", plate: "34 ABC 1", driver: "Ali", km: 100 },
  { id: "2", plate: "06 XYZ 2", driver: "Veli", km: 250 },
  { id: "3", plate: "35 QQ 3", driver: "Ayşe", km: 50 },
];
const COLUMNS: GridColumn<Row>[] = [
  { id: "plate", header: "Plaka", text: (row) => row.plate },
  { id: "driver", header: "Sürücü", text: (row) => row.driver },
  {
    id: "km",
    header: "Km",
    align: "right",
    text: (row) => String(row.km),
    exportValue: (row) => row.km,
    total: (rows) => String(rows.reduce((sum, row) => sum + row.km, 0)),
  },
];

function renderGrid(storageKey = "test-grid") {
  return render(
    <>
      <h2 id="baslik">Araçlar</h2>
      <GridTable
        labelledBy="baslik"
        columns={COLUMNS}
        rows={ROWS}
        rowKey={(row) => row.id}
        storageKey={storageKey}
        totalsLabel={(count) => `Toplam (${count})`}
        exportTitle="Araç raporu"
      />
    </>,
  );
}

function closeDialog(name: string) {
  fireEvent.keyDown(screen.getByRole("dialog", { name }), { key: "Escape" });
}
function closeFilter(name: string) {
  fireEvent.keyDown(screen.getByRole("textbox", { name }), { key: "Escape" });
}

beforeEach(() => {
  exported.length = 0;
  window.localStorage.clear();
});
afterEach(cleanup);

describe("GridTable (P11-F1)", () => {
  it("toplam satırı görünen satırların toplamını ve sayısını yazar", () => {
    renderGrid();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (3)")).toBeTruthy();
    expect(totals.getByText("400")).toBeTruthy();
    expect(screen.getByRole("region", { name: "Araçlar" })).toBeTruthy();
  });

  it("sütun gizleme localStorage'da kalıcıdır", async () => {
    const first = renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Sütunlar" }));
    fireEvent.click(await screen.findByRole("checkbox", { name: "Sürücü" }));
    expect(screen.queryByRole("columnheader", { name: "Sürücü" })).toBeNull();
    first.unmount();
    renderGrid();
    expect(screen.queryByRole("columnheader", { name: "Sürücü" })).toBeNull();
    expect(screen.getByRole("columnheader", { name: "Plaka" })).toBeTruthy();
    expect(loadGridPrefs("test-grid")?.hidden).toEqual(["driver"]);
  });

  it("sütun sırası değişir ve kalıcıdır; varsayılana dönülür", async () => {
    const first = renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Sütunlar" }));
    fireEvent.click(await screen.findByRole("button", { name: "Km öne taşı" }));
    closeDialog("Sütunlar");
    const headers = () => screen.getAllByRole("columnheader").map((cell) => cell.textContent);
    expect(headers()[1]).toContain("Km");
    first.unmount();
    renderGrid();
    expect(headers()[1]).toContain("Km");
    fireEvent.click(screen.getByRole("button", { name: "Sütunlar" }));
    fireEvent.click(await screen.findByRole("button", { name: "Varsayılana dön" }));
    closeDialog("Sütunlar");
    expect(headers()[1]).toContain("Sürücü");
  });

  it("son görünen sütun gizlenemez", async () => {
    renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Sütunlar" }));
    fireEvent.click(await screen.findByRole("checkbox", { name: "Plaka" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Sürücü" }));
    expect((screen.getByRole("checkbox", { name: "Km" }) as HTMLInputElement).disabled).toBe(true);
  });

  it("sütun başlığı süzgeci satırları ve toplamı süzer", async () => {
    renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Sürücü süzgeci" }));
    fireEvent.change(await screen.findByRole("textbox", { name: "Sürücü içerir" }), {
      target: { value: "ay" },
    });
    closeFilter("Sürücü içerir");
    expect(screen.getByText("35 QQ 3")).toBeTruthy();
    expect(screen.queryByText("34 ABC 1")).toBeNull();
    const totals = within(screen.getByTestId("report-totals"));
    expect(totals.getByText("Toplam (1)")).toBeTruthy();
    expect(totals.getByText("50")).toBeTruthy();
    expect(
      screen.getByRole("button", { name: "Sürücü süzgeci" }).getAttribute("aria-pressed"),
    ).toBe("true");
  });

  it("eşleşme yoksa boş durum ve süzgeci temizle", async () => {
    renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Plaka süzgeci" }));
    fireEvent.change(await screen.findByRole("textbox", { name: "Plaka içerir" }), {
      target: { value: "yok" },
    });
    closeFilter("Plaka içerir");
    expect(screen.getByText("Sütun süzgeciyle eşleşen satır yok.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Sütun süzgeçlerini temizle" }));
    expect(screen.getByText("34 ABC 1")).toBeTruthy();
  });

  it("Excel aktarımı yalnız görünen sütunları ve süzülmüş satırları alır", async () => {
    renderGrid();
    fireEvent.click(screen.getByRole("button", { name: "Sütunlar" }));
    fireEvent.click(await screen.findByRole("checkbox", { name: "Sürücü" }));
    closeDialog("Sütunlar");
    fireEvent.click(screen.getByRole("button", { name: "Plaka süzgeci" }));
    fireEvent.change(await screen.findByRole("textbox", { name: "Plaka içerir" }), {
      target: { value: "34" },
    });
    closeFilter("Plaka içerir");
    fireEvent.click(screen.getByRole("button", { name: "Görünenleri Excel'e aktar" }));
    await vi.waitFor(() => expect(exported).toHaveLength(1));
    expect(exported[0].headers).toEqual(["Plaka", "Km"]);
    expect(exported[0].rows).toEqual([["34 ABC 1", 100]]);
    expect(exported[0].title).toBe("Araç raporu");
  });
});

describe("gridPrefs", () => {
  it("bozuk ya da okunamayan kayıt yok sayılır", () => {
    window.localStorage.setItem("grid:bozuk", "{x");
    expect(loadGridPrefs("bozuk")).toBeNull();
    const spy = vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new Error("kapalı");
    });
    expect(loadGridPrefs("bozuk")).toBeNull();
    spy.mockRestore();
  });

  it("yeni sütun sona eklenir, bilinmeyen atılır", () => {
    expect(resolveColumnOrder(["a", "b", "c"], ["c", "x", "a"])).toEqual(["c", "a", "b"]);
    expect(resolveColumnOrder(["a", "b"], undefined)).toEqual(["a", "b"]);
  });
});
