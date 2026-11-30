// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../../i18n";
import { MemoryRouter } from "react-router-dom";
import { ApiError } from "../../../api/client";
import { ScoreSettingsLink } from "../FleetDashboardPage";
import { ScoreSettingsSection } from "./ScoreSettingsSection";
import { Vehicle } from "../types";
import { ScoreButton } from "./ScoreBreakdownDialog";
import { ScoreWeightsSection } from "./ScoreWeightsSection";
import { isOwnVehicle, VehicleScoreBar } from "./VehicleScoreBar";

const SCORE = {
  subjectType: "DRIVER",
  subjectId: "d1",
  name: "Ali Veli",
  score: 72.5,
  periodFrom: "2026-05-29",
  periodTo: "2026-11-29",
  components: [
    {
      component: "ON_TIME",
      label: "Zamanında teslim",
      rawValue: "8/10 sefer zamanında",
      subScore: 80,
      weight: 30,
      effectiveWeight: 40,
      noData: false,
    },
    {
      component: "EXPENSE_REJECTION",
      label: "Masraf ret oranı",
      rawValue: "veri yok",
      subScore: null,
      weight: 15,
      effectiveWeight: 0,
      noData: true,
    },
  ],
};

const WEIGHTS = [
  { component: "ON_TIME", subjectType: "DRIVER", label: "Zamanında teslim", weight: 30 },
  { component: "AGE", subjectType: "VEHICLE", label: "Araç yaşı", weight: 20 },
];

const THRESHOLDS = {
  tripTarget: 30,
  longHaulKm: 500,
  documentPenalty: 25,
  incidentPenalty: 20,
  ageZeroYears: 15,
  fuelZeroPercent: 40,
  repairZeroTlPerKm: 3,
};

function respond(call: Call): unknown {
  const { method, path } = call;
  if (method === "GET" && path.endsWith("/score")) return { ...SCORE, score: SCORE.score };
  if (method === "GET" && path === "/fleet/performance-score/weights") return WEIGHTS;
  if (method === "PUT" && path === "/fleet/performance-score/weights") return WEIGHTS;
  if (method === "GET" && path === "/fleet/performance-score/thresholds") return THRESHOLDS;
  if (method === "PUT" && path === "/fleet/performance-score/thresholds") {
    const body = call.body as Record<string, number>;
    if (body.tripTarget === 999)
      throw new ApiError(422, {
        code: "SCORE_THRESHOLD_RANGE",
        message: "Eşik aralık dışında: tripTarget (1 – 1000).",
      } as never);
    return body;
  }
  if (method === "POST" && path === "/fleet/performance-score/recalculate")
    return { drivers: 4, vehicles: 3 };
  if (method === "PUT") return {};
  throw new Error(`yanıt yok ${method} ${path}`);
}

function wrap(node: ReactNode) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(<QueryClientProvider client={client}>{node}</QueryClientProvider>);
}

const VEHICLE = {
  id: "v1",
  plate: "34AB123",
  ownership: "OWNED",
  carrierAccountId: null,
  conditionRating: 4,
  conditionRatedOn: "2026-11-01",
} as Vehicle;

beforeEach(() => {
  calls.length = 0;
});

afterEach(() => cleanup());

