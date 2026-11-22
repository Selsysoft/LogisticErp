import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { filterApiParams, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { CustomsOptions, DeclarationStatus, Permit } from "./types";

const NEXT: Partial<Record<DeclarationStatus, DeclarationStatus[]>> = {
  DRAFT: ["SUBMITTED", "CANCELLED"],
  SUBMITTED: ["CLEARED", "REJECTED"],
};

/** Beyanın geçebileceği durumlar. */
export function nextDeclarationStatuses(status: DeclarationStatus) {
  return NEXT[status] ?? [];
}

/** Geri alınamayan beyan geçişleri onay ister (P4b-F6). */
export function isDestructiveStatus(status: DeclarationStatus) {
  return status === "CANCELLED" || status === "REJECTED";
}

/** İzin belgesinin bugüne göre kullanılabilirliği (liste süzgeci, P4b-F6). */
export function permitState(permit: Permit, on: string): "AVAILABLE" | "EXHAUSTED" | "EXPIRED" {
  if (permit.validTo < on) return "EXPIRED";
  return permit.used >= permit.quota ? "EXHAUSTED" : "AVAILABLE";
}

export function useCustomsOptions() {
  return useQuery({
    queryKey: ["customs", "options"],
    queryFn: () => apiGet<CustomsOptions>("/customs/options"),
  });
}

export interface ListEmpty {
  title?: string;
  description?: ReactNode;
  action?: ReactNode;
}

/** Boş tablo metni: etkin süzgeç varsa "Süzgece uyan kayıt yok", yoksa sayfanın başlangıç metni. */
export function useListEmpty(config: FacetFilterConfig) {
  const { t } = useTranslation();
  const [search] = useSearchParams();
  const filtered = filterApiParams(search, config).toString() !== "";
  return (start: ListEmpty): ListEmpty =>
    filtered
      ? { title: t("customs.empty.noMatch"), description: t("customs.empty.noMatchHint") }
      : start;
}
