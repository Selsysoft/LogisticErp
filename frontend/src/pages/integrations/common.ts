import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { filterApiParams, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { EDocumentCandidate, IntegrationOptions } from "./types";

/** Kaynağa göre seçilebilen e-belge türleri. Müşterinin mükellefiyeti kullanıcı tarafından seçilir. */
export function kindsFor(sourceType: EDocumentCandidate["sourceType"]) {
  return sourceType === "WAYBILL" ? ["EIRSALIYE"] : ["EFATURA", "EARSIV"];
}

export function useIntegrationOptions() {
  return useQuery({
    queryKey: ["integration", "options"],
    queryFn: () => apiGet<IntegrationOptions>("/integration/options"),
  });
}

export interface ListEmpty {
  title?: string;
  description?: ReactNode;
  action?: ReactNode;
}

/**
 * Boş tablo metni (P4b-F6): etkin süzgeç varsa "Süzgece uyan kayıt yok", yoksa sayfanın başlangıç
 * metni. `extraKeys` bar dışında adreste tutulan arama anahtarlarıdır (ör. tek arama alanlı listeler).
 */
export function useListEmpty(config: FacetFilterConfig | null, extraKeys: string[] = []) {
  const { t } = useTranslation();
  const [search] = useSearchParams();
  const filtered =
    (config !== null && filterApiParams(search, config).toString() !== "") ||
    extraKeys.some((key) => search.get(key));
  return (start: ListEmpty): ListEmpty =>
    filtered
      ? { title: t("integrations.empty.noMatch"), description: t("integrations.empty.noMatchHint") }
      : start;
}

/** Türkçe büyük/küçük harf duyarsız metin araması (tek arama alanlı küçük listeler). */
export function matchesSearch(text: string, term: string | null) {
  const needle = (term ?? "").toLocaleLowerCase("tr-TR").trim();
  return needle === "" || text.toLocaleLowerCase("tr-TR").includes(needle);
}
