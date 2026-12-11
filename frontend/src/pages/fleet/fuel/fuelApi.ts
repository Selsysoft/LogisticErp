import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import type { Page } from "../../finance/types";

/** Şema `FuelStationResponse`. */
export interface FuelStation {
  id: string;
  name: string;
  brand: string | null;
  city: string | null;
  district: string | null;
  accountId: string | null;
  accountName: string | null;
  discountRate: number | null;
  agreementNote: string | null;
  active: boolean;
  /** DA-20b P5b: ISO iki harf (varsayılan TR). */
  country?: string;
}

/** Şema `FuelStatementLinePreviewResponse`. */
export interface FuelStatementLinePreview {
  lineNo: number;
  plate: string;
  vehicleId: string | null;
  date: string;
  liters: number;
  amount: number;
  error: string | null;
  duplicate: boolean;
  warnings: string[];
}

/** Şema `FuelStatementPreviewResponse`. */
export interface FuelStatementPreview {
  valid: boolean;
  currency: string;
  totalAmount: number;
  totalLiters: number;
  lines: FuelStatementLinePreview[];
}

/** Şema `FuelStatementResponse`. */
export interface FuelStatementSaved {
  id: string;
  lineCount: number;
  totalAmount: number;
  totalLiters: number;
  currency: string;
  warnings: string[];
}

/** Şema `FuelStatementSummaryResponse`. */
export interface FuelStatementSummary {
  id: string;
  stationId: string;
  stationName: string | null;
  branchId: string;
  periodFrom: string;
  periodTo: string;
  totalAmount: number | null;
  currency: string;
  totalLiters: number;
  lineCount: number;
  description: string | null;
}

/** Aramalı istasyon listesi (pasifler yalnız `includeInactive`). */
export function stationPath(search: string, includeInactive: boolean, size: number) {
  const params = new URLSearchParams({ size: String(size) });
  if (search.trim() !== "") params.set("search", search.trim());
  if (includeInactive) params.set("includeInactive", "true");
  return `/fleet/fuel-stations?${params.toString()}`;
}

export function useStationSearch(search: string, enabled = true) {
  return useQuery({
    queryKey: ["fleet", "fuel-stations", "search", search],
    queryFn: () => apiGet<Page<FuelStation>>(stationPath(search, false, 20)),
    placeholderData: keepPreviousData,
    enabled,
  });
}

/** İstasyon listesi ekranı: pasifler dahil ilk 200 kayıt (süzgeç istemcide). */
export function useStationList(search: string) {
  return useQuery({
    queryKey: ["fleet", "fuel-stations", "all", search],
    queryFn: () => apiGet<Page<FuelStation>>(stationPath(search, true, 200)),
    placeholderData: keepPreviousData,
  });
}

/** İstasyonun seçici/etiket metni. */
export function stationLabel(station: Pick<FuelStation, "name" | "brand" | "city">): string {
  const extra = [station.brand, station.city].filter(Boolean).join(" · ");
  return extra ? `${station.name} (${extra})` : station.name;
}

/** Yakıt girişi istasyon seçici: etkin istasyonların ilk 200'ü (ad sırasıyla). */
export function useStationOptions(enabled: boolean) {
  return useQuery({
    queryKey: ["fleet", "fuel-stations", "options"],
    queryFn: () => apiGet<Page<FuelStation>>(stationPath("", false, 200)),
    select: (page) => page.content,
    enabled,
  });
}

/** Etkin yakıt ekstreleri listesi (`GET /fleet/fuel-statements`). */
export function useFuelStatements(stationId?: string) {
  const params = new URLSearchParams({ size: "50" });
  if (stationId) params.set("stationId", stationId);
  return useQuery({
    queryKey: ["fleet", "fuel-statements", stationId ?? ""],
    queryFn: () =>
      apiGet<Page<FuelStatementSummary>>(`/fleet/fuel-statements?${params.toString()}`),
    placeholderData: keepPreviousData,
  });
}
