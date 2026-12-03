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
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { RequiredDocumentsSection } from "./RequiredDocumentsSection";
import { FleetSettings } from "./types";

const SETTINGS: FleetSettings = {
  blockOnExpired: true,
  documentPolicy: "BLOCK",
  requiredVehicleDocuments: ["INSPECTION", "TRAFFIC_INSURANCE"],
  requiredDriverDocuments: ["LICENSE", "SRC", "PSYCHOTECHNIC"],
  personnelDocumentsRequired: false,
  reminderDays: 30,
  reminderEmail: true,
  requiredTrailerDocuments: ["INSPECTION", "KASKO", "CMR_INSURANCE"],
  criticalDays: 7,
  fuelAllocationToTrips: false,
  fixedCostAllocation: "TOUR_MONTHLY",
  restGapDays: 5,
};

function renderSection(canEdit = true, onSaved = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <RequiredDocumentsSection settings={SETTINGS} canEdit={canEdit} onSaved={onSaved} />
    </QueryClientProvider>,
  );
  return onSaved;
}

beforeEach(() => {
  calls.length = 0;
});

afterEach(cleanup);

describe("Zorunlu belgeler (DA-1 1.7)", { timeout: 30_000 }, () => {
  it("politika ve kümeler metinle gösterilir; yetkisizde düzenle yok", () => {
    renderSection(false);
    expect(screen.getByRole("heading", { name: "Zorunlu belgeler" })).toBeTruthy();
    expect(screen.getByText(/Atamayı engelle/)).toBeTruthy();
    expect(screen.getAllByText("Muayene")).toHaveLength(2);
    expect(screen.getByText("Psikoteknik")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Zorunlu belgeler Düzenle" })).toBeNull();
  });

  it("K belgesi eklenip uyarı politikası seçilince ayar ucu çağrılır", async () => {
    const onSaved = renderSection();
    fireEvent.click(screen.getByRole("button", { name: "Zorunlu belgeler Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Zorunlu belgeler" });
    fireEvent.click(within(dialog).getByRole("radio", { name: "Uyararak ata" }));
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "K belgesi" }));
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "SRC" }));
    fireEvent.click(
      within(dialog).getByRole("checkbox", {
        name: "Zorunlu personel belge tiplerini de sürücü atamasında ara",
      }),
    );
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(calls).toEqual([
      {
        method: "PUT",
        path: "/fleet/settings",
        body: {
          documentPolicy: "WARN",
          requiredVehicleDocuments: ["INSPECTION", "TRAFFIC_INSURANCE", "K_CERTIFICATE"],
          requiredDriverDocuments: ["LICENSE", "PSYCHOTECHNIC"],
          requiredTrailerDocuments: ["INSPECTION", "KASKO", "CMR_INSURANCE"],
          criticalDays: 7,
          personnelDocumentsRequired: true,
          reminderDays: 30,
        },
      },
    ]);
  });

  it("ruhsat (P4-UI2a) yalnız araç kümesinde seçilebilir ve kümenin sonuna eklenir", async () => {
    const onSaved = renderSection();
    fireEvent.click(screen.getByRole("button", { name: "Zorunlu belgeler Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Zorunlu belgeler" });
    expect(within(dialog).getAllByRole("checkbox", { name: "Ruhsat" })).toHaveLength(1);
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Ruhsat" }));
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(calls[0].body).toMatchObject({
      requiredVehicleDocuments: ["INSPECTION", "TRAFFIC_INSURANCE", "REGISTRATION"],
      requiredDriverDocuments: ["LICENSE", "SRC", "PSYCHOTECHNIC"],
    });
  });

  it("dorse kümesi ve kritik eşik ayrı düzenlenir (Paket 15 K3)", async () => {
    const onSaved = renderSection();
    expect(screen.getByText("Dorse belgeleri:")).toBeTruthy();
    expect(screen.getByText("Kritik eşik: 7 gün")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Zorunlu belgeler Düzenle" }));
    const dialog = await screen.findByRole("dialog", { name: "Zorunlu belgeler" });
    // Dorse grubundaki kutular araç grubundakilerden ayrışık adlıdır.
    fireEvent.click(within(dialog).getByRole("checkbox", { name: "Dorse belgeleri · Kasko" }));
    expect(within(dialog).getByRole("checkbox", { name: "CMR sigortası" })).toHaveProperty(
      "checked",
      false,
    );
    const critical = within(dialog).getByRole("textbox", { name: "Kritik eşik (gün)" });
    fireEvent.change(critical, { target: { value: "0" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(calls).toHaveLength(0);
    fireEvent.change(critical, { target: { value: "10" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(calls[0].body).toMatchObject({
      requiredVehicleDocuments: ["INSPECTION", "TRAFFIC_INSURANCE"],
      requiredTrailerDocuments: ["INSPECTION", "CMR_INSURANCE"],
      criticalDays: 10,
    });
  });
});
