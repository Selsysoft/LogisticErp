import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../api/client";
import { useCan } from "./common";
import { useDebouncedValue } from "./fundApi";

/** Şema `RiskLimitCheckResponse` (K7): tek kapsamın (toplam / şirket) risk limiti kontrolü. */
export interface RiskLimitCheck {
  scope: "TOTAL" | "COMPANY";
  companyId: string | null;
  /** FINANCIAL_VIEW yoksa tutarlar null. */
  limit: number | null;
  currentBalance: number | null;
  projected: number | null;
  excess: number | null;
  exceeded: boolean;
}

/** Şema `RiskLimitSummaryResponse` (K7): GET /finance/accounts/{id}/risk ve `riskWarning` alanı. */
export interface RiskLimitSummary {
  accountId: string;
  companyId: string | null;
  currency: string;
  amount: number | null;
  limited: boolean;
  exceeded: boolean;
  rateMissing: boolean;
  missingCurrencies: string[];
  checks: RiskLimitCheck[];
  approvalId: string | null;
}

/** Tutar yazarken her tuşta istek atılmasın. */
export const RISK_DEBOUNCE_MS = 400;

export function riskPath(
  accountId: string,
  companyId: string | null | undefined,
  amount: string | null | undefined,
  currency: string | null | undefined,
): string {
  const params = new URLSearchParams();
  if (companyId) params.set("companyId", companyId);
  if (amount) params.set("amount", amount);
  if (currency) params.set("currency", currency);
  const query = params.toString();
  return `/finance/accounts/${encodeURIComponent(accountId)}/risk${query ? `?${query}` : ""}`;
}

/**
 * Müşteri + şirket seçilince risk özeti; tutar girilince (debounce) yeniden sorulur. Yetkisizse
 * ya da müşteri/şirket yoksa sorgu atılmaz.
 */
export function useRiskSummary(
  accountId: string | null | undefined,
  companyId: string | null | undefined,
  amount: string | null | undefined,
  currency: string | null | undefined,
) {
  const canFinance = useCan("FINANCE_VIEW");
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const allowed = canFinance || canDispatch || canInvoice;
  const debounced = useDebouncedValue(amount ?? "", RISK_DEBOUNCE_MS);
  return useQuery({
    queryKey: ["finance", "risk", accountId, companyId, debounced, currency],
    queryFn: () => apiGet<RiskLimitSummary>(riskPath(accountId!, companyId, debounced, currency)),
    enabled: allowed && !!accountId && !!companyId,
    retry: false,
  });
}

/** Gösterilecek bir şey var mı: limit tanımlıysa ve (aşım ya da kur eksiği) varsa. */
export function hasRiskNotice(summary: RiskLimitSummary | null | undefined): boolean {
  return !!summary && summary.limited && (summary.exceeded || summary.rateMissing);
}

/** Aşan kontrol: şirket kapsamı varsa o, yoksa ilk aşan. */
export function exceededCheck(summary: RiskLimitSummary): RiskLimitCheck | undefined {
  const exceeded = summary.checks.filter((check) => check.exceeded);
  return exceeded.find((check) => check.scope === "COMPANY") ?? exceeded[0];
}
