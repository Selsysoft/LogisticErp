import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiGet, apiRequest } from "../../api/client";

export type SubscriptionFrequency = "DAILY" | "WEEKLY" | "MONTHLY";

/** Şema `ReportSubscriptionParams`. */
export interface ReportSubscriptionParams {
  companyId: string | null;
  branchId: string | null;
  periodDays: number | null;
}

/** Şema `ReportSubscriptionResponse`. */
export interface ReportSubscription {
  id: string;
  reportKey: string;
  reportTitle: string;
  params: ReportSubscriptionParams | null;
  format: string;
  frequency: SubscriptionFrequency;
  dayOfWeek: number | null;
  dayOfMonth: number | null;
  hour: number | null;
  active: boolean;
  lastSentAt: string | null;
  deactivatedReason: string | null;
}

/** Şema `SubscribableReportResponse`: yalnız kullanıcının yetkili olduğu raporlar. */
export interface SubscribableReport {
  key: string;
  title: string;
  periodic: boolean;
}

/** Şema `ReportSubscriptionRequest`. */
export interface ReportSubscriptionRequest {
  reportKey: string;
  params: { companyId?: string; branchId?: string; periodDays?: number };
  format: string;
  frequency: SubscriptionFrequency;
  dayOfWeek?: number;
  dayOfMonth?: number;
  hour: number;
  active: boolean;
}

const KEY = ["me", "report-subscriptions"] as const;

export function useSubscriptions() {
  return useQuery({
    queryKey: KEY,
    queryFn: () => apiGet<ReportSubscription[]>("/me/report-subscriptions"),
  });
}

export function useSubscribableReports(enabled: boolean) {
  return useQuery({
    queryKey: [...KEY, "reports"],
    queryFn: () => apiGet<SubscribableReport[]>("/me/report-subscriptions/reports"),
    enabled,
  });
}

export function useSaveSubscription() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: { id?: string; body: ReportSubscriptionRequest }) =>
      input.id
        ? apiRequest<ReportSubscription>("PUT", `/me/report-subscriptions/${input.id}`, input.body)
        : apiRequest<ReportSubscription>("POST", "/me/report-subscriptions", input.body),
    onSuccess: () => client.invalidateQueries({ queryKey: KEY }),
  });
}

export function useDeleteSubscription() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/me/report-subscriptions/${id}`),
    onSuccess: () => client.invalidateQueries({ queryKey: KEY }),
  });
}
