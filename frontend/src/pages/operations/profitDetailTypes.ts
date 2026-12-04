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
}

export type ProfitDetailGroupKey =
  "DRIVER" | "FIXED_TRACTOR" | "FIXED_TRAILER" | "FIXED_OTHER" | "OPERATION";

export interface ProfitDetail {
  shipmentId: string;
  invoiced: boolean;
  revenue: ProfitAmount;
  revenueDate: string;
  revenueUsdRate: number | null;
  costs: { kind: string; amount: ProfitAmount }[];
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
