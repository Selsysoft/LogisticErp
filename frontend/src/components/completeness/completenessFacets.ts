import type { TFunction } from "i18next";
import type { ClientFacetField } from "../filters/clientFacets";
import type { FacetFieldDef } from "../filters/FacetFilterBar";
import type { MissingItem } from "./MissingStatusIcon";

/** Ortak "Durum" süzgecinin değerleri: eksik var / tam. */
export const COMPLETENESS_STATUS = { MISSING: "MISSING", COMPLETE: "COMPLETE" } as const;

type Translate = TFunction;
type MissingOf<T> = (row: T) => readonly MissingItem[] | null | undefined;
type KeyOverrides = Partial<Pick<FacetFieldDef, "urlKey" | "apiParam">>;

/** Eksik kodunun Türkçe adı (`completeness.codes.<KOD>`); bilinmeyen kodda kodun kendisi. */
export function missingCodeLabel(t: Translate, code: string): string {
  return t(`completeness.codes.${code}`, { defaultValue: code });
}

/** Kritikler önce, sıra aksi hâlde korunur. */
export function sortMissing(missing: readonly MissingItem[]): MissingItem[] {
  return [...missing].sort(
    (a, b) => Number(b.severity === "CRITICAL") - Number(a.severity === "CRITICAL"),
  );
}

/** "Durum" süzgeç alanı (FacetFilterBar `chips`/`cards`): Eksik var / Tam. */
export function completenessStatusDef(t: Translate, keys: KeyOverrides = {}): FacetFieldDef {
  return {
    field: "completeness",
    urlKey: keys.urlKey ?? "eksik",
    apiParam: keys.apiParam ?? "completeness",
    label: t("completeness.filter.status"),
  };
}

/** "Eksik türü" süzgeç alanı: değerler eksik kodlarıdır. */
export function missingTypeDef(t: Translate, keys: KeyOverrides = {}): FacetFieldDef {
  return {
    field: "missingCode",
    urlKey: keys.urlKey ?? "eksikTuru",
    apiParam: keys.apiParam ?? "missingCode",
    label: t("completeness.filter.type"),
    searchable: true,
  };
}

/** İstemci modu okuyucusu: satırın "Durum" değeri (eksik var / tam). */
export function completenessStatusField<T>(
  missingOf: MissingOf<T>,
  t: Translate,
): ClientFacetField<T> {
  return {
    value: (row) =>
      (missingOf(row)?.length ?? 0) > 0
        ? COMPLETENESS_STATUS.MISSING
        : COMPLETENESS_STATUS.COMPLETE,
    label: (value) =>
      value === COMPLETENESS_STATUS.MISSING
        ? t("completeness.filter.missing")
        : t("completeness.filter.complete"),
    options: [COMPLETENESS_STATUS.MISSING, COMPLETENESS_STATUS.COMPLETE],
  };
}

/** İstemci modu okuyucusu: satırın eksik kodları ("Eksik türü"). */
export function missingTypeField<T>(missingOf: MissingOf<T>, t: Translate): ClientFacetField<T> {
  return {
    value: (row) => (missingOf(row) ?? []).map((item) => item.code),
    label: (code) => missingCodeLabel(t, code),
  };
}
