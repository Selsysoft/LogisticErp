import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { SearchOption } from "../../components/SearchSelectField";
import { useIssueText } from "../operations/AssignFleetDialog";
import { AvailabilityRow } from "./types";

const ORDER = { AVAILABLE: 0, WARNING: 1, BLOCKED: 2 } as const;

/**
 * Tarih aralığında araç (çekici + dorse) ya da sürücü uygunluğu (`GET /fleet/availability`):
 * seferde (BUSY), takvim bloğu, izin/pasif durum ve zorunlu belge sorunları. Tarih yoksa bugün.
 */
export function useAvailability(
  type: "VEHICLE" | "DRIVER",
  from?: string,
  to?: string,
  enabled = true,
) {
  const day = new Date().toISOString().slice(0, 10);
  const start = from || day;
  const end = to && to >= start ? to : start;
  return useQuery({
    queryKey: ["fleet", "availability", type, start, end],
    queryFn: () =>
      apiGet<AvailabilityRow[]>(`/fleet/availability?type=${type}&from=${start}&to=${end}`),
    staleTime: 30_000,
    enabled,
  });
}

/**
 * Seçenekleri uygunlukla zenginleştirir (2026-12-02): Uygun / Uyarı / Kullanılamaz grupları, eksik
 * belge ve durum ek bilgisi; kullanılamayanlar aramalı seçimde varsayılan gizlenir. Uygunluk satırı
 * olmayan seçenek "Uygun" sayılmaz, grupsuz sona eklenir (ör. kapsam dışı kayıt).
 */
export function useAvailabilityOptions(
  base: { value: string; label: string }[],
  rows: AvailabilityRow[] | undefined,
): SearchOption[] {
  const { t } = useTranslation();
  const issueText = useIssueText();
  // Yanıt dizi değilse (ör. eski sunucu, test sahtesi) zenginleştirme yapılmaz.
  if (!Array.isArray(rows)) return base;
  const byId = new Map(rows.map((row) => [row.subjectId, row]));
  const enriched = base.map((option) => {
    const row = byId.get(option.value);
    if (!row) return { option, rank: 3 };
    return {
      rank: ORDER[row.availability],
      option: {
        ...option,
        hint:
          row.issues.length > 0
            ? row.issues.map((issue) => issueText(issue, row.subjectType)).join(", ")
            : undefined,
        group: t(`fleet.availability.${row.availability}`),
        tone:
          row.availability === "BLOCKED"
            ? ("error" as const)
            : row.availability === "WARNING" || row.issues.length > 0
              ? ("warning" as const)
              : undefined,
        unavailable: row.availability === "BLOCKED",
      } satisfies SearchOption,
    };
  });
  return enriched
    .map((entry, index) => ({ ...entry, index }))
    .sort((a, b) => a.rank - b.rank || a.index - b.index)
    .map((entry) => entry.option);
}
