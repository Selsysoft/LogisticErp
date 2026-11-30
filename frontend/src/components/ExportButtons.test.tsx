// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

const downloads: string[] = [];
let failing = false;

vi.mock("../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string, body?: unknown) => {
      if (failing) throw new Error("sunucu hatası");
      downloads.push(`${path}|${name}${body === undefined ? "" : `|${JSON.stringify(body)}`}`);
    },
  };
});

import "../i18n";
import { ExportButtons, exportQuery } from "./ExportButtons";

afterEach(() => {
  cleanup();
  downloads.length = 0;
  failing = false;
});

function renderButtons(
  params: URLSearchParams | Record<string, string | undefined>,
  rowIds?: string[],
) {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ExportButtons path="/x/export" params={params} fileBase="dosya" rowIds={rowIds} />
    </QueryClientProvider>,
  );
}

describe("exportQuery", () => {
  it("çoklu değeri korur, boş değeri atlar, biçimi ekler", () => {
    const params = new URLSearchParams("kind=A&kind=B&search=%20&durum=");
    expect(exportQuery(params, "XLSX")).toBe("kind=A&kind=B&format=XLSX");
    expect(exportQuery({ a: "1", b: undefined, c: "" }, "PDF")).toBe("a=1&format=PDF");
  });
});

describe("ExportButtons", () => {
  it("Excel ve PDF düğmeleri süzgeçli adresi ve dosya adını indirir", async () => {
    renderButtons(new URLSearchParams("vehicleId=v1&vehicleId=v2"));
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(1));
    expect(downloads[0]).toBe("/x/export?vehicleId=v1&vehicleId=v2&format=XLSX|dosya.xlsx");
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(2));
    expect(downloads[1]).toBe("/x/export?vehicleId=v1&vehicleId=v2&format=PDF|dosya.pdf");
  });

  it("ekran satırları verilirse kimlikler gövdede gider", async () => {
    renderButtons({ search: "34" }, ["v1", "v3"]);
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    await vi.waitFor(() => expect(downloads).toHaveLength(1));
    expect(downloads[0]).toBe('/x/export?search=34&format=XLSX|dosya.xlsx|{"ids":["v1","v3"]}');
  });

  it("indirme hatasında hata durumu gösterilir", async () => {
    failing = true;
    renderButtons({});
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
  });
});
