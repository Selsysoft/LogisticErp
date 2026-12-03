import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import type { Money } from "../../finance/types";

export const POLICY_TYPES = [
  "TRAFFIC_INSURANCE",
  "CASCO",
  "CMR_INSURANCE",
  "MTV",
  "INSPECTION",
] as const;
/** Sigorta şirketi istenen türler (MTV ve muayene istemez). */
export const INSURANCE_TYPES: readonly string[] = ["TRAFFIC_INSURANCE", "CASCO", "CMR_INSURANCE"];
export type PolicyType = (typeof POLICY_TYPES)[number];

/** Şema `VehiclePolicyResponse`. `money`/`tlAmount` FINANCIAL_VIEW yoksa null. */
export interface VehiclePolicy {
  id: string;
  companyId: string;
  branchId: string;
  vehicleId: string;
  plate: string;
  type: PolicyType;
  policyNo: string | null;
  insurerName: string | null;
  supplierAccountId: string | null;
  startDate: string;
  endDate: string;
  money: Money | null;
  tlAmount: number | null;
  paymentDate: string;
  description: string | null;
  status: "ACTIVE" | "REVERSED";
  terminatedOn: string | null;
  reversedOn: string | null;
  vehicleExpenseId: string | null;
  complianceDocumentId: string | null;
}

/** Şema `PolicyAllocationResponse` (12 ay tablosu). Tutarlar FINANCIAL_VIEW yoksa null. */
export interface PolicyAllocation {
  vehicleId: string;
  year: number;
  months: { month: number; amount: number | null }[];
  policies: {
    policyId: string;
    policyNo: string | null;
    type: PolicyType;
    startDate: string;
    endDate: string;
    terminatedOn: string | null;
    tlAmount: number | null;
    allocatedInYear: number | null;
    remainingAmount: number | null;
    remainingFrom: string | null;
    remainingTo: string | null;
  }[];
  total: number | null;
  remainingTotal: number | null;
}

export function useVehiclePolicies(vehicleId: string) {
  return useQuery({
    queryKey: ["fleet", "policies", vehicleId],
    queryFn: () => apiGet<VehiclePolicy[]>(`/fleet/vehicles/${vehicleId}/policies`),
  });
}

export function usePolicyAllocation(vehicleId: string, year: number) {
  return useQuery({
    queryKey: ["fleet", "policies", vehicleId, "allocation", year],
    queryFn: () =>
      apiGet<PolicyAllocation>(`/fleet/vehicles/${vehicleId}/policy-allocation?year=${year}`),
  });
}
