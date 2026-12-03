import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { apiGet, apiRequest } from "../../api/client";
import { activeCompanies, formDefaultCompanyId, useActiveCompanyId } from "../../auth/companyStore";
import { useAuthStore } from "../../auth/authStore";

/** Şema `AccountingMappingResponse` (DA 13.1): şirket başına kaynak türü → muhasebe hesabı. */
export interface AccountingMapping {
  id: string;
  companyId: string;
  sourceKind: string;
  accountCode: string;
  accountName: string | null;
}

/** Şema `AccountingMappingRequest`. */
export interface AccountingMappingRequest {
  companyId: string;
  sourceKind: string;
  accountCode: string;
  accountName: string | null;
}

/** Şema `AccountingMappingUpdateRequest`. */
export interface AccountingMappingUpdateRequest {
  sourceKind: string;
  accountCode: string;
  accountName: string | null;
}

/** Şema `JournalSummaryResponse`. */
export interface JournalSummary {
  companyId: string;
  from: string;
  to: string;
  voucherCount: number;
  lineCount: number;
  debitTotal: number;
  creditTotal: number;
  balanced: boolean;
  missingKinds: string[];
  warnings: string[];
}

/** Sunucunun bildiği sabit kaynak türleri; gider kalemleri `EXPENSE_<KALEM_KODU>` olur. */
export const FIXED_KINDS = [
  "CUSTOMER_ACCOUNT",
  "SUPPLIER_ACCOUNT",
  "SALES_INVOICE",
  "VAT_OUT",
  "PURCHASE_INVOICE",
  "VAT_IN",
  "OTHER_INCOME",
  "OTHER_EXPENSE",
  "BANK",
  "CASH",
  "CHECK",
] as const;

export const EXPENSE_PREFIX = "EXPENSE_";

/** Türü iki parçaya ayırır: sabit tür ya da gider kalemi kodu. */
export function splitKind(kind: string): { select: string; expenseCode: string } {
  if (kind.startsWith(EXPENSE_PREFIX)) {
    return { select: "EXPENSE", expenseCode: kind.slice(EXPENSE_PREFIX.length) };
  }
  return { select: kind, expenseCode: "" };
}

/** Gider kalemi kodunu tür adına uyarlar (sunucudaki kindPart ile aynı kural). */
export function expenseKind(code: string): string {
  const part = code
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "_");
  return `${EXPENSE_PREFIX}${part || "OTHER"}`;
}

export const mappingsKey = (companyId: string) =>
  ["finance", "accounting", "mappings", companyId] as const;

export function useAccountingMappings(companyId: string) {
  return useQuery({
    queryKey: mappingsKey(companyId),
    queryFn: () =>
      apiGet<AccountingMapping[]>(
        `/finance/accounting/mappings?companyId=${encodeURIComponent(companyId)}`,
      ),
    enabled: companyId !== "",
  });
}

export function useSaveMapping(companyId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: {
      id?: string;
      sourceKind: string;
      accountCode: string;
      accountName: string | null;
    }) =>
      input.id
        ? apiRequest<AccountingMapping>("PUT", `/finance/accounting/mappings/${input.id}`, {
            sourceKind: input.sourceKind,
            accountCode: input.accountCode,
            accountName: input.accountName,
          } satisfies AccountingMappingUpdateRequest)
        : apiRequest<AccountingMapping>("POST", "/finance/accounting/mappings", {
            companyId,
            sourceKind: input.sourceKind,
            accountCode: input.accountCode,
            accountName: input.accountName,
          } satisfies AccountingMappingRequest),
    onSuccess: () => client.invalidateQueries({ queryKey: mappingsKey(companyId) }),
  });
}

export function useDeleteMapping(companyId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/finance/accounting/mappings/${id}`),
    onSuccess: () => client.invalidateQueries({ queryKey: mappingsKey(companyId) }),
  });
}

export function journalQuery(companyId: string, from: string, to: string) {
  return `companyId=${encodeURIComponent(companyId)}&from=${from}&to=${to}`;
}

export function useJournalSummary(companyId: string, from: string, to: string) {
  const ready =
    companyId !== "" && /^\d{4}-\d{2}-\d{2}$/.test(from) && /^\d{4}-\d{2}-\d{2}$/.test(to);
  return useQuery({
    queryKey: ["finance", "accounting", "journal", companyId, from, to],
    queryFn: () =>
      apiGet<JournalSummary>(
        `/finance/accounting/journal/summary?${journalQuery(companyId, from, to)}`,
      ),
    enabled: ready,
  });
}

/** Şirket seçimi: görünür aktif şirketler; varsayılan aktif/varsayılan şirket ya da ilk şirket. */
export function useCompanyChoice() {
  const companies = activeCompanies(useAuthStore((state) => state.me?.companies));
  const all = useAuthStore((state) => state.me?.companies);
  const active = useActiveCompanyId();
  const [chosen, setChosen] = useState<string | null>(null);
  const fallback = formDefaultCompanyId(active, all) ?? companies[0]?.id ?? "";
  return {
    companies,
    companyId: chosen ?? fallback,
    setCompanyId: setChosen,
    multi: companies.length >= 2,
  };
}
