import { normalizeAmount, today } from "../../finance/common";

export type PayrollPartStatus = "NOT_ACCRUED" | "OPEN" | "PAID";
export type PayrollStatus = "NOT_ACCRUED" | "ACCRUED" | "OFFICIAL_PAID" | "CASH_PAID" | "PAID";
export type SalaryPart = "OFFICIAL" | "CASH";

export const PAYROLL_STATUSES: readonly PayrollStatus[] = [
  "NOT_ACCRUED",
  "ACCRUED",
  "OFFICIAL_PAID",
  "CASH_PAID",
  "PAID",
];

/**
 * `GET /personnel/payroll?period` satırı (PayrollRowResponse). Maaş dışarıda hesaplanır: yalnız iki
 * net tutar vardır — `official` = Ana ödeme (resmi net), `cash` = Ek ödeme (elden net). Kesinti,
 * avans/borç mahsubu ve devreden borç yalnız Ek ödemeye aittir.
 */
export interface PayrollRow {
  personnelId: string;
  fullName: string;
  position: string | null;
  branchId: string;
  driver: boolean;
  period: string;
  currency: string | null;
  officialAccrualId: string | null;
  cashAccrualId: string | null;
  official: number | null;
  cash: number | null;
  leaveDays: number;
  deduction: number;
  carry: number;
  advanceOffset: number;
  debtOffset: number;
  bonus: number;
  paid: number;
  remaining: number;
  openAdvance: number;
  openDebt: number;
  officialStatus: PayrollPartStatus;
  cashStatus: PayrollPartStatus;
  status: PayrollStatus;
}

/** `POST /personnel/payroll/payments` yanıtı (SalaryPaymentResponse); ekranda yalnız kimlik kullanılır. */
export interface SalaryPayment {
  id: string;
  paidAmount: number;
  currency: string;
  status: "POSTED" | "REVERSED";
}

export const DEFAULT_CURRENCY = "TRY";

/** Bugünün dönemi `YYYY-AA`. */
export function currentPeriod(): string {
  return today().slice(0, 7);
}

/** Dönem kaydırma (`YYYY-AA`, ay farkı). */
export function shiftPeriod(period: string, months: number): string {
  const [year, month] = period.split("-").map(Number);
  const index = year * 12 + (month - 1) + months;
  return `${Math.floor(index / 12)}-${String((index % 12) + 1).padStart(2, "0")}`;
}

/** Seçilebilir dönemler: gelecek ay + son 24 ay (yeniden eskiye). */
export function periodOptions(anchor = currentPeriod()): string[] {
  return Array.from({ length: 26 }, (_, i) => shiftPeriod(anchor, 1 - i));
}

const monthFormat = new Intl.DateTimeFormat("tr-TR", {
  month: "long",
  year: "numeric",
  timeZone: "UTC",
});

/** "2026-11" → "Kasım 2026". */
export function periodLabel(period: string): string {
  return monthFormat.format(new Date(`${period}-01T00:00:00Z`));
}

export const isPeriod = (value: string | null): value is string =>
  value !== null && /^\d{4}-(0[1-9]|1[0-2])$/.test(value);

/** Tutar metni (virgül ya da nokta, en çok 2 hane, sıfırdan büyük ya da eşit); geçersizse null. */
export function parseAmount(text: string): number | null {
  const normalized = normalizeAmount(text);
  return /^\d+(\.\d{1,2})?$/.test(normalized) ? Number(normalized) : null;
}

/** Kur metni (en çok 6 hane, sıfırdan büyük); geçersizse null. */
export function parseRate(text: string): number | null {
  const normalized = normalizeAmount(text);
  if (!/^\d+(\.\d{1,6})?$/.test(normalized)) return null;
  const value = Number(normalized);
  return value > 0 ? value : null;
}

const round2 = (value: number) => Math.round(value * 100) / 100;

/**
 * Ödenecek tutar (sunucudaki PayrollMath.cashPayout ile aynı): Ana ödeme = tahakkuk + prim; Ek
 * ödeme = tahakkuk − izin kesintisi − mahsuplar + prim.
 */
export function payout(row: PayrollRow, part: SalaryPart, offsets: number, bonus: number): number {
  if (part === "OFFICIAL") return round2((row.official ?? 0) + bonus);
  return round2((row.cash ?? 0) - row.deduction - offsets + bonus);
}

/** Ek ödemeden mahsup edilebilecek en çok tutar (kesinti sonrası kalan). */
export const cashAvailable = (row: PayrollRow) => round2((row.cash ?? 0) - row.deduction);

/** Ödenebilir parçalar (tahakkuk edilmiş ve ödenmemiş). */
export function payableParts(row: PayrollRow): SalaryPart[] {
  const parts: SalaryPart[] = [];
  if (row.officialStatus === "OPEN") parts.push("OFFICIAL");
  if (row.cashStatus === "OPEN") parts.push("CASH");
  return parts;
}

/** Tahakkuk adayları: iki parçadan en az biri hesaplanmamış personel. */
export const needsAccrual = (row: PayrollRow) =>
  row.officialStatus === "NOT_ACCRUED" || row.cashStatus === "NOT_ACCRUED";
