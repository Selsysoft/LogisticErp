import { Button } from "@mui/material";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import type { FacetFilterConfig } from "../../components/filters/FacetFilterBar";

/** Süzgecin adresteki tüm anahtarları (çip, kart, tarih aralığı, serbest arama). */
export function filterUrlKeys(config: FacetFilterConfig): string[] {
  return [
    ...(config.chips ? [config.chips.urlKey] : []),
    ...config.cards.map((card) => card.urlKey),
    ...(config.dateRange ? [config.dateRange.fromKey, config.dateRange.toKey] : []),
    ...(config.extra ?? []).map((extra) => extra.urlKey),
  ];
}

/** Adreste değeri dolu en az bir süzgeç anahtarı var mı. */
export function hasActiveFilter(search: URLSearchParams, config: FacetFilterConfig): boolean {
  return filterUrlKeys(config).some((key) => search.getAll(key).some((value) => value.trim()));
}

/**
 * Liste boş durumu (P4b-F5): süzgeç etkinse "Süzgeçle eşleşen kayıt yok" + "Süzgeci temizle";
 * değilse sayfanın kendi başlığı, açıklaması ve birincil eylemi. `DataTable.empty`'ye verilir.
 */
export function useListEmpty(
  config: FacetFilterConfig,
  initial: { title: string; description?: ReactNode; action?: ReactNode },
) {
  const { t } = useTranslation();
  const [search, setSearch] = useSearchParams();
  if (!hasActiveFilter(search, config)) {
    return initial;
  }
  const clear = () =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      filterUrlKeys(config).forEach((key) => next.delete(key));
      return next;
    });
  return {
    title: t("finance.listing.noMatch"),
    description: t("finance.listing.noMatchHint"),
    action: (
      <Button variant="outlined" onClick={clear}>
        {t("finance.listing.clearFilters")}
      </Button>
    ),
  };
}
