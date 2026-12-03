import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiGet, apiRequest } from "../../api/client";

export type DailyRateSource = "TCMB" | "DAILY_OVERRIDE" | "MANUAL_LINE";

/** Şema `DailyRateResponse` (P5-B2): TCMB kuru, elle günlük kur ve fiilen geçerli kur. */
export interface DailyRate {
  date: string;
  currency: string;
  tcmbRate: number | null;
  tcmbRateDate: string | null;
  /** TCMB döviz satış kuru; yalnız bilgi (etkin kur alış kurundan). */
  tcmbSellingRate: number | null;
  overrideRate: number | null;
  effectiveRate: number | null;
  effectiveSource: DailyRateSource | null;
  setBy: string | null;
  setAt: string | null;
}

export const dailyRateKey = (date: string, currency: string) =>
  ["finance", "daily-rate", date, currency] as const;

export function fetchDailyRate(date: string, currency: string) {
  return apiGet<DailyRate>(
    `/finance/exchange-rates/daily?date=${encodeURIComponent(date)}&currency=${encodeURIComponent(currency)}`,
  );
}

/** Gider formlarında günün kuru önerisi; TRY ya da tarih boşsa istek yapılmaz. */
export function useDailyRate(date: string, currency: string) {
  const enabled = /^\d{4}-\d{2}-\d{2}$/.test(date) && currency !== "" && currency !== "TRY";
  return useQuery({
    queryKey: dailyRateKey(date, currency),
    queryFn: () => fetchDailyRate(date, currency),
    enabled,
  });
}

export function useSetDailyRate() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: { date: string; currency: string; rate: string }) =>
      apiRequest<DailyRate>("PUT", "/finance/exchange-rates/daily", {
        date: input.date,
        currency: input.currency,
        rate: input.rate,
      }),
    onSuccess: (_data, input) =>
      client.invalidateQueries({ queryKey: dailyRateKey(input.date, input.currency) }),
  });
}

/** Virgüllü/noktalı metni sayıya çevirir; geçersiz ya da sıfır/negatifte null. */
export function parseRate(value: string | null | undefined): number | null {
  if (!value) return null;
  const parsed = Number(value.replace(",", "."));
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
}

/** Girilen kur varsa o, yoksa günün kuru; TL karşılığı = tutar x kur (TRY'de tutarın kendisi). */
export function tryEquivalent(
  amount: string | undefined,
  currency: string,
  enteredRate: string | undefined,
  suggested: number | null | undefined,
): { rate: number | null; tl: number | null } {
  const value = parseRate(amount);
  if (currency === "TRY") return { rate: 1, tl: value };
  const rate = parseRate(enteredRate) ?? suggested ?? null;
  return { rate, tl: value !== null && rate !== null ? value * rate : null };
}
