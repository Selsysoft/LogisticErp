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

// Paralel koşuda (tüm paket) çekmece + süzgeç çizimi 1 sn varsayılanı aşabilir.
configure({ asyncUtilTimeout: 5000 });

const requests: { method: string; path: string; body?: unknown }[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => respond(path),
    apiRequest: async (method: string, path: string, body?: unknown) => {
      requests.push({ method, path, body });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { AvailabilityPage } from "./AvailabilityPage";
import { FleetDashboardPage } from "./FleetDashboardPage";

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

let reminders: unknown[] = [];

function respond(path: string): unknown {
  // P6-F4: uygunluk sayfası araç operasyon durumunu araç listesinden alır.
  if (path.startsWith("/fleet/vehicles?")) {
    return page([{ id: "v1", plate: "34ABC01", operation: { status: "AT_GARAGE" } }]);
  }
  if (path.startsWith("/fleet/availability?type=VEHICLE")) {
    return [
      {
        subjectType: "VEHICLE",
        subjectId: "v1",
        name: "34ABC01",
        availability: "BLOCKED",
        issues: ["EXPIRED:INSPECTION"],
      },
      {
        subjectType: "VEHICLE",
        subjectId: "v2",
        name: "06X1",
        availability: "AVAILABLE",
        issues: [],
      },
    ];
  }
  if (path.startsWith("/fleet/availability?type=DRIVER")) {
    return [
      {
        subjectType: "DRIVER",
        subjectId: "d2",
        name: "Ayşe",
        availability: "WARNING",
        issues: ["MISSING:SRC"],
      },
    ];
  }
  if (path.startsWith("/fleet/drivers")) {
    return page([
      { id: "d1", fullName: "Ali", status: "ACTIVE", missingDocumentTypes: ["SGK"] },
      { id: "d2", fullName: "Ayşe", status: "ACTIVE", missingDocumentTypes: [] },
      { id: "d3", fullName: "Eski", status: "LEFT", missingDocumentTypes: ["SGK"] },
    ]);
  }
  if (path === "/fleet/reminders") return reminders;
  if (path === "/fleet/settings") {
    return {
      blockOnExpired: false,
      documentPolicy: "WARN",
      requiredVehicleDocuments: [],
      requiredDriverDocuments: [],
      personnelDocumentsRequired: false,
      reminderDays: 30,
      reminderEmail: false,
      fuelAllocationToTrips: false,
      fixedCostAllocation: "TOUR_MONTHLY",
      restGapDays: 5,
    };
  }
  if (path.startsWith("/fleet/personnel-document-types")) return [];
  return [];
}

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

function renderPage(element: React.ReactNode, url = "/") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        {element}
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["FLEET_VIEW"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});

afterEach(() => {
  cleanup();
  reminders = [];
  requests.length = 0;
});

describe("Filo Özet eksik belge kartları (P4b-F2)", { timeout: 30_000 }, () => {
  it("araç ve sürücü sayıları süzgeçli listeye gider; ayrılmış sürücü sayılmaz", async () => {
    renderPage(<FleetDashboardPage />);
    const vehicles = await screen.findByRole("link", { name: /^Eksik belgeli araç: 1/ });
    expect(vehicles.getAttribute("href")).toBe("/fleet/vehicles?belge=eksik");
    // d1 personel belgesi, d2 uyum belgesi eksik; d3 ayrılmış.
    const drivers = screen.getByRole("link", { name: /^Eksik belgeli sürücü: 2/ });
    expect(drivers.getAttribute("href")).toBe("/fleet/drivers?durum=DOCS_MISSING");
    expect(screen.getByText("Yaklaşan belge veya bakım hatırlatması yok.")).toBeTruthy();
  });
});

describe("Uygunluk (P4b-F2)", { timeout: 30_000 }, () => {
  it("ad karta bağlanır; durum çipleri süzer ve adreste", async () => {
    renderPage(<AvailabilityPage />, "/fleet/availability");
    const link = await screen.findByRole("link", { name: "34ABC01" });
    expect(link.getAttribute("href")).toBe("/fleet/vehicles?arac=v1");
    const chips = screen.getByTestId("uygunluk-suzgec-cipler");
    fireEvent.click(within(chips).getByRole("button", { name: "Kullanılamaz 1" }));
    await waitFor(() => expect(screen.queryByRole("link", { name: "06X1" })).toBeNull());
    expect(screen.getByTestId("adres").textContent).toContain("durum=BLOCKED");

    fireEvent.click(within(chips).getByRole("button", { name: /^Kullanılamaz/ }));
    fireEvent.click(screen.getByRole("button", { name: "Sürücüler" }));
    const driver = await screen.findByRole("link", { name: "Ayşe" });
    expect(driver.getAttribute("href")).toBe("/fleet/drivers?surucu=d2");
  });
});

describe("Filo Özet hatırlatma araması (Paket 13)", { timeout: 30_000 }, () => {
  const row = (id: string, name: string) => ({
    type: "DOCUMENT",
    subjectType: "VEHICLE",
    subjectId: id,
    subjectName: name,
    docType: "INSPECTION",
    dueDate: "2026-12-10",
    dueKm: null,
    currentKm: null,
    overdue: false,
  });

  it("arama kutusu hatırlatmaları süzer ve adrese yazar; eşleşme yoksa boş durum", async () => {
    reminders = [row("v1", "34 ABC 01"), row("v2", "06 XYZ 99")];
    renderPage(<FleetDashboardPage />);
    const search = await screen.findByLabelText("Hatırlatmalarda ara");
    expect(await screen.findByText("06 XYZ 99")).toBeTruthy();
    fireEvent.change(search, { target: { value: "xyz" } });
    await waitFor(() => expect(screen.queryByText("34 ABC 01")).toBeNull());
    expect(screen.getByText("06 XYZ 99")).toBeTruthy();
    expect(screen.getByTestId("adres").textContent).toContain("ara=xyz");
    fireEvent.change(search, { target: { value: "zzz" } });
    expect(await screen.findByText("Aramaya uyan hatırlatma yok.")).toBeTruthy();
  });

  it("hatırlatma yokken arama kutusu çizilmez", async () => {
    renderPage(<FleetDashboardPage />);
    await screen.findByText("Yaklaşan belge veya bakım hatırlatması yok.");
    expect(screen.queryByLabelText("Hatırlatmalarda ara")).toBeNull();
  });
});

describe(
  "Filo ayarları: yakıt paylaştırma ve sabit gider dağıtımı (K12b)",
  { timeout: 30_000 },
  () => {
    it("üç alan düzenlenir; eşik yalnız günlük oranda görünür ve doğrulanır", async () => {
      useAuthStore.setState({
        me: { ...useAuthStore.getState().me!, permissions: ["FLEET_VIEW", "FLEET_EDIT"] },
      });
      renderPage(<FleetDashboardPage />);
      expect(
        await screen.findByText(
          "Km oranlı yakıt paylaştırma kapalı; sefer kârına yakıt payı girmez.",
        ),
      ).toBeTruthy();
      expect(screen.getByText("Sabit gider dağıtımı: tur başına aylık pay.")).toBeTruthy();
      fireEvent.click(screen.getByRole("button", { name: "Düzenle" }));
      const dialog = await screen.findByRole("dialog");
      expect(within(dialog).queryByLabelText(/Dinlenme günü eşiği/)).toBeNull();
      fireEvent.click(
        within(dialog).getByRole("checkbox", {
          name: "Km oranlı yakıt paylaştırma (sefer kârına yakıt payı)",
        }),
      );
      fireEvent.mouseDown(within(dialog).getByRole("combobox", { name: /Sabit gider dağıtımı/ }));
      fireEvent.click(
        within(await screen.findByRole("listbox")).getByRole("option", { name: "Günlük oran" }),
      );
      const gap = (await within(dialog).findByLabelText(/Dinlenme günü eşiği/)) as HTMLInputElement;
      expect(gap.value).toBe("5");
      fireEvent.change(gap, { target: { value: "61" } });
      fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
      expect(
        await within(dialog).findByText(
          "Dinlenme günü eşiği 0 ile 60 arasında bir tam sayı olmalıdır.",
        ),
      ).toBeTruthy();
      expect(requests).toHaveLength(0);
      fireEvent.change(gap, { target: { value: "7" } });
      fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
      await waitFor(() => expect(requests).toHaveLength(1));
      expect(requests[0]).toEqual({
        method: "PUT",
        path: "/fleet/settings",
        body: {
          reminderDays: "30",
          reminderEmail: false,
          fuelAllocationToTrips: true,
          fixedCostAllocation: "DAILY_PRORATA",
          restGapDays: 7,
        },
      });
    });
  },
);