describe("performans puanı", () => {
  it("puana tıklanınca bileşen dökümü açılır; verisi olmayan 'veri yok'", async () => {
    wrap(<ScoreButton subject="DRIVER" id="d1" name="Ali Veli" score={72.5} />);
    fireEvent.click(screen.getByRole("button", { name: "Ali Veli performans puanı dökümü" }));
    const dialog = await screen.findByRole("dialog", { name: "Ali Veli · performans puanı" });
    expect(await within(dialog).findByText("8/10 sefer zamanında")).toBeTruthy();
    expect(within(dialog).getByText(/^Toplam puan: 72,50?$/)).toBeTruthy();
    expect(within(dialog).getByText("veri yok")).toBeTruthy();
    expect(within(dialog).getByText("Masraf ret oranı")).toBeTruthy();
    expect(calls[0]).toEqual({ method: "GET", path: "/fleet/drivers/d1/score" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kapat" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("puansız sürücüde tire gösterilir", () => {
    wrap(<ScoreButton subject="DRIVER" id="d2" name="Ayşe" score={null} />);
    expect(screen.getByRole("button", { name: "Ayşe performans puanı dökümü" }).textContent).toBe(
      "—",
    );
  });

  it("ağırlıklar doğrulanır, kaydedilir ve yeniden hesaplanır", async () => {
    wrap(<ScoreWeightsSection canEdit />);
    const onTime = await screen.findByLabelText("Zamanında teslim");
    fireEvent.change(onTime, { target: { value: "150" } });
    fireEvent.click(screen.getByRole("button", { name: "Ağırlıkları kaydet" }));
    expect(await screen.findByText("Ağırlık 0 ile 100 arasında bir tam sayı olmalı.")).toBeTruthy();
    expect(calls.some((c) => c.method === "PUT")).toBe(false);

    fireEvent.change(onTime, { target: { value: "50" } });
    fireEvent.click(screen.getByRole("button", { name: "Ağırlıkları kaydet" }));
    expect(
      await screen.findByText("Ağırlıklar kaydedildi, puanlar yeniden hesaplandı."),
    ).toBeTruthy();
    const put = calls.find((c) => c.method === "PUT");
    expect(put?.body).toEqual({
      weights: [
        { component: "ON_TIME", weight: 50 },
        { component: "AGE", weight: 20 },
      ],
    });

    fireEvent.click(screen.getByRole("button", { name: "Yeniden hesapla" }));
    expect(await screen.findByText("Puanlar yeniden hesaplandı: 4 sürücü, 3 araç.")).toBeTruthy();
  });

  it("düzenleme izni yoksa ağırlıklar salt okunur", async () => {
    wrap(<ScoreWeightsSection canEdit={false} />);
    const field = await screen.findByLabelText("Araç yaşı");
    expect((field as HTMLInputElement).disabled).toBe(true);
    expect(screen.queryByRole("button", { name: "Ağırlıkları kaydet" })).toBeNull();
  });

  it("araç kartında puan ve fiziki durum; değerlendirme kaydedilir", async () => {
    wrap(<VehicleScoreBar vehicle={VEHICLE} canEdit />);
    expect(
      await screen.findByRole("button", { name: "34AB123 performans puanı dökümü" }),
    ).toBeTruthy();
    expect(screen.getByText(/4\/5 \(01\.11\.2026\)/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Fiziki durumu değerlendir" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls.find((c) => c.method === "PUT")).toEqual({
        method: "PUT",
        path: "/fleet/vehicles/v1/condition",
        body: { rating: 4, ratedOn: "2026-11-01" },
      }),
    );
  });

  it("ayarlar bölümü ağırlık ve eşikleri birlikte gösterir; eşik doğrulanır ve kaydedilir", async () => {
    wrap(
      <MemoryRouter>
        <ScoreSettingsSection canEdit />
      </MemoryRouter>,
    );
    expect(screen.getByRole("heading", { name: "Performans puanı ayarları" })).toBeTruthy();
    expect(await screen.findByLabelText("Zamanında teslim")).toBeTruthy();
    const trips = await screen.findByLabelText("Tam puan için sefer sayısı");
    expect((trips as HTMLInputElement).value).toBe("30");

    fireEvent.change(trips, { target: { value: "0" } });
    const repair = screen.getByLabelText("Onarım sıfır eşiği (TL/km)");
    fireEvent.change(repair, { target: { value: "0" } });
    fireEvent.click(screen.getByRole("button", { name: "Eşikleri kaydet" }));
    expect(await screen.findByText("1 ile 1000 arasında bir değer girin.")).toBeTruthy();
    expect(screen.getByText("0 ile 1000 arasında bir değer girin.")).toBeTruthy();
    expect(calls.some((c) => c.method === "PUT")).toBe(false);

    fireEvent.change(trips, { target: { value: "20" } });
    fireEvent.change(repair, { target: { value: "2,5" } });
    fireEvent.change(screen.getByLabelText("Yakıt sapması sıfır eşiği (%)"), {
      target: { value: "80" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Eşikleri kaydet" }));
    expect(await screen.findByText("Eşikler kaydedildi, puanlar yeniden hesaplandı.")).toBeTruthy();
    expect(calls.find((c) => c.method === "PUT")).toEqual({
      method: "PUT",
      path: "/fleet/performance-score/thresholds",
      body: { ...THRESHOLDS, tripTarget: 20, fuelZeroPercent: 80, repairZeroTlPerKm: 2.5 },
    });
  });

  it("sunucu eşiği reddederse hata gösterilir", async () => {
    wrap(
      <MemoryRouter>
        <ScoreSettingsSection canEdit />
      </MemoryRouter>,
    );
    const trips = await screen.findByLabelText("Tam puan için sefer sayısı");
    fireEvent.change(trips, { target: { value: "999" } });
    fireEvent.click(screen.getByRole("button", { name: "Eşikleri kaydet" }));
    expect(await screen.findByText("Eşik aralık dışında: tripTarget (1 – 1000).")).toBeTruthy();
    expect(screen.queryByText("Eşikler kaydedildi, puanlar yeniden hesaplandı.")).toBeNull();
  });

  it("düzenleme izni yoksa eşikler salt okunur", async () => {
    wrap(
      <MemoryRouter>
        <ScoreSettingsSection canEdit={false} />
      </MemoryRouter>,
    );
    const field = await screen.findByLabelText("Uzun yol eşiği (km)");
    expect((field as HTMLInputElement).disabled).toBe(true);
    expect(screen.queryByRole("button", { name: "Eşikleri kaydet" })).toBeNull();
  });

  it("filo özetinde yalnız ayarlar bilgisi kalır", () => {
    wrap(
      <MemoryRouter>
        <ScoreSettingsLink />
      </MemoryRouter>,
    );
    expect(screen.getByRole("heading", { name: "Performans puanı ayarları" })).toBeTruthy();
    expect(
      screen.getByText(
        "Ağırlıklar ve eşikler firma yöneticisinin Tanımlar ekranından değiştirilir.",
      ),
    ).toBeTruthy();
    expect(screen.queryByLabelText("Zamanında teslim")).toBeNull();
  });

  it("taşeron ve piyasa aracı puanlanmaz", () => {
    expect(isOwnVehicle(VEHICLE)).toBe(true);
    expect(isOwnVehicle({ ...VEHICLE, ownership: "SUBCONTRACTED" })).toBe(false);
    expect(isOwnVehicle({ ...VEHICLE, carrierAccountId: "c1" })).toBe(false);
  });
});
