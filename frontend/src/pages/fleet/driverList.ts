import { Driver } from "./types";

/**
 * Sürücü listesi durum çipleri (P4b-F2, karar 6): bugünkü durum (yolda / müsait / izinde) ve iki
 * işaret (belge eksik, bekleyen talep). Bir sürücü birden çok çipte sayılabilir; aynı alanda seçilen
 * çipler "ya da" ile birleşir.
 */
export const DRIVER_STATES = [
  "ON_TRIP",
  "AVAILABLE",
  "ON_LEAVE",
  "DOCS_MISSING",
  "PENDING",
] as const;
export type DriverState = (typeof DRIVER_STATES)[number];

/** Bekleyen talep sayıları: avans, masraf onayı, izin. */
export function pendingCounts(driver: Driver) {
  return {
    advance: driver.pendingAdvanceRequests ?? 0,
    expense: driver.pendingExpenseApprovals ?? 0,
    leave: driver.pendingLeaveRequests ?? 0,
  };
}

export function hasPending(driver: Driver) {
  const counts = pendingCounts(driver);
  return counts.advance + counts.expense + counts.leave > 0;
}

/**
 * Sürücünün çip değerleri. `documentIssues` uygunluk ucundan gelen uyum belgesi sorunlarıdır
 * (ehliyet, SRC…); personel belgesi eksikleri `missingDocumentTypes`'tadır. İkisinden biri varsa
 * "belge eksik" sayılır.
 */
export function driverStates(
  driver: Driver,
  documentIssues: readonly string[] = [],
): DriverState[] {
  const states: DriverState[] = [];
  if (driver.activity) states.push(driver.activity);
  if ((driver.missingDocumentTypes ?? []).length > 0 || documentIssues.length > 0) {
    states.push("DOCS_MISSING");
  }
  if (hasPending(driver)) states.push("PENDING");
  return states;
}

const MONTH = /^(\d{4})-(0[1-9]|1[0-2])$/;

export function isMonth(value: string | null | undefined): value is string {
  return !!value && MONTH.test(value);
}

/** ISO günün ayı (`YYYY-AA`). */
export function monthOf(isoDay: string) {
  return isoDay.slice(0, 7);
}

/** Verilen aydan geriye `count` ay (yeniden eskiye), ay seçimi seçenekleri için. */
export function recentMonths(current: string, count = 12): string[] {
  const [year, month] = current.split("-").map(Number);
  const result: string[] = [];
  for (let i = 0; i < count; i++) {
    const total = year * 12 + (month - 1) - i;
    const y = Math.floor(total / 12);
    const m = (total % 12) + 1;
    result.push(`${y}-${String(m).padStart(2, "0")}`);
  }
  return result;
}

/** "2026-11" → "Kasım 2026" (Türkçe ay adı). */
export function monthLabel(value: string) {
  const [year, month] = value.split("-").map(Number);
  const label = new Date(Date.UTC(year, month - 1, 1)).toLocaleDateString("tr-TR", {
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  });
  return label.charAt(0).toLocaleUpperCase("tr-TR") + label.slice(1);
}
