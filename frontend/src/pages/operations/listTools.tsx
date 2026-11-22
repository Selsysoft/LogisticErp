import { Button } from "@mui/material";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { DateField } from "../../components/DateField";
import type { FacetFilterConfig } from "../../components/filters/FacetFilterBar";

/** Süzgeç tanımının adresteki tüm anahtarları (çip, kart, tarih aralığı, ek arama). */
export function filterUrlKeys(config: FacetFilterConfig): string[] {
  return [
    ...(config.chips ? [config.chips.urlKey] : []),
    ...config.cards.map((card) => card.urlKey),
    ...(config.dateRange ? [config.dateRange.fromKey, config.dateRange.toKey] : []),
    ...(config.extra ?? []).map((extra) => extra.urlKey),
  ];
}

export interface EmptyContent {
  title?: string;
  description?: ReactNode;
  action?: ReactNode;
}

/**
 * Liste boş durumu (P4b-F1): süzgeç etkinse "Bu süzgece uyan kayıt yok" + "Temizle", değilse
 * sayfanın kendi açıklaması ve birincil eylemi. `DataTable.empty` olarak verilir.
 */
export function useListEmpty(config: FacetFilterConfig, extraKeys: string[] = []) {
  const { t } = useTranslation();
  const [search, setSearch] = useSearchParams();
  const keys = [...filterUrlKeys(config), ...extraKeys];
  const filtered = keys.some((key) => search.getAll(key).some((value) => value.trim() !== ""));
  const clear = () =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      keys.forEach((key) => next.delete(key));
      (config.resetKeys ?? []).forEach((key) => next.delete(key));
      return next;
    });
  return (base: EmptyContent): EmptyContent =>
    filtered
      ? {
          title: t("operations.lists.emptyFiltered"),
          description: t("operations.lists.emptyFilteredHint"),
          action: (
            <Button variant="outlined" onClick={clear}>
              {t("common.filters.clear")}
            </Button>
          ),
        }
      : base;
}

/**
 * Adrese bağlı tarih aralığı (P4b-F1): değer `fromKey`/`toKey` anahtarlarında; anahtar yoksa
 * varsayılan aralık geçerlidir ve alanlarda görünür. Alan silinince varsayılana dönülür.
 */
export function useUrlDateRange(
  fromKey: string,
  toKey: string,
  defaults: { from: string; to: string },
) {
  const [search, setSearch] = useSearchParams();
  const from = search.get(fromKey) || defaults.from;
  const to = search.get(toKey) || defaults.to;
  const set = (key: string, value: string) =>
    setSearch(
      (previous) => {
        const next = new URLSearchParams(previous);
        if (value) next.set(key, value);
        else next.delete(key);
        return next;
      },
      { replace: true },
    );
  return {
    from,
    to,
    setFrom: (value: string) => set(fromKey, value),
    setTo: (value: string) => set(toKey, value),
  };
}

/** `useUrlDateRange` için iki tarih alanı (GG.AA.YYYY, değer ISO). */
export function DateRangeFields({
  idPrefix,
  range,
}: {
  idPrefix: string;
  range: ReturnType<typeof useUrlDateRange>;
}) {
  const { t } = useTranslation();
  return (
    <>
      <DateField
        id={`${idPrefix}-baslangic`}
        size="small"
        label={t("finance.field.from")}
        value={range.from}
        max={range.to}
        onChange={range.setFrom}
        sx={{ width: 180 }}
      />
      <DateField
        id={`${idPrefix}-bitis`}
        size="small"
        label={t("finance.field.to")}
        value={range.to}
        min={range.from}
        onChange={range.setTo}
        sx={{ width: 180 }}
      />
    </>
  );
}
