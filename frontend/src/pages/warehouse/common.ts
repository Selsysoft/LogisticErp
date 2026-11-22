import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { filterApiParams, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { Bin, StockItem, Warehouse, WarehouseOptions } from "./types";

export const CUSTOMS_COLORS = {
  NONE: "default",
  UNDER_BOND: "warning",
  CLEARED: "success",
} as const;

export const HANDLING_KINDS = ["UNLOADING", "LOADING", "LABELING", "PICKING", "OTHER"];
export const STORAGE_BASES = ["PALLET_DAY", "M2_DAY", "UNIT_DAY"];

/** Çıkış ve sevk için kullanılabilir mi: antrepo rejimindeki mal gümrük işlemini bekler. */
export function canIssue(status: string) {
  return status !== "UNDER_BOND";
}

/** Sözleşmenin bugüne göre geçerliliği (liste süzgeci, P4b-F6). */
export function contractState(
  contract: { startDate: string; endDate: string },
  on: string,
): "ACTIVE" | "UPCOMING" | "EXPIRED" {
  if (contract.startDate > on) return "UPCOMING";
  return contract.endDate < on ? "EXPIRED" : "ACTIVE";
}

export function useWarehouses() {
  return useQuery({
    queryKey: ["warehouse", "warehouses"],
    queryFn: () => apiGet<Warehouse[]>("/warehouse/warehouses"),
  });
}

export function useBins() {
  return useQuery({
    queryKey: ["warehouse", "bins"],
    queryFn: () => apiGet<Bin[]>("/warehouse/bins"),
  });
}

export function useStockItems() {
  return useQuery({
    queryKey: ["warehouse", "items"],
    queryFn: () => apiGet<StockItem[]>("/warehouse/items"),
  });
}

export function useWarehouseOptions() {
  return useQuery({
    queryKey: ["warehouse", "options"],
    queryFn: () => apiGet<WarehouseOptions>("/warehouse/options"),
  });
}

export interface ListEmpty {
  title?: string;
  description?: ReactNode;
  action?: ReactNode;
}

/**
 * Boş tablo metni (P4b-F6): adreste etkin süzgeç varsa "Süzgece uyan kayıt yok", yoksa sayfanın
 * başlangıç metni ve birincil eylemi (`start`). `extraKeys` bar dışındaki süzgeç anahtarlarıdır.
 */
export function useListEmpty(config: FacetFilterConfig, extraKeys: string[] = []) {
  const { t } = useTranslation();
  const [search] = useSearchParams();
  const filtered =
    filterApiParams(search, config).toString() !== "" || extraKeys.some((key) => search.get(key));
  return (start: ListEmpty): ListEmpty =>
    filtered
      ? { title: t("warehouse.empty.noMatch"), description: t("warehouse.empty.noMatchHint") }
      : start;
}
