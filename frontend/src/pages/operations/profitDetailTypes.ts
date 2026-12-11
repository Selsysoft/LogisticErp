/** Kârlılık sekmesi detayı (2026-12-04): her tutar TL ve USD; kur yoksa USD boş. */
export interface ProfitAmount {
  tl: number | null;
  usd: number | null;
}

export interface ProfitDetailLine {
  kind: string;
  label: string | null;
  amount: ProfitAmount;
  currency: string | null;
  originalAmount: number | null;
  date: string | null;
  usdRate: number | null;
  /** Bilgi satırı: toplama girmez. */
  info: boolean;
  /** DA-22: sefer giderinde TRIP_COST / VEHICLE_EXPENSE; diğerlerinde boş. */
  source: string | null;
  sourceId: string | null;
}

export type ProfitDetailGroupKey =
  "DRIVER" | "FIXED_TRACTOR" | "FIXED_TRAILER" | "FIXED_DRIVER" | "FIXED_GENERAL" | "OPERATION";

/** DA-22: özetin üç bölümü; toplamları gidere eşittir. */
export type ProfitSectionKey = "DRIVER" | "FIXED" | "OPERATION";

export interface ProfitDetail {
  shipmentId: string;
  invoiced: boolean;
  revenue: ProfitAmount;
  revenueDate: string;
  revenueUsdRate: number | null;
  revenueLines?: ProfitDetailLine[];
  costs: { kind: string; amount: ProfitAmount }[];
  sections: { kind: ProfitSectionKey; amount: ProfitAmount }[];
  cost: ProfitAmount;
  margin: ProfitAmount;
  marginPercentTl: number | null;
  marginPercentUsd: number | null;
  groups: { key: ProfitDetailGroupKey; lines: ProfitDetailLine[]; total: ProfitAmount }[];
  usdMissing: number;
}

export type ProfitCurrency = "USD" | "TL";

export function pick(amount: ProfitAmount, currency: ProfitCurrency): number | null {
  return currency === "USD" ? amount.usd : amount.tl;
}
