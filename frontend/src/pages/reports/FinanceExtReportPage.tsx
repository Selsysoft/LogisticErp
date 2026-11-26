import { ExtReportView } from "./ext/ExtReportView";
import { FINANCE_EXT_REPORTS } from "./financeExt/financeExtReportDefs";

export function FinanceExtReportPage() {
  return <ExtReportView tab="financeExt" defs={FINANCE_EXT_REPORTS} />;
}
