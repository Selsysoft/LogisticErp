import { Button, Stack } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { DataTable, QueryState, SectionHeader } from "../finance/common";
import { formatPercent, reportQuery } from "./common";
import { ReportFilterBar, useReportFilters } from "../../components/filters/ReportFilterBar";
import { ExportButtons } from "./components";
import { DriverRow } from "./types";

export function FleetReportPage() {
  const { t } = useTranslation();
  // P11-F1 (R.2): süzgeç durumu URL'de.
  const filters = useReportFilters();
  const { from, to, branchId, companyId } = filters;
  const drivers = useQuery({
    queryKey: ["reports", "drivers", from, to, branchId, companyId],
    queryFn: () =>
      apiGet<DriverRow[]>(`/reports/drivers${reportQuery({ from, to, branchId, companyId })}`),
    enabled: !!from && !!to,
  });

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("reports.drivers.title")}>
        <ReportFilterBar filters={filters} scope="company" />
        <ExportButtons report="DRIVERS" params={{ from, to, branchId }} companyId={companyId} />
        <Button component={RouterLink} to="/fleet/reports">
          {t("reports.action.vehicleCosts")}
        </Button>
      </SectionHeader>
      <QueryState isPending={drivers.isPending} error={drivers.error} />
      {drivers.data && (
        <DataTable
          rows={drivers.data}
          rowKey={(row) => row.driverId}
          columns={[
            { header: t("reports.drivers.driver"), render: (row) => row.driverName },
            {
              header: t("reports.field.shipments"),
              align: "right",
              render: (row) => row.shipments,
            },
            {
              header: t("reports.kpi.delivered"),
              align: "right",
              render: (row) => row.delivered,
            },
            {
              header: t("reports.drivers.onTimeCount"),
              align: "right",
              render: (row) => row.onTime,
            },
            {
              header: t("reports.kpi.onTime"),
              align: "right",
              render: (row) => formatPercent(row.onTimePercent),
            },
          ]}
        />
      )}
    </Stack>
  );
}
