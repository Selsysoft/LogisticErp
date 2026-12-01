import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiDownload, apiGet, apiRequest } from "../../api/client";

export type ReconciliationStatus = "DRAFT" | "SENT" | "AGREED" | "DISAGREED";
export type ReconciliationSide = "DEBIT" | "CREDIT" | "ZERO";

/** Şema `AccountReconciliationResponse` (K8). Bakiye FINANCIAL_VIEW yoksa null. */
export interface AccountReconciliation {
  id: string;
  accountId: string;
  accountCode: string;
  accountName: string;
  companyId: string;
  companyTitle: string;
  asOfDate: string;
  currency: string;
  balance: number | null;
  balanceSide: ReconciliationSide;
  status: ReconciliationStatus;
  sentAt: string | null;
  sentTo: string | null;
  responseNote: string | null;
  respondedAt: string | null;
  respondedBy: string | null;
  createdBy: string | null;
  createdAt: string;
}

export interface CreateAccountReconciliationRequest {
  companyId: string;
  asOfDate?: string;
  currency?: string;
}

const key = (accountId: string) => ["finance", "reconciliations", accountId] as const;

export function useReconciliations(accountId: string | undefined) {
  return useQuery({
    queryKey: key(accountId ?? ""),
    queryFn: () =>
      apiGet<AccountReconciliation[]>(`/finance/accounts/${accountId}/reconciliations`),
    enabled: !!accountId,
  });
}

export function useCreateReconciliation(accountId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateAccountReconciliationRequest) =>
      apiRequest<AccountReconciliation[]>(
        "POST",
        `/finance/accounts/${accountId}/reconciliations`,
        body,
      ),
    onSuccess: () => client.invalidateQueries({ queryKey: key(accountId) }),
  });
}

export function useSendReconciliation(accountId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, email }: { id: string; email?: string }) =>
      apiRequest<AccountReconciliation>("POST", `/finance/reconciliations/${id}/send`, {
        email: email || undefined,
      }),
    onSuccess: () => client.invalidateQueries({ queryKey: key(accountId) }),
  });
}

export function useRespondReconciliation(accountId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      status,
      note,
    }: {
      id: string;
      status: "AGREED" | "DISAGREED";
      note?: string;
    }) =>
      apiRequest<AccountReconciliation>("POST", `/finance/reconciliations/${id}/response`, {
        status,
        note: note || undefined,
      }),
    onSuccess: () => client.invalidateQueries({ queryKey: key(accountId) }),
  });
}

export function downloadReconciliationPdf(row: AccountReconciliation) {
  return apiDownload(`/finance/reconciliations/${row.id}/pdf`, `mutabakat-${row.accountCode}.pdf`);
}

/** Yanıt notu: mutabık değilse zorunlu (sunucu RECONCILIATION_NOTE_REQUIRED). */
export function responseNoteMissing(status: "AGREED" | "DISAGREED", note: string): boolean {
  return status === "DISAGREED" && note.trim() === "";
}

/** Yanıt yalnız gönderilmiş ve henüz yanıtlanmamış kayıtta; gönderim taslakta ve gönderilmişte. */
export function canRespond(row: AccountReconciliation): boolean {
  return row.status === "SENT";
}

export function canSend(row: AccountReconciliation): boolean {
  return row.status === "DRAFT" || row.status === "SENT";
}
