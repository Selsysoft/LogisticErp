import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import { CLIENT_LIMIT } from "../../../components/filters/clientFacets";
import type { Money, Page } from "../../finance/types";
import type { Vehicle } from "../types";
import type { MaintenanceState } from "./maintenanceRules";

export const SERVICE_TYPES = [
  "PERIODIC_MAINTENANCE",
  "REPAIR",
  "TYRE_SERVICE",
  "BODYWORK",
  "OTHER",
] as const;
export const BREAKDOWN_TYPES = [
  "ENGINE",
  "ELECTRICAL",
  "BRAKE",
  "TYRE",
  "TRANSMISSION",
  "COOLING",
  "ACCIDENT",
  "OTHER",
] as const;
export const BREAKDOWN_LOCATIONS = ["ON_ROAD", "AT_FACILITY"] as const;

/** Şema `ServicePartResponse`. */
export interface ServicePart {
  name: string;
  quantity: number;
  unitPrice: number;
  total: number;
  warrantyUntil: string | null;
  underWarranty: boolean;
}

/** Şema `ServiceRecordResponse`. `money` FINANCIAL_VIEW yoksa null. */
export interface ServiceRecord {
  id: string;
  vehicleId: string;
  plate: string;
  branchId: string;
  companyId: string;
  type: string;
  date: string;
  odometerKm: number;
  previousKm: number | null;
  kmSincePrevious: number | null;
  serviceName: string | null;
  money: Money | null;
  nextDueKm: number | null;
  nextDueKmSuggested: boolean;
  nextDueDate: string | null;
  description: string | null;
  parts: ServicePart[];
  vehicleExpenseId: string | null;
  expenseKind: string | null;
  status: "ACTIVE" | "REVERSED";
  reversedOn: string | null;
  warnings: string[] | null;
}

/** Şema `ServiceSuggestionResponse`. */
export interface ServiceSuggestion {
  previousServiceId: string | null;
  previousDate: string | null;
  previousKm: number | null;
  kmSincePrevious: number | null;
  suggestedNextDueKm: number | null;
  defaultWarrantyUntil: string | null;
}

/** Şema `TyreMountResponse`. */
export interface TyreMount {
  id: string;
  vehicleId: string;
  plate: string;
  mountedOn: string;
  mountKm: number;
  position: string | null;
  removedOn: string | null;
  removeKm: number | null;
  kmUsed: number | null;
  open: boolean;
}

/** Şema `TyreResponse`. */
export interface Tyre {
  id: string;
  branchId: string;
  brand: string;
  size: string;
  serialNo: string | null;
  quantity: number;
  purchasedOn: string | null;
  vehicleExpenseId: string | null;
  note: string | null;
  mounted: boolean;
  currentVehicleId: string | null;
  currentPlate: string | null;
  currentPosition: string | null;
  totalKm: number;
  mounts: TyreMount[];
}

/** Şema `BreakdownResponse`. */
export interface Breakdown {
  id: string;
  branchId: string;
  vehicleId: string;
  plate: string;
  type: string;
  occurredAt: string;
  locationKind: string;
  location: string | null;
  serviceInAt: string | null;
  serviceOutAt: string | null;
  shipmentId: string | null;
  shipmentNumber: string | null;
  description: string | null;
  open: boolean;
  downtimeMinutes: number;
}

/** Şema `MountedTyreResponse`. */
export interface MountedTyre {
  tyreId: string;
  brand: string;
  size: string;
  serialNo: string | null;
  position: string | null;
  mountedOn: string;
  mountKm: number;
  kmUsed: number | null;
}

/** Şema `OpenBreakdownResponse`. */
export interface OpenBreakdown {
  id: string;
  type: string;
  occurredAt: string;
  downtimeMinutes: number;
}

/** Şema `VehicleMaintenanceResponse`. */
export interface VehicleMaintenance {
  vehicleId: string;
  plate: string;
  currentKm: number | null;
  lastServiceId: string | null;
  lastServiceDate: string | null;
  lastServiceKm: number | null;
  kmSinceLastService: number | null;
  nextDueKm: number | null;
  nextDueDate: string | null;
  kmRemaining: number | null;
  daysRemaining: number | null;
  state: MaintenanceState;
  mountedTyres: MountedTyre[];
  tyreUsageKm: number | null;
  openBreakdown: OpenBreakdown | null;
}

const ROOT = "/fleet/maintenance";

function listPath(base: string, search: string, extra: Record<string, string> = {}) {
  const params = new URLSearchParams({ page: "0", size: String(CLIENT_LIMIT), ...extra });
  if (search.trim() !== "") params.set("search", search.trim());
  return `${ROOT}/${base}?${params.toString()}`;
}

export function useServiceList(search: string) {
  return useQuery({
    queryKey: ["fleet", "maintenance", "services", search],
    queryFn: () => apiGet<Page<ServiceRecord>>(listPath("services", search)),
    placeholderData: keepPreviousData,
  });
}

export function useTyreList(search: string) {
  return useQuery({
    queryKey: ["fleet", "maintenance", "tyres", search],
    queryFn: () => apiGet<Page<Tyre>>(listPath("tyres", search)),
    placeholderData: keepPreviousData,
  });
}

export function useBreakdownList(search: string) {
  return useQuery({
    queryKey: ["fleet", "maintenance", "breakdowns", search],
    queryFn: () => apiGet<Page<Breakdown>>(listPath("breakdowns", search)),
    placeholderData: keepPreviousData,
  });
}

/** Yeni servis formu önerisi: araç ve km girilince önceki bakım, sonraki bakım km'si. */
export function useServiceSuggestion(vehicleId: string, odometerKm: number | null, date: string) {
  return useQuery({
    queryKey: ["fleet", "maintenance", "suggestion", vehicleId, odometerKm, date],
    queryFn: () => {
      const params = new URLSearchParams({ vehicleId, odometerKm: String(odometerKm) });
      if (date) params.set("date", date);
      return apiGet<ServiceSuggestion>(`${ROOT}/services/suggestion?${params.toString()}`);
    },
    enabled: vehicleId !== "" && odometerKm !== null,
  });
}

/** Araç kartı göstergeleri: lastik kullanım km'si ve sonraki bakıma kalan km. */
export function useVehicleMaintenance(vehicleId: string) {
  return useQuery({
    queryKey: ["fleet", "maintenance", "vehicle", vehicleId],
    queryFn: () => apiGet<VehicleMaintenance>(`${ROOT}/vehicles/${vehicleId}`),
    retry: false,
  });
}

/** Araç seçenekleri (plaka sırasıyla ilk 200); servis, lastik ve arıza formları ortak kullanır. */
export function useVehicleOptions() {
  return useQuery({
    queryKey: ["fleet", "vehicles", "options"],
    queryFn: () => apiGet<Page<Vehicle>>("/fleet/vehicles?size=200&sort=plate"),
    select: (page) => page.content,
  });
}
