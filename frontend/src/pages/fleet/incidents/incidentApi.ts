import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import { CLIENT_LIMIT } from "../../../components/filters/clientFacets";
import type { Money, Page } from "../../finance/types";

export const INCIDENT_TYPES = [
  "TRAFFIC_FINE",
  "TOLL_EVASION",
  "FUEL_FINE",
  "ACCIDENT",
  "DAMAGE",
] as const;
export const INCIDENT_PAYERS = ["SUPPLIER", "FUND", "DRIVER"] as const;

/** Dosya sahibi türü (`IncidentFilePolicy.OWNER_TYPE`). */
export const INCIDENT_OWNER = "FLEET_INCIDENT";

/** Şema `FleetIncidentResponse`. `money` ve `driverShare` FINANCIAL_VIEW yoksa null. */
export interface FleetIncident {
  id: string;
  type: string;
  date: string;
  location: string | null;
  vehicleId: string;
  plate: string;
  driverId: string | null;
  driverName: string | null;
  money: Money | null;
  discountDeadline: string | null;
  discountDueSoon: boolean;
  paid: boolean;
  paidOn: string | null;
  documentNo: string | null;
  description: string | null;
  companyId: string;
  branchId: string;
  vehicleExpenseId: string | null;
  expenseKind: string | null;
  driverShareId: string | null;
  driverShare: Money | null;
  status: "ACTIVE" | "REVERSED";
  reversedOn: string | null;
}

/** Şema `FleetIncidentDriverSuggestionResponse`. */
export interface FleetIncidentDriverSuggestion {
  vehicleId: string;
  date: string;
  driverId: string | null;
  driverName: string | null;
  assignmentId: string | null;
  validFrom: string | null;
  validTo: string | null;
}

export function useIncidentList(search: string) {
  return useQuery({
    queryKey: ["fleet", "incidents", "list", search],
    queryFn: () => {
      const params = new URLSearchParams({ page: "0", size: String(CLIENT_LIMIT) });
      if (search.trim() !== "") params.set("search", search.trim());
      return apiGet<Page<FleetIncident>>(`/fleet/incidents?${params.toString()}`);
    },
    placeholderData: keepPreviousData,
  });
}

/** O tarihteki araç–sürücü eşlemesinden sürücü önerisi (araç ve tarih doluyken). */
export function useDriverSuggestion(vehicleId: string, date: string) {
  return useQuery({
    queryKey: ["fleet", "incidents", "suggest-driver", vehicleId, date],
    queryFn: () =>
      apiGet<FleetIncidentDriverSuggestion>(
        `/fleet/incidents/suggest-driver?vehicleId=${vehicleId}&date=${date}`,
      ),
    enabled: vehicleId !== "" && date !== "",
  });
}
