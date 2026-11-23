import { Paper } from "@mui/material";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../../components/EmptyState";
import { PageHeader } from "../../components/PageHeader";

/** P7-F0 iskelet sayfası: başlık + boş durum. Kart sahipleri kendi sayfasında bunu değiştirir. */
export function FleetEmptyPage({
  title,
  subtitle,
  empty,
  emptyHint,
}: {
  title: string;
  subtitle: string;
  empty: string;
  emptyHint: string;
}) {
  const { t } = useTranslation();
  return (
    <>
      <PageHeader title={title} subtitle={subtitle} module={t("nav.fleet")} />
      <Paper sx={{ p: 2 }}>
        <EmptyState title={empty} description={emptyHint} />
      </Paper>
    </>
  );
}
