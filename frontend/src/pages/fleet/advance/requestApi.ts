import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import { useCan } from "../../finance/common";
import type { AdvanceEvent, AdvanceRequest, AdvanceSetting, LeaveRequest } from "./types";

/**
 * Ofis avans/izin talebi sorguları (P4b-F3a). Anahtarlar `["fleet", …]` altında: talep eylemleri ve
 * ⋮ diyalogları `["fleet"]`'i tazeler, böylece sürücü listesindeki bekleyen talep simgeleri de yenilenir.
 */
export const requestKeys = {
  advances: ["fleet", "advance-requests"] as const,
  driverAdvances: (driverId: string) => ["fleet", "advance-requests", "driver", driverId] as const,
  events: (id: string) => ["fleet", "advance-requests", "events", id] as const,
  settings: ["fleet", "advance-settings"] as const,
  leaves: ["fleet", "leave-requests"] as const,
  driverLeaves: (driverId: string) => ["fleet", "leave-requests", "driver", driverId] as const,
};

/**
 * Talep eylem izinleri (B2a/B2b uç kuralları):
 * - avans okuma FLEET_EDIT | FINANCE_APPROVE | FINANCE_PAYMENT_CREATE; izin okuma FLEET_VIEW;
 * - ilet ve talep kaydı FLEET_EDIT; onay FINANCE_APPROVE; öde/doğrudan öde FINANCE_PAYMENT_CREATE;
 * - SUBMITTED'ı yönetici ya da finans reddeder, SENT_TO_FINANCE/APPROVED'ı yalnız finans;
 * - izin onay/ret FLEET_EDIT.
 */
export function useRequestAccess() {
  const fleetView = useCan("FLEET_VIEW");
  const fleetEdit = useCan("FLEET_EDIT");
  const approve = useCan("FINANCE_APPROVE");
  const pay = useCan("FINANCE_PAYMENT_CREATE");
  return {
    readAdvances: fleetEdit || approve || pay,
    readLeaves: fleetView,
    fleetEdit,
    approve,
    pay,
  };
}

export type RequestAccess = ReturnType<typeof useRequestAccess>;

export type AdvanceAction = "forward" | "approve" | "reject" | "pay" | "directPay";

/** Satırda görünen avans eylemleri (durum × izin); sunucu kuralının ekrandaki karşılığı. */
export function advanceActions(row: AdvanceRequest, access: RequestAccess): AdvanceAction[] {
  const actions: AdvanceAction[] = [];
  switch (row.status) {
    case "SUBMITTED":
      if (access.fleetEdit) actions.push("forward");
      if (access.approve) actions.push("approve");
      if (access.pay) actions.push("directPay");
      if (access.fleetEdit || access.approve) actions.push("reject");
      break;
    case "SENT_TO_FINANCE":
      if (access.approve) actions.push("approve");
      if (access.pay) actions.push("directPay");
      if (access.approve) actions.push("reject");
      break;
    case "APPROVED":
      if (access.pay) actions.push("pay");
      if (access.approve) actions.push("reject");
      break;
    default:
      break;
  }
  return actions;
}

export type LeaveAction = "approve" | "reject";

export function leaveActions(row: LeaveRequest, access: RequestAccess): LeaveAction[] {
  if (!access.fleetEdit) return [];
  if (row.status === "SUBMITTED") return ["approve", "reject"];
  if (row.status === "APPROVED") return ["reject"];
  return [];
}

export function useDriverAdvanceRequests(driverId: string, enabled = true) {
  return useQuery({
    queryKey: requestKeys.driverAdvances(driverId),
    queryFn: () => apiGet<AdvanceRequest[]>(`/fleet/drivers/${driverId}/advance-requests`),
    enabled,
  });
}

export function useDriverLeaveRequests(driverId: string, enabled = true) {
  return useQuery({
    queryKey: requestKeys.driverLeaves(driverId),
    queryFn: () => apiGet<LeaveRequest[]>(`/fleet/drivers/${driverId}/leave-requests`),
    enabled,
  });
}

export function useAdvanceEvents(id: string) {
  return useQuery({
    queryKey: requestKeys.events(id),
    queryFn: () => apiGet<AdvanceEvent[]>(`/fleet/advance-requests/${id}/events`),
  });
}

/** Doğrudan ödeme eşikleri (FLEET_VIEW | FINANCE_VIEW okur; yoksa ipucu gösterilmez). */
export function useAdvanceSettings() {
  const fleetView = useCan("FLEET_VIEW");
  const financeView = useCan("FINANCE_VIEW");
  return useQuery({
    queryKey: requestKeys.settings,
    queryFn: () => apiGet<AdvanceSetting[]>("/fleet/advance-settings"),
    enabled: fleetView || financeView,
  });
}
