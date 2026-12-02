import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import { CLIENT_LIMIT } from "../../../components/filters/clientFacets";
import { formatAmount } from "../../finance/common";
import type { Page } from "../../finance/types";
import type {
  FixedCost,
  TourSheet,
  VehiclePurchase,
  VehicleTour,
  VehicleTourEntitlement,
  VehicleTourShipment,
} from "./tourTypes";

export const TOURS_PATH = "/fleet/tours";
export const FIXED_COSTS_PATH = "/fleet/fixed-costs";
/** Sorgu anahtarı kökü: tur yazımlarından sonra hepsi tazelenir. */
export const TOURS_KEY = ["fleet", "tours"] as const;
export const FIXED_COSTS_KEY = ["fleet", "fixed-costs"] as const;

/** Tur listesi (istemci süzgeci için tek istekte en çok CLIENT_LIMIT kayıt; arama sunucuda). */
export function useTourList(search: string) {
  return useQuery({
    queryKey: [...TOURS_KEY, "list", search],
    queryFn: () => {
      const params = new URLSearchParams({
        page: "0",
        size: String(CLIENT_LIMIT),
        sort: "startDate,desc",
      });
      if (search.trim() !== "") params.set("search", search.trim());
      return apiGet<Page<VehicleTour>>(`${TOURS_PATH}?${params.toString()}`);
    },
    placeholderData: keepPreviousData,
  });
}

export function useTour(id: string) {
  return useQuery({
    queryKey: [...TOURS_KEY, id],
    queryFn: () => apiGet<VehicleTour>(`${TOURS_PATH}/${id}`),
  });
}

export function useTourSheet(id: string) {
  return useQuery({
    queryKey: [...TOURS_KEY, id, "sheet"],
    queryFn: () => apiGet<TourSheet>(`${TOURS_PATH}/${id}/sheet`),
  });
}

export function useTourEntitlements(id: string) {
  return useQuery({
    queryKey: [...TOURS_KEY, id, "entitlements"],
    queryFn: () => apiGet<VehicleTourEntitlement[]>(`${TOURS_PATH}/${id}/entitlements`),
  });
}

export function useTourCandidates(id: string, enabled: boolean) {
  return useQuery({
    queryKey: [...TOURS_KEY, id, "candidates"],
    queryFn: () => apiGet<VehicleTourShipment[]>(`${TOURS_PATH}/${id}/candidates`),
    enabled,
  });
}

export function useFixedCosts(search: string) {
  return useQuery({
    queryKey: [...FIXED_COSTS_KEY, search],
    queryFn: () => {
      const params = new URLSearchParams();
      if (search.trim() !== "") params.set("search", search.trim());
      const query = params.toString();
      return apiGet<FixedCost[]>(`${FIXED_COSTS_PATH}${query ? `?${query}` : ""}`);
    },
    placeholderData: keepPreviousData,
  });
}

export function useVehiclePurchase(vehicleId: string, enabled: boolean) {
  return useQuery({
    queryKey: [...FIXED_COSTS_KEY, "purchase", vehicleId],
    queryFn: () => apiGet<VehiclePurchase>(`${FIXED_COSTS_PATH}/vehicles/${vehicleId}/purchase`),
    enabled,
  });
}

/** Tutar + para birimi; tutar yoksa (maske) "—". */
export function money(amount: number | null | undefined, currency: string | null | undefined) {
  if (amount === null || amount === undefined) return "—";
  return `${formatAmount(amount)}${currency ? ` ${currency}` : ""}`;
}

const sign = (value: number) => (value > 0 ? "+" : value < 0 ? "-" : "");

/** İşaretli tutar: "+" ya da "-" öneki (depo farkı, şoför hesabı); işaret metindir, renk değil. */
export function signedMoney(
  amount: number | null | undefined,
  currency: string | null | undefined,
) {
  if (amount === null || amount === undefined) return "—";
  return `${sign(amount)}${money(Math.abs(amount), currency)}`;
}

const litersFormat = new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 2 });

/** Sayı (en çok iki hane): "31,56". */
export function plainNumber(value: number | null | undefined) {
  return value === null || value === undefined ? "—" : litersFormat.format(value);
}

/** Litre: "1.053 L" (tam sayı değilse iki hane). */
export function liters(value: number | null | undefined) {
  if (value === null || value === undefined) return "—";
  return `${litersFormat.format(value)} L`;
}

/** İşaretli litre: "-1.120 L" / "+55 L". */
export function signedLiters(value: number | null | undefined) {
  if (value === null || value === undefined) return "—";
  return `${sign(value)}${litersFormat.format(Math.abs(value))} L`;
}

/** Ondalık giriş metni (virgül → nokta) sayıya; boş null. */
export function numberOrNull(text: string): number | null {
  const trimmed = text.trim().replace(",", ".");
  if (trimmed === "") return null;
  const value = Number(trimmed);
  return Number.isFinite(value) ? value : null;
}
