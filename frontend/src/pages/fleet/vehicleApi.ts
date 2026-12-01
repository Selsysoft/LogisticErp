import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../api/client";
import { CLIENT_LIMIT } from "../../components/filters/clientFacets";
import { today } from "../finance/common";
import { Page } from "../finance/types";
import {
  AvailabilityRow,
  Driver,
  DriverAssignment,
  FleetOptions,
  OdometerReading,
  TrackingProvider,
  TrailerAssignment,
  Vehicle,
  VehicleListRow,
} from "./types";

export const VEHICLE_KINDS = ["TRACTOR", "TRUCK", "VAN", "TRAILER"] as const;
export const VEHICLE_OWNERSHIPS = ["OWNED", "LEASED", "SUBCONTRACTED"] as const;
export const VEHICLE_STATUSES = ["ACTIVE", "MAINTENANCE", "OUT_OF_SERVICE"] as const;
export const BODY_TYPES = [
  "TARPAULIN",
  "BOX",
  "REFRIGERATED",
  "FLATBED",
  "LOWBED",
  "TANKER",
  "TIPPER",
  "CONTAINER",
  "OTHER",
] as const;

/** Araç durum etiketi rengi (05 §5 durum sözlüğü; etiket her zaman metin taşır). */
export const VEHICLE_STATUS_COLORS: Record<string, "success" | "warning" | "error" | "default"> = {
  ACTIVE: "success",
  MAINTENANCE: "warning",
  OUT_OF_SERVICE: "error",
};

/**
 * Araç listesi sorgu yolu (P4-UI1b): tek istekte en çok `CLIENT_LIMIT` kayıt; süzgeç ve adetler
 * istemcide. Serbest arama (plaka, marka, şasi…) sunucuda; boş arama gönderilmez.
 */
export function vehicleListPath(search: string, sort = "plate") {
  const params = new URLSearchParams({ page: "0", size: String(CLIENT_LIMIT), sort });
  if (search.trim()) params.set("search", search.trim());
  return `/fleet/vehicles?${params.toString()}`;
}

export function useVehicleList(search: string, sort = "plate") {
  return useQuery({
    queryKey: ["fleet", "vehicles", "all", search, sort],
    queryFn: () => apiGet<Page<VehicleListRow>>(vehicleListPath(search, sort)),
    placeholderData: keepPreviousData,
  });
}

/** "Eksik belge" süzgecinin adresteki değerleri (araç ve sürücü listesi). */
export const DOCS_MISSING = "eksik";
export const DOCS_COMPLETE = "tam";

/** Belge sorunu kodu (`MISSING:K_CERTIFICATE`, `EXPIRED:INSPECTION`); diğer sorunlar sayılmaz. */
export function documentIssues(issues: readonly string[]) {
  return issues.filter((issue) => issue.startsWith("MISSING:") || issue.startsWith("EXPIRED:"));
}

/**
 * Bugünkü uygunluktan kaynak başına belge sorunları (zorunlu belge eksik/süresi dolmuş). Liste
 * ekranındaki "eksik belge" süzgeci ve rozeti bunu kullanır; yanıt iş yeri kapsamıyla süzülür.
 */
export function useDocumentIssues(type: "VEHICLE" | "DRIVER") {
  const day = today();
  return useQuery({
    queryKey: ["fleet", "availability", type, "documents", day],
    queryFn: () =>
      apiGet<AvailabilityRow[]>(`/fleet/availability?type=${type}&from=${day}&to=${day}`),
    select: (rows) => new Map(rows.map((row) => [row.subjectId, documentIssues(row.issues)])),
  });
}

export function useVehicle(id: string) {
  return useQuery({
    queryKey: ["fleet", "vehicles", "detail", id],
    queryFn: () => apiGet<Vehicle>(`/fleet/vehicles/${id}`),
  });
}

/** Etkin takip sağlayıcıları; liste boşsa araç formunda cihaz alanları gizlenir. */
export function useTrackingProviders() {
  return useQuery({
    queryKey: ["fleet", "tracking-providers"],
    queryFn: () => apiGet<TrackingProvider[]>("/fleet/tracking-providers"),
  });
}

/** Nakliye firması seçenekleri: etkin CARRIER/SUPPLIER cariler (`/fleet/options`). */
export function useCarrierOptions() {
  return useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
    select: (options) => options.suppliers,
  });
}

/** Atanabilir sürücüler (kapsam süzgeçli). */
export function useDriverOptions(enabled: boolean) {
  return useQuery({
    queryKey: ["fleet", "drivers", "options"],
    queryFn: () => apiGet<Page<Driver>>("/fleet/drivers?size=200&sort=fullName"),
    select: (page) => page.content,
    enabled,
  });
}

/** Atanabilir dorseler (kapsam süzgeçli). */
export function useTrailerOptions(enabled: boolean) {
  return useQuery({
    queryKey: ["fleet", "vehicles", "trailer-options"],
    queryFn: () => apiGet<Page<Vehicle>>("/fleet/vehicles?kind=TRAILER&size=200&sort=plate"),
    select: (page) => page.content,
    enabled,
  });
}

export function useDriverAssignments(vehicleId: string) {
  return useQuery({
    queryKey: ["fleet", "assignments", "drivers", vehicleId],
    queryFn: () => apiGet<DriverAssignment[]>(`/fleet/vehicles/${vehicleId}/drivers`),
  });
}

export function useTrailerAssignments(vehicleId: string) {
  return useQuery({
    queryKey: ["fleet", "assignments", "trailers", vehicleId],
    queryFn: () => apiGet<TrailerAssignment[]>(`/fleet/vehicles/${vehicleId}/trailers`),
  });
}

export function useOdometerReadings(vehicleId: string, page: number, size: number) {
  return useQuery({
    queryKey: ["fleet", "odometer", vehicleId, page, size],
    queryFn: () =>
      apiGet<Page<OdometerReading>>(
        `/fleet/vehicles/${vehicleId}/odometer-readings?page=${page}&size=${size}`,
      ),
    placeholderData: keepPreviousData,
  });
}
