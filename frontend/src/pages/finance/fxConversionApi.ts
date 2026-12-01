import { apiRequest } from "../../api/client";
import type { AccountFxConversion, Balance, StatementLine } from "./types";

/** Cari döviz çevirme belgesinin defter kaynakları (P9-B7). */
export const FX_CONVERSION_SOURCES = ["FX_CONVERSION_OUT", "FX_CONVERSION_IN"];

/** `POST /finance/accounts/{id}/fx-conversions`. */
export function fxConversionCreatePath(accountId: string): string {
  return `/finance/accounts/${encodeURIComponent(accountId)}/fx-conversions`;
}

/** `POST /finance/fx-conversions/{id}/reverse`. */
export function fxConversionReversePath(id: string): string {
  return `/finance/fx-conversions/${encodeURIComponent(id)}/reverse`;
}

/** Ekstre satırı bir döviz çevirme bacağı mı (ters kayıt satırı değil). */
export function isFxConversionLine(line: StatementLine): boolean {
  return FX_CONVERSION_SOURCES.includes(line.sourceType) && !line.reversal;
}

/** Bakiyesi sıfır olmayan para birimleri (çevrilebilir kaynak dövizler), tekil ve sıralı. */
export function convertibleCurrencies(balances: readonly Balance[] | undefined): string[] {
  const codes = new Set<string>();
  for (const balance of balances ?? []) {
    if (Number(balance.balance) !== 0) {
      codes.add(balance.currency);
    }
  }
  return [...codes].sort((a, b) => a.localeCompare(b, "tr"));
}

/** Seçilen dövizin bakiyesinin mutlak değeri (varsayılan çevrilecek tutar); yoksa boş. */
export function defaultConversionAmount(
  balances: readonly Balance[] | undefined,
  currency: string,
): string {
  const total = (balances ?? [])
    .filter((balance) => balance.currency === currency)
    .reduce((sum, balance) => sum + Number(balance.balance), 0);
  return total === 0 ? "" : String(Math.abs(Math.round(total * 100) / 100));
}

/** Çevirme kuru önerisi (1 kaynak döviz = ? hedef döviz); günlük TL kurlarından türetilir, TRY = 1. */
export function suggestConversionRate(
  from: string,
  to: string,
  fromTlRate: number | null | undefined,
  toTlRate: number | null | undefined,
): number | null {
  if (!from || !to || from === to) return null;
  const fromRate = from === "TRY" ? 1 : (fromTlRate ?? null);
  const toRate = to === "TRY" ? 1 : (toTlRate ?? null);
  if (fromRate === null || toRate === null || fromRate <= 0 || toRate <= 0) return null;
  return Math.round((fromRate / toRate) * 1e6) / 1e6;
}

/** Bir para biriminin cari bakiyesi (borç - alacak işaretiyle; yoksa 0). */
export function balanceOf(balances: readonly Balance[] | undefined, currency: string): number {
  return (balances ?? [])
    .filter((balance) => balance.currency === currency)
    .reduce((sum, balance) => sum + Number(balance.balance), 0);
}

/** "1.234,56" ve "1234.56" girişlerini sayıya çevirir; virgül varsa noktalar binlik ayraçtır. */
function parseInput(value: string | undefined): number {
  const text = (value ?? "").trim();
  return Number(text.includes(",") ? text.replace(/\./g, "").replace(",", ".") : text);
}

export interface ConversionPreview {
  fromOld: number;
  fromNew: number;
  toOld: number;
  toNew: number;
}

/**
 * Önizleme: kaynak bakiye işaretine göre tutar kadar kapanır, hedefte aynı yönde tutar x kur açılır.
 * Tutar ya da kur geçersizse null.
 */
export function conversionPreview(
  balances: readonly Balance[] | undefined,
  from: string,
  to: string,
  amount: string | undefined,
  rate: string | undefined,
): ConversionPreview | null {
  const value = parseInput(amount);
  const factor = parseInput(rate);
  if (!(value > 0) || !(factor > 0) || !from || !to || from === to) return null;
  const fromOld = balanceOf(balances, from);
  const toOld = balanceOf(balances, to);
  const sign = fromOld < 0 ? -1 : 1;
  const round = (n: number) => Math.round(n * 100) / 100;
  return {
    fromOld,
    fromNew: round(fromOld - sign * value),
    toOld,
    toNew: round(toOld + sign * value * factor),
  };
}

/** Form değerlerinden istek gövdesi; boş isteğe bağlı alanlar `null`. */
export function fxConversionBody(values: Record<string, string>) {
  return {
    branchId: values.branchId,
    date: values.date,
    fromCurrency: values.fromCurrency,
    toCurrency: values.toCurrency,
    amount: values.amount,
    rate: values.rate,
    tlRate: values.tlRate || null,
    description: values.description || null,
  };
}

export function createFxConversion(
  accountId: string,
  values: Record<string, string>,
  idempotencyKey: string,
): Promise<AccountFxConversion> {
  return apiRequest<AccountFxConversion>(
    "POST",
    fxConversionCreatePath(accountId),
    fxConversionBody(values),
    { "Idempotency-Key": idempotencyKey },
  );
}

export function reverseFxConversion(
  id: string,
  body: { date: string; reason?: string | null },
): Promise<AccountFxConversion> {
  return apiRequest<AccountFxConversion>("POST", fxConversionReversePath(id), {
    date: body.date,
    reason: body.reason || null,
  });
}
