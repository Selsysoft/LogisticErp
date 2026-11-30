// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

const requests: { method: string; path: string; body: unknown }[] = [];
let answer: unknown = [];
let failing = false;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      requests.push({ method: "GET", path, body: null });
      return {
        subjectType: "DRIVER",
        subjectId: "d1",
        name: "Sürücü 1",
        score: 80,
        periodFrom: "2026-05-30",
        periodTo: "2026-11-30",
        components: [
          {
            component: "ON_TIME",
            label: "x",
            rawValue: "%90",
            subScore: 90,
            weight: 30,
            effectiveWeight: 100,
            noData: false,
          },
        ],
      };
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      requests.push({ method, path, body });
      if (failing) throw new Error("Öneri alınamadı");
      return answer;
    },
  };
});

import "../../i18n";
import {
  AssignmentSuggestion,
  AssignmentSuggestionPanel,
  orderSuggestions,
  AssignmentSuggestionRequest,
} from "./AssignmentSuggestionPanel";

const REQUEST: AssignmentSuggestionRequest = {
  from: "2026-11-24",
  to: "2026-11-25",
  origin: "İstanbul",
  destination: "Ankara",
  weightKg: "12000",
  dangerousGoods: false,
};

function team(n: number, extra: Partial<AssignmentSuggestion> = {}): AssignmentSuggestion {
  return {
    vehicle: { id: `v${n}`, plate: `34AB0${n}` },
    trailer: { id: `t${n}`, plate: `34DR0${n}` },
    driver: { id: `d${n}`, fullName: `Sürücü ${n}` },
    eligible: true,
    readyTeam: n === 1,
    reasons: [],
    note: null,
    operation: { status: "UNLOADED_AVAILABLE", location: "Gebze" },
    ...extra,
  };
}

function renderPanel(
  request: AssignmentSuggestionRequest | null,
  onAssign = vi.fn(),
  chosen: string | null = null,
) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AssignmentSuggestionPanel request={request} chosenVehicleId={chosen} onAssign={onAssign} />
    </QueryClientProvider>,
  );
  return onAssign;
}

beforeEach(() => {
  requests.length = 0;
  failing = false;
  answer = [];
});
afterEach(cleanup);

describe("Takım öneri paneli (P6-F4)", { timeout: 30_000 }, () => {
  it("alanlar eksikken istek atmaz, ipucu gösterir", async () => {
    renderPanel(null);
    expect(await screen.findByText(/uygun takımlar burada listelenir/)).toBeTruthy();
    expect(requests).toHaveLength(0);
  });

  it("ilk üç öneriyi gösterir; tümünü göster dördüncüyü açar", async () => {
    answer = [team(1), team(2), team(3), team(4)];
    renderPanel(REQUEST);
    expect(await screen.findByText("34AB01")).toBeTruthy();
    expect(requests[0]).toEqual({
      method: "POST",
      path: "/fleet/assignment-suggestions",
      body: REQUEST,
    });
    expect(screen.getByText("Hazır takım")).toBeTruthy();
    expect(screen.getByText("Dorse: 34DR01 · Sürücü: Sürücü 1")).toBeTruthy();
    expect(screen.queryByText("34AB04")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Tümünü göster (4)" }));
    expect(screen.getByText("34AB04")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "İlk üçünü göster" }));
    expect(screen.queryByText("34AB04")).toBeNull();
  });

  it("uygun olmayan takım altta, metinli etiket ve nedenle; atanamaz", async () => {
    answer = [
      team(1, {
        eligible: false,
        reasons: [{ subject: "DRIVER", code: "ON_LEAVE", message: "izinde" }],
      }),
      team(2),
    ];
    renderPanel(REQUEST);
    const items = await screen.findAllByRole("listitem", {}, { timeout: 5000 });
    const cards = items.filter((li) => li.textContent?.includes("34AB0"));
    expect(cards[0].textContent).toContain("34AB02");
    expect(cards[1].textContent).toContain("34AB01");
    expect(cards[1].textContent).toContain("Uygun değil");
    expect(cards[1].textContent).toContain("Sürücü: izinde");
    expect(screen.queryByRole("button", { name: "34AB01 takımını ata" })).toBeNull();
    expect(screen.getByRole("button", { name: "34AB02 takımını ata" })).toBeTruthy();
  });

  it("tek tıkla atama seçilen takımı bildirir; seçili araç pasif görünür", async () => {
    answer = [team(1), team(2)];
    const onAssign = renderPanel(REQUEST, vi.fn(), "v2");
    fireEvent.click(await screen.findByRole("button", { name: "34AB01 takımını ata" }));
    expect(onAssign).toHaveBeenCalledWith(
      expect.objectContaining({ vehicle: { id: "v1", plate: "34AB01" } }),
    );
    expect(
      (screen.getByRole("button", { name: "34AB02 takımını ata" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("boş yanıt ve hata durumu", async () => {
    renderPanel(REQUEST);
    expect(await screen.findByText(/önerilecek takım bulunamadı/)).toBeTruthy();
    cleanup();
    failing = true;
    renderPanel({ ...REQUEST, destination: "İzmir" });
    expect(await screen.findByText(/Öneri alınamadı/)).toBeTruthy();
  });

  it("orderSuggestions uygunları öne alır", () => {
    const ordered = orderSuggestions([team(1, { eligible: false }), team(2)]);
    expect(ordered.map((s) => s.vehicle?.id)).toEqual(["v2", "v1"]);
  });

  it("sürücü ve araç 'Ad (puan)' gösterilir; puana tıklanınca döküm açılır", async () => {
    answer = [team(1, { score: 87.5, vehicleScore: 72 })];
    renderPanel(REQUEST);
    const open = await screen.findByRole("button", { name: /Sürücü 1 performans puanı dökümü/ });
    expect(open.textContent).toBe("87,50");
    expect(open.closest("li")?.textContent).toContain("Sürücü: Sürücü 1 (87,50)");
    expect(
      (await screen.findByRole("button", { name: /34AB01 performans puanı dökümü/ })).textContent,
    ).toBe("72,00");
    fireEvent.click(open);
    expect(await screen.findByText(/Zamanında teslim/)).toBeTruthy();
  });

  it("uygun olmayan takım nedeniyle gri kartta gösterilir; puansız tire", async () => {
    answer = [
      team(2, {
        eligible: false,
        reasons: [{ subject: "VEHICLE", code: "BUSY", message: "Araç seferde" }],
      }),
    ];
    renderPanel(REQUEST);
    expect(await screen.findByText(/Araç seferde/)).toBeTruthy();
    expect(screen.getAllByRole("button", { name: /performans puanı dökümü/ })[0].textContent).toBe(
      "—",
    );
  });
});
