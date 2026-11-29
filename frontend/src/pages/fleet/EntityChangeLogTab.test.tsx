// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

const paths: string[] = [];
let rows: unknown[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      paths.push(path);
      return rows;
    },
  };
});

import "../../i18n";
import { EntityChangeLogTab } from "./EntityChangeLogTab";

const entry = (id: string, field: string, extra: Record<string, unknown> = {}) => ({
  id,
  field,
  oldValue: "A",
  newValue: "B",
  valueHidden: false,
  createdBy: "Ayşe Yılmaz",
  createdAt: "2026-11-20T10:30:00Z",
  ...extra,
});

function renderTab(subject: "vehicle" | "driver" | "tariff") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <EntityChangeLogTab subject={subject} id="k1" />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  paths.length = 0;
  rows = [];
});
afterEach(cleanup);

describe("Günlük sekmesi (P9-F2)", { timeout: 30_000 }, () => {
  it("alan, eski, yeni, kim ve ne zaman sütunlarıyla listeler; araç ucunu çağırır", async () => {
    rows = [entry("1", "plate", { oldValue: "34AB001", newValue: "34AB002" })];
    renderTab("vehicle");
    expect(await screen.findByText("34AB001")).toBeTruthy();
    expect(screen.getByText("34AB002")).toBeTruthy();
    expect(screen.getByText("Plaka")).toBeTruthy();
    expect(screen.getByText("Ayşe Yılmaz")).toBeTruthy();
    for (const name of ["Alan", "Eski", "Yeni", "Kim", "Ne zaman"]) {
      expect(screen.getByRole("columnheader", { name })).toBeTruthy();
    }
    expect(paths).toEqual(["/fleet/vehicles/k1/change-log"]);
  });

  it("kişisel alanda değer yerine 'değişti' görünür (sürücü ucu)", async () => {
    rows = [
      entry("1", "nationalId", { oldValue: null, newValue: null, valueHidden: true }),
      entry("2", "licenseClass"),
    ];
    renderTab("driver");
    expect(await screen.findByText("T.C. kimlik no")).toBeTruthy();
    expect(screen.getByText("değişti")).toBeTruthy();
    expect(screen.getByText("Ehliyet sınıfı")).toBeTruthy();
    expect(paths).toEqual(["/fleet/drivers/k1/change-log"]);
  });

  it("tarife ucunu çağırır; arama alan adına göre süzer", async () => {
    rows = [entry("1", "extraStopFee"), entry("2", "adrPercent")];
    renderTab("tariff");
    expect(await screen.findByText("Ek durak ücreti")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Günlükte ara"), { target: { value: "adr" } });
    expect(screen.queryByText("Ek durak ücreti")).toBeNull();
    expect(screen.getByText("ADR %")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Günlükte ara"), { target: { value: "yokyok" } });
    expect(screen.getByText("Aramaya uyan kayıt yok.")).toBeTruthy();
    expect(paths).toEqual(["/crm/tariffs/k1/change-log"]);
  });

  it("günlük boşsa boş durum gösterilir", async () => {
    renderTab("vehicle");
    expect(await screen.findByText("Henüz değişiklik yok.")).toBeTruthy();
    expect(screen.queryByLabelText("Günlükte ara")).toBeNull();
  });
});
