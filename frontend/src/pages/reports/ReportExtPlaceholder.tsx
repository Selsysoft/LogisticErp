import { Paper } from "@mui/material";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../../components/EmptyState";
import { PageHeader } from "../../components/PageHeader";

export type ReportExtKey =
  "trips" | "customers" | "vehicles" | "fuel" | "maintenance" | "financeExt";

/** P8-F0 iskelet rapor sayfaları için ortak boş durum. */
export function ReportExtPlaceholder({ report }: { report: ReportExtKey }) {
  const { t } = useTranslation();
  return (
    <>
      <PageHeader
        title={t(`reportsExt.${report}.title`)}
        subtitle={t(`reportsExt.${report}.subtitle`)}
        module={t("nav.reports")}
      />
      <Paper sx={{ p: 2 }}>
        <EmptyState title={t("reportsExt.empty")} description={t("reportsExt.emptyHint")} />
      </Paper>
    </>
  );
}
