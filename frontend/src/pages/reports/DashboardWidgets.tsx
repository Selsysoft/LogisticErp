import { Box, Link, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { ComponentProps, ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { formatAmount, useCan } from "../finance/common";
import { formatPercent, formatTotals } from "./common";
import { StatGrid, StatTile } from "./components";
import { Dashboard } from "./types";

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box>
      <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 700, mb: 1 }}>
        {title}
      </Typography>
      <StatGrid>{children}</StatGrid>
    </Box>
  );
}

/**
 * Tıklanabilir gösterge kutucuğu (P4b-F1): ilgili süzgeçli listeye gider. `StatTile` olduğu gibi
 * kullanılır (reports/components F5'te); bağlantı kutucuğun tamamını sarar, adı kutucuk metnidir.
 */
function LinkedTile({ to, ...tile }: ComponentProps<typeof StatTile> & { to: string | null }) {
  if (!to) {
    // Hedef sayfaya izin yoksa kutucuk bağlantısız kalır (403 sayfasına götürmez).
    return <StatTile {...tile} />;
  }
  return (
    <Link
      component={RouterLink}
      to={to}
      underline="none"
      color="inherit"
      sx={{
        display: "block",
        borderRadius: 3,
        "&:hover .MuiCard-root, &:focus-visible .MuiCard-root": { borderColor: "primary.main" },
      }}
    >
      <StatTile {...tile} />
    </Link>
  );
}

/** Sunucu yalnız kullanıcının yetkili olduğu bölümleri doldurur. */
export function DashboardWidgets() {
  const { t } = useTranslation();
  const canReports = useCan("REPORT_VIEW");
  const dashboard = useQuery({
    queryKey: ["reports", "dashboard"],
    queryFn: () => apiGet<Dashboard>("/reports/dashboard"),
  });
  if (dashboard.isError) {
    return <ErrorState error={dashboard.error} />;
  }
  const data = dashboard.data;
  if (!data) {
    return null;
  }
  const kpi = data.operations?.lastThirtyDays;
  return (
    <Stack spacing={3}>
      {data.operations && kpi && (
        <Section title={t("reports.dashboard.operations")}>
          <LinkedTile
            to="/operations?asama=IN_TRANSIT"
            label={t("reports.dashboard.inTransit")}
            value={String(data.operations.inTransit)}
          />
          <LinkedTile
            to="/operations?asama=DELIVERED"
            label={t("reports.dashboard.waitingInvoice")}
            value={String(data.operations.waitingInvoice)}
          />
          <LinkedTile
            to={canReports ? "/reports/operations" : null}
            label={t("reports.kpi.onTime")}
            value={formatPercent(kpi.onTimePercent)}
            hint={t("reports.dashboard.lastThirtyDays")}
          />
          <LinkedTile
            to={canReports ? "/reports/operations" : null}
            label={t("reports.kpi.averageFreight")}
            value={kpi.averageFreightTl === null ? "—" : `${formatAmount(kpi.averageFreightTl)} TL`}
            hint={t("reports.dashboard.lastThirtyDays")}
          />
        </Section>
      )}
      {data.finance && (
        <Section title={t("reports.dashboard.finance")}>
          <LinkedTile
            to="/finance/plans"
            label={t("reports.dashboard.overduePayments")}
            value={formatTotals(data.finance.overdue)}
          />
          <LinkedTile
            to="/finance/plans"
            label={t("reports.dashboard.dueThisWeek")}
            value={formatTotals(data.finance.dueThisWeek)}
          />
          <LinkedTile
            to="/finance/plans"
            label={t("reports.dashboard.pendingApproval")}
            value={String(data.finance.pendingApproval)}
          />
          {/* LIMITED kullanıcıda position null gelir (§4.16): net pozisyon kutucukları çizilmez. */}
          {data.finance.position?.map((row) => (
            <StatTile
              key={row.currency}
              label={t("reports.dashboard.netPosition", { currency: row.currency })}
              value={formatAmount(row.net)}
            />
          ))}
        </Section>
      )}
      {data.fleet && (
        <Section title={t("reports.dashboard.fleet")}>
          <LinkedTile
            to="/fleet"
            label={t("reports.dashboard.overdueReminders")}
            value={String(data.fleet.overdueReminders)}
          />
          <LinkedTile
            to="/fleet"
            label={t("reports.dashboard.upcomingReminders")}
            value={String(data.fleet.upcomingReminders)}
          />
        </Section>
      )}
      {data.customs && (
        <Section title={t("reports.dashboard.customs")}>
          <LinkedTile
            to="/customs/transits"
            label={t("reports.dashboard.openTransits")}
            value={String(data.customs.openTransits)}
          />
          <LinkedTile
            to="/customs/transits"
            label={t("reports.dashboard.overdueTransits")}
            value={String(data.customs.overdueTransits)}
          />
        </Section>
      )}
    </Stack>
  );
}
