import { normalizeAmount } from "../../finance/common";

/** Garanti bitişi varsayılanı: servis tarihinden bir yıl sonra (29 Şubat'ta 28 Şubat). */
export function addOneYear(iso: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso);
  if (!match) return "";
  const year = Number(match[1]) + 1;
  const month = match[2];
  let day = match[3];
  if (month === "02" && day === "29") day = "28";
  return `${String(year).padStart(4, "0")}-${month}-${day}`;
}

/** Parça satırı toplamı (adet × birim fiyat); okunamayan değer 0. */
export function partLineTotal(quantity: string, unitPrice: string): number {
  const q = Number(normalizeAmount(quantity));
  const p = Number(normalizeAmount(unitPrice));
  return Number.isFinite(q) && Number.isFinite(p) ? q * p : 0;
}

/**
 * Lastik takma/sökme km'si: zorunlu ve eksi olamaz; sökümde (`minKm` = takma km'si) geriye gidemez.
 */
export function mountKmError(text: string, minKm: number | null): "invalid" | "backwards" | null {
  if (text.trim() === "") return "invalid";
  const value = Number(normalizeAmount(text));
  if (!Number.isFinite(value) || value < 0) return "invalid";
  return minKm !== null && value < minKm ? "backwards" : null;
}

/** `datetime-local` değerini (yerel saat) sunucunun beklediği anlığa (UTC ISO) çevirir. */
export function localToInstant(local: string): string | null {
  if (local === "") return null;
  const date = new Date(local);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

/** Sunucu anlığını `datetime-local` alanının yerel biçimine (YYYY-AA-GGTSS:DD) çevirir. */
export function instantToLocal(instant: string | null | undefined): string {
  if (!instant) return "";
  const date = new Date(instant);
  if (Number.isNaN(date.getTime())) return "";
  const shifted = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return shifted.toISOString().slice(0, 16);
}

/** Servise giriş–çıkış aralığı: çıkış girişsiz olmaz, girişten önce olamaz. */
export function serviceRangeError(
  inLocal: string,
  outLocal: string,
): "outWithoutIn" | "outBeforeIn" | null {
  if (outLocal === "") return null;
  if (inLocal === "") return "outWithoutIn";
  return new Date(outLocal).getTime() < new Date(inLocal).getTime() ? "outBeforeIn" : null;
}

/** Duruş dakikasını gün/saat/dakikaya böler. */
export function formatDowntime(totalMinutes: number): {
  days: number;
  hours: number;
  minutes: number;
} {
  const days = Math.floor(totalMinutes / 1440);
  const hours = Math.floor((totalMinutes % 1440) / 60);
  return { days, hours, minutes: totalMinutes % 60 };
}

export type MaintenanceState = "NONE" | "OK" | "DUE_SOON" | "OVERDUE";

/** Bakım durumu etiketinin rengi (05 §5 durum sözlüğü; etiket her zaman metin taşır). */
export function stateTone(state: MaintenanceState): "success" | "warning" | "error" | "default" {
  if (state === "OK") return "success";
  if (state === "DUE_SOON") return "warning";
  if (state === "OVERDUE") return "error";
  return "default";
}

export const tyreUsageLabelKey = "maintenance.vehicle.tyreUsage";
