import { Paper } from "@mui/material";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../../components/EmptyState";
import { PageHeader } from "../../components/PageHeader";

/** P8-F0 iskelet sayfaları için ortak boş durum: `ns` = salary | payroll | perDiem. */
export function PayrollPlaceholder({ ns }: { ns: "salary" | "payroll" | "perDiem" }) {
  const { t } = useTranslation();
  return (
    <>
      <PageHeader
        title={t(`${ns}.title`)}
        subtitle={t(`${ns}.subtitle`)}
        module={t("nav.personnel")}
      />
      <Paper sx={{ p: 2 }}>
        <EmptyState title={t(`${ns}.empty`)} description={t(`${ns}.emptyHint`)} />
      </Paper>
    </>
  );
}
