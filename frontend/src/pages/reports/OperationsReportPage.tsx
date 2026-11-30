import { Alert, Stack } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { formatAmount, QueryState, SectionHeader } from "../finance/common";
import { formatPercent, reportQuery } from "./common";
import { ReportFilterBar, useReportFilters } from "../../components/filters/ReportFilterBar";
import { StatGrid, StatTile } from "./components";
import { KpiReport } from "./types";

export function OperationsReportPage() {
  const { t } = useTranslation();
  // P11-F1 (R.2): süzgeç durumu URL'de.
  const filters = useReportFilters();
  const { from, to, branchId, companyId } = filters;
  const kpi = useQuery({
    queryKey: ["reports", "kpi", from, to, branchId, companyId],
    queryFn: () =>
      apiGet<KpiReport>(`/reports/kpi${reportQuery({ from, to, branchId, companyId })}`),
    enabled: !!from && !!to,
  });

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("reports.tabs.operations")}>
        <ReportFilterBar filters={filters} scope="company" />
      </SectionHeader>
      <QueryState isPending={kpi.isPending} error={kpi.error} />
      {kpi.data && (
        <StatGrid>
          <StatTile label={t("reports.kpi.shipments")} value={String(kpi.data.shipments)} />
          <StatTile label={t("reports.kpi.delivered")} value={String(kpi.data.delivered)} />
          <StatTile
            label={t("reports.kpi.onTime")}
            value={formatPercent(kpi.data.onTimePercent)}
            hint={t("reports.kpi.onTimeHint", {
              onTime: kpi.data.onTime,
              delivered: kpi.data.delivered,
            })}
          />
          <StatTile label={t("reports.kpi.cancelled")} value={String(kpi.data.cancelled)} />
          <StatTile
            label={t("reports.kpi.averageFreight")}
            value={
              kpi.data.averageFreightTl === null
                ? "—"
                : `${formatAmount(kpi.data.averageFreightTl)} TL`
            }
          />
          <StatTile
            label={t("reports.kpi.averageFill")}
            value={formatPercent(kpi.data.averageFillPercent)}
            hint={t("reports.kpi.averageFillHint")}
          />
        </StatGrid>
      )}
      <Alert severity="info">{t("reports.kpiNote")}</Alert>
    </Stack>
  );
}
