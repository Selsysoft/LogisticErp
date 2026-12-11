// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { SalaryDefinitionPage } from "./SalaryDefinitionPage";

vi.setConfig({ testTimeout: 30000 });

const calls: { method: string; path: string; body?: unknown }[] = [];
let rows: unknown[] = [];

const ROW = {
  personnelId: "p1",
  fullName: "Ali Veli",
  position: "Muhasebe",
  companyName: "Alfa AŞ",
  branchName: "Merkez",
  definitionId: "d1",
  officialNet: 20000,
  cashNet: 5000.5,
  currency: "TRY",
  validFrom: "2026-01-01",
  validTo: null,
};
const UNDEFINED_ROW = {
  ...ROW,
  personnelId: "p2",
  fullName: "Zeynep Kaya",
  definitionId: null,
  officialNet: null,
  cashNet: null,
  validFrom: null,
};

vi.mock("../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../api/client")>()),
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    if (path.includes("/facets")) {
      return [
        {
          field: "defined",
          truncated: false,
          values: [
            { value: "true", label: "true", count: 1 },
            { value: "false", label: "false", count: 1 },
          ],
        },
        {
          field: "position",
          truncated: false,
          values: [{ value: "Muhasebe", label: "Muhasebe", count: 2 }],
        },
      ];
    }
    return { content: rows, page: 0, size: 20, totalElements: rows.length, totalPages: 1 };
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return {
      saved: 2,
      rows: [
        { personnelId: "p1", openDebt: 1250.75 },
        { personnelId: "p2", openDebt: 0 },
      ],
    };
  },
}));

function setPermissions(permissions: string[]) {
  useAuthStore.setState({
    me: { id: "u", permissions, companies: [], branches: [] } as never,
  });
}

function renderPage(initial = "/personnel/salary") {
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[initial]}>
        <SalaryDefinitionPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  rows = [ROW, UNDEFINED_ROW];
  setPermissions(["PAYROLL_VIEW", "PAYROLL_MANAGE"]);
});
afterEach(cleanup);

describe("Maaş tanımı ekranı (P8-F1)", () => {
  it("satır içi düzenler ve toplu kaydeder; açık borç notunu gösterir", async () => {
    renderPage();
    const official = (await screen.findByLabelText("Ana ödeme — Ali Veli")) as HTMLInputElement;
    expect((screen.getByLabelText("Ek ödeme — Ali Veli") as HTMLInputElement).value).toBe("5000,5");
    expect(
      (screen.getByRole("button", { name: "Toplu kaydet" }) as HTMLButtonElement).disabled,
    ).toBe(true);

    fireEvent.change(official, { target: { value: "21000,25" } });
    fireEvent.change(screen.getByLabelText("Ana ödeme — Zeynep Kaya"), {
      target: { value: "18000" },
    });
    fireEvent.click(await screen.findByRole("button", { name: "Toplu kaydet (2)" }));

    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/personnel/salary-definitions/bulk");
    const body = post.body as { rows: Record<string, unknown>[] };
    expect(body.rows).toHaveLength(2);
    expect(body.rows[0]).toMatchObject({
      personnelId: "p1",
      officialNet: 21000.25,
      cashNet: 5000.5,
      currency: "TRY",
      validFrom: "2026-01-01",
    });
    expect(body.rows[1]).toMatchObject({ personnelId: "p2", officialNet: 18000, cashNet: 0 });
    expect(await screen.findByText(/Açık borç: 1\.250,75 TRY/)).toBeTruthy();
    expect(screen.queryByText(/Açık borç: 0/)).toBeNull();
  });

  it("sefer ücretli şoförde ücret kendi para biriminde (varsayılan USD) gider", async () => {
    renderPage();
    await screen.findByLabelText("Ana ödeme — Ali Veli");
    fireEvent.click(screen.getByLabelText("Sefer ücretli — Ali Veli"));
    fireEvent.change(screen.getByLabelText("Sefer ücreti — Ali Veli"), {
      target: { value: "3000" },
    });
    expect(screen.getByLabelText("Sefer ücreti para birimi — Ali Veli").textContent).toBe("USD");
    fireEvent.click(await screen.findByRole("button", { name: "Toplu kaydet (1)" }));

    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const body = calls.find((c) => c.method === "POST")!.body as {
      rows: Record<string, unknown>[];
    };
    expect(body.rows[0]).toMatchObject({
      personnelId: "p1",
      officialNet: 20000,
      cashNet: 0,
      currency: "TRY",
      payModel: "TRIP_FEE",
      tripFee: 3000,
      tripFeeCurrency: "USD",
    });
  });

  it("geçersiz tutarı göndermeden uyarır", async () => {
    renderPage();
    fireEvent.change(await screen.findByLabelText("Ana ödeme — Ali Veli"), {
      target: { value: "abc" },
    });
    fireEvent.click(await screen.findByRole("button", { name: "Toplu kaydet (1)" }));
    expect(await screen.findByText(/Ali Veli: tutar geçerli değil/)).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("değişiklik geri alınınca kaydet düğmesi pasifleşir", async () => {
    renderPage();
    const official = await screen.findByLabelText("Ana ödeme — Ali Veli");
    fireEvent.change(official, { target: { value: "1" } });
    await screen.findByRole("button", { name: "Toplu kaydet (1)" });
    fireEvent.change(official, { target: { value: "20000" } });
    expect(
      (await screen.findByRole("button", { name: "Toplu kaydet" })) as HTMLButtonElement,
    ).toHaveProperty("disabled", true);
  });

  it("PAYROLL_MANAGE yoksa salt okunur", async () => {
    setPermissions(["PAYROLL_VIEW"]);
    renderPage();
    expect(await screen.findByText("20.000,00 TRY")).toBeTruthy();
    expect(screen.queryByLabelText("Ana ödeme — Ali Veli")).toBeNull();
    expect(screen.queryByRole("button", { name: /Toplu kaydet/ })).toBeNull();
    expect(screen.getByText(/salt okunurdur/)).toBeTruthy();
    expect(screen.getByText("Tanımsız")).toBeTruthy();
  });

  it("süzgeç seçimi liste ucuna parametre olarak gider", async () => {
    renderPage();
    await screen.findByLabelText("Ana ödeme — Ali Veli");
    fireEvent.click(await screen.findByRole("button", { name: /Tanımı olan/ }));
    await waitFor(() =>
      expect(
        calls.some(
          (c) =>
            c.path.startsWith("/personnel/salary-definitions?") && c.path.includes("defined=true"),
        ),
      ).toBe(true),
    );
  });

  it("boş listede ekleme yolu gösterir", async () => {
    rows = [];
    renderPage();
    expect(await screen.findByText("Henüz maaş tanımı yok.")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Personel kartlarına git" })).toBeTruthy();
  });
});
