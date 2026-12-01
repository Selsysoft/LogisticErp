import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import type { AlertFacet, AlertList, AlertSummary } from "./alertTypes";

/** Zil sayacı yoklama aralığı (5 dk) ve pencere odağında yenileme. */
export const ALERT_POLL_MS = 5 * 60 * 1000;

export function useAlertSummary(enabled = true) {
  return useQuery({
    queryKey: ["alerts", "summary"],
    queryFn: () => apiGet<AlertSummary>("/alerts/summary"),
    enabled,
    refetchInterval: ALERT_POLL_MS,
    refetchOnWindowFocus: true,
  });
}

export function useAlertList(params: URLSearchParams, enabled = true) {
  const query = params.toString();
  return useQuery({
    queryKey: ["alerts", "list", query],
    queryFn: () => apiGet<AlertList>(`/alerts${query ? `?${query}` : ""}`),
    enabled,
  });
}

export function fetchAlertFacets(params: URLSearchParams) {
  const query = params.toString();
  return apiGet<AlertFacet[]>(`/alerts/facets${query ? `?${query}` : ""}`);
}
