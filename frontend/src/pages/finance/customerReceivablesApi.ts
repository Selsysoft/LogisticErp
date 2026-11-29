import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import { buildQuery } from "./accountApi";

/**
 * Şema `CustomerReceivableRowResponse` (P9-Z1, ZTO AccountCredits/Index): müşteri carisi × para
 * birimi; canlı alacak kaydı sayısı, alacak/tahsilat toplamı, net alacak, ilk ve son alacak tarihi.
 */
export interface CustomerReceivableRow {
  accountId: string;
  accountCode: string;
  accountName: string;
  currency: string;
  recordCount: number;
  receivableTotal: number;
  collectionTotal: number;
  netAmount: number;
  firstDate: string | null;
  lastDate: string | null;
}

export type CustomerReceivableParams = { branchIds?: string[] };

/** `GET /finance/customer-receivables`; etkin şirket (varsa) ve iş yeri süzgeciyle. */
export function customerReceivablesQuery(
  params: CustomerReceivableParams,
  companyId: string | null,
): string {
  return "/finance/customer-receivables" + buildQuery({ companyId, branchIds: params.branchIds });
}

export function useCustomerReceivables(params: CustomerReceivableParams = {}) {
  const companyId = useActiveCompanyId();
  return useQuery({
    queryKey: ["finance", "customer-receivables", params, companyId] as const,
    queryFn: () => apiGet<CustomerReceivableRow[]>(customerReceivablesQuery(params, companyId)),
    placeholderData: keepPreviousData,
  });
}
