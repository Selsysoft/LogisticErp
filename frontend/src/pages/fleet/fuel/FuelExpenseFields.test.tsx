// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { useAuthStore } from "../../../auth/authStore";
import { useCompanyStore } from "../../../auth/companyStore";
import { ExpenseDialog } from "../ExpenseDialog";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/fuel-stations")) {
        return page([
          {
            id: "s1",
            name: "Opet Gebze",
            brand: "Opet",
            city: "Kocaeli",
            accountId: "a1",
            accountName: "Opet A.Ş.",
            active: true,
          },
        ]);
      }
      if (path.startsWith("/organization/branches")) {
        return page([{ id: "b1", name: "Merkez", companyId: "c1", active: true }]);
      }
      if (path === "/fleet/options") return { suppliers: [], funds: [] };
      if (path === "/finance/currencies") return [{ code: "TRY", name: "Türk Lirası" }];
      if (path === "/fleet/vehicles/v1")
        return { id: "v1", plate: "34ABC123", tankCapacityLiters: 100 };
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "e1" };
    },
  };
});

function renderDialog() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ExpenseDialog
          kind="FUEL"
          vehicles={[{ id: "v1", plate: "34ABC123" }]}
          onClose={() => {}}
          onSaved={() => {}}
        />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

async function choose(label: RegExp, option: RegExp) {
  fireEvent.mouseDown(await screen.findByRole("combobox", { name: label }));
  fireEvent.click(await screen.findByRole("option", { name: option }));
}

beforeEach(() => {
  calls.length = 0;
  useCompanyStore.setState({ activeCompanyId: null });
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FLEET_VIEW", "FLEET_EDIT"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});
afterEach(cleanup);

describe("ExpenseDialog yakıt alanları", () => {
  it("istasyon, depo dolmadı ve UTTS ödeme şeklini sunar; kapasite aşımını uyarır", async () => {
    renderDialog();
    expect(await screen.findByRole("combobox", { name: /^İstasyon/ })).toBeTruthy();
    expect(screen.getByRole("checkbox", { name: /Depo dolmadı/ })).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("combobox", { name: /Ödeme şekli|Ödeyen|Kim ödedi/ }));
    expect(await screen.findByRole("option", { name: /UTTS/ })).toBeTruthy();
    fireEvent.keyDown(screen.getByRole("listbox"), { key: "Escape" });

    fireEvent.change(screen.getByLabelText(/^Litre/), { target: { value: "150" } });
    expect(await screen.findByTestId("depo-uyari")).toBeTruthy();
    expect(screen.getByTestId("depo-uyari").textContent).toContain("100");
    fireEvent.change(screen.getByLabelText(/^Litre/), { target: { value: "80" } });
    await waitFor(() => expect(screen.queryByTestId("depo-uyari")).toBeNull());
  });

  it("UTTS + istasyon + kısmi dolum ile gönderir", async () => {
    renderDialog();
    await choose(/^İş yeri|^Şube/, /Merkez/);
    await choose(/Ödeme şekli|Ödeyen|Kim ödedi/, /UTTS/);
    await choose(/^İstasyon/, /Opet Gebze/);
    fireEvent.click(screen.getByRole("checkbox", { name: /Depo dolmadı/ }));
    fireEvent.change(screen.getByLabelText(/^Tutar/), { target: { value: "1000" } });
    fireEvent.change(screen.getByLabelText(/^Litre/), { target: { value: "40" } });
    fireEvent.change(screen.getByLabelText(/Kilometre|Km/), { target: { value: "120000" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => {
      const post = calls.find((c) => c.method === "POST");
      expect(post?.path).toBe("/fleet/vehicles/v1/expenses");
      expect(post?.body).toMatchObject({
        kind: "FUEL",
        paidBy: "UTTS",
        fuelStationId: "s1",
        partialFill: true,
        supplierAccountId: null,
        fundAccountId: null,
        station: null,
      });
    });
  });
});
