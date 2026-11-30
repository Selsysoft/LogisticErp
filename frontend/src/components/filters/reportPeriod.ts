import { shiftDays, today } from "../../pages/finance/common";

/** Rapor dönemi hazır seçimleri (P4b-F5; P11-F1'de ortak süzgeç çubuğuna taşındı). */
export type PeriodPreset = "thisMonth" | "lastMonth" | "last30" | "thisYear";
export const PERIOD_PRESETS: PeriodPreset[] = ["thisMonth", "lastMonth", "last30", "thisYear"];

/** Hazır dönemin başlangıç/bitişi (ISO; bitiş dahil). Ay sonu UTC ile hesaplanır (saat dilimi kaymaz). */
export function presetRange(preset: PeriodPreset, todayIso: string = today()) {
  const [year, month] = todayIso.split("-").map(Number);
  const iso = (date: Date) => date.toISOString().slice(0, 10);
  switch (preset) {
    case "thisMonth":
      return { from: `${todayIso.slice(0, 7)}-01`, to: todayIso };
    case "lastMonth":
      return {
        from: iso(new Date(Date.UTC(year, month - 2, 1))),
        to: iso(new Date(Date.UTC(year, month - 1, 0))),
      };
    case "last30":
      return { from: shiftDays(todayIso, -29), to: todayIso };
    case "thisYear":
      return { from: `${year}-01-01`, to: todayIso };
  }
}

/** Rapor sayfalarının varsayılan dönemi (P4b-F5): ay başından bugüne. */
export function defaultPeriod(todayIso: string = today()) {
  return presetRange("thisMonth", todayIso);
}

/** Seçili aralık hangi hazır döneme denk geliyor (yoksa ""). */
export function matchPreset(from: string, to: string, todayIso: string = today()) {
  return (
    PERIOD_PRESETS.find((preset) => {
      const range = presetRange(preset, todayIso);
      return range.from === from && range.to === to;
    }) ?? ""
  );
}
