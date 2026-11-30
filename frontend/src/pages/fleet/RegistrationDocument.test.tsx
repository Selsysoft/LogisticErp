// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path === "/fleet/VEHICLE/v1/documents") {
        return [
          { id: "d1", docType: "REGISTRATION", number: "R-1", issuedOn: null, expiresOn: null },
        ];
      }
      if (path === "/fleet/settings") {
        return { requiredVehicleDocuments: ["REGISTRATION", "INSPECTION"] };
      }
      return [];
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "d2" };
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { DocumentsSection } from "./ResourceSections";

beforeEach(() => {
  calls.length = 0;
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

describe("Ruhsat (P4-UI2a, karar 43)", { timeout: 30_000 }, () => {
  it("süresiz ruhsat 'Süresiz' görünür; bitiş tarihi boş bırakılarak kaydedilir", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <DocumentsSection subject="VEHICLE" id="v1" />
      </QueryClientProvider>,
    );
    expect((await screen.findAllByText("Süresiz")).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "Belge ekle" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /^Belge/ }));
    fireEvent.click(await screen.findByRole("option", { name: "Ruhsat" }));
    expect(within(dialog).getByText(/Ruhsatta isteğe bağlı/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/fleet/VEHICLE/v1/documents",
        body: { docType: "REGISTRATION", number: null, issuedOn: null, expiresOn: null },
      }),
    );
  });

  it("zorunlu olup belgesi olmayan türü uyarıyla işaretler", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <DocumentsSection subject="VEHICLE" id="v1" />
      </QueryClientProvider>,
    );
    expect(await screen.findByText("Eksik zorunlu belge: Muayene")).toBeTruthy();
  });
});
