// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

let invoices: { id: string; status: string }[] = [];
const paths: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      paths.push(path);
      if (path.endsWith("/costs")) return [];
      if (path.endsWith("/profit")) return null;
      if (path.endsWith("/invoices")) return invoices;
      throw new Error(`beklenmeyen ${path}`);
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { CostsSection } from "./FinanceSections";
import type { Shipment } from "./types";

function renderCosts(status: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <CostsSection shipment={{ id: "s1", status } as unknown as Shipment} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  invoices = [];
  paths.length = 0;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});
afterEach(cleanup);

describe("ek gider düğmesi (P9-F2, P9-B5)", { timeout: 30_000 }, () => {
  it("teslim edilmiş faturasız seferde görünür; fatura sorgulanmaz", async () => {
    renderCosts("DELIVERED");
    expect(await screen.findByRole("button", { name: "Gider ekle" })).toBeTruthy();
    expect(paths.some((p) => p.endsWith("/invoices"))).toBe(false);
  });

  it("kapanmış ama geçerli faturası olmayan seferde görünür", async () => {
    invoices = [{ id: "i1", status: "CANCELLED" }];
    renderCosts("CLOSED");
    expect(await screen.findByRole("button", { name: "Gider ekle" })).toBeTruthy();
  });

  it("kapanmış ve geçerli faturalı seferde gizlidir", async () => {
    invoices = [{ id: "i1", status: "ISSUED" }];
    renderCosts("CLOSED");
    await waitFor(() => expect(paths.some((p) => p.endsWith("/invoices"))).toBe(true));
    await screen.findByText("Sefer giderleri");
    expect(screen.queryByRole("button", { name: "Gider ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Araç gideri bağla" })).toBeNull();
  });

  it("faturalanmış ve iptal edilmiş seferde gizlidir", async () => {
    renderCosts("INVOICED");
    await screen.findByText("Sefer giderleri");
    expect(screen.queryByRole("button", { name: "Gider ekle" })).toBeNull();
    cleanup();
    renderCosts("CANCELLED");
    await screen.findByText("Sefer giderleri");
    expect(screen.queryByRole("button", { name: "Gider ekle" })).toBeNull();
  });
});
