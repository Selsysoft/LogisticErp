import { Box, Typography, useTheme } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { lazy, ReactNode, Suspense } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { SectionBox } from "../../components/SectionBox";
import { useCan } from "../finance/common";
import { formatPercent } from "./common";
import { StatGrid, StatTile } from "./components";

// chart.js ana pakete girmez: grafik bileşeni tembel yüklenir.
const ZtoChart = lazy(() => import("../../zto/components/ZtoChart"));

const MONTHS = 6;
const CHART_HEIGHT = 240;

/** GET /reports/dashboard-charts: mali kısımlar FINANCIAL_VIEW yoksa sunucuda null. */
interface ChartMonth {
  key: string;
  hasData: boolean;
  revenueTl: number | null;
  marginTl: number | null;
}
interface ChartSlice {
  label: string | null;
  revenueTl: number | null;
  other: boolean;
}
interface DashboardChartsData {
  months: ChartMonth[] | null;
  customers: ChartSlice[] | null;
  marginPercent: number | null;
  fillPercent: number | null;
}

function ChartBox({
  title,
  empty,
  children,
}: {
  title: string;
  empty: boolean;
  children: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <SectionBox title={title}>
      {empty ? (
        <Typography variant="body2" color="text.secondary">
          {t("reports.dashboard.charts.empty")}
        </Typography>
      ) : (
        <Suspense fallback={<Box sx={{ height: CHART_HEIGHT }} />}>{children}</Suspense>
      )}
    </SectionBox>
  );
}

/**
 * Ana pano grafikleri (P11-F3, D-27): aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, net kâr %,
 * doluluk %. Tek istek (`/reports/dashboard-charts`): ilk 5 müşteri + Diğer ve aylık noktalar
 * sunucuda hesaplanır. Mali kısımlar FINANCIAL_VIEW yoksa sunucuda null gelir ve çizilmez.
 */
export function DashboardCharts() {
  const { t } = useTranslation();
  const theme = useTheme();
  const canReport = useCan("REPORT_VIEW");
  const canShipment = useCan("SHIPMENT_VIEW");
  const canFinancial = useCan("FINANCIAL_VIEW");
  const allowed = canReport && canShipment;
  const charts = useQuery({
    queryKey: ["reports", "dashboard-charts"],
    queryFn: () => apiGet<DashboardChartsData>("/reports/dashboard-charts"),
    enabled: allowed,
  });

  if (!allowed) {
    return null;
  }
  if (charts.isPending) {
    return (
      <Box component="section" aria-label={t("reports.dashboard.charts.title")} aria-busy="true">
        <Typography role="status" variant="body2" color="text.secondary">
          {t("reports.dashboard.charts.loading")}
        </Typography>
      </Box>
    );
  }
  if (charts.isError) {
    return (
      <Box component="section" aria-label={t("reports.dashboard.charts.title")}>
        <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 700, mb: 1 }}>
          {t("reports.dashboard.charts.title")}
        </Typography>
        <ErrorState error={charts.error} />
      </Box>
    );
  }

  const num = (value: number | null | undefined) => Number(value ?? 0);
  const data = charts.data;
  const showMoney = canFinancial && !!data?.months;
  const monthRows = data?.months ?? [];
  const monthlyEmpty = !monthRows.some((row) => row.hasData);
  const slices = (data?.customers ?? [])
    .map((slice) => ({
      label: slice.other ? t("reports.dashboard.charts.other") : (slice.label ?? ""),
      value: num(slice.revenueTl),
    }))
    .filter((slice) => slice.value > 0);

  const { primary, success, error, warning, info, secondary } = theme.palette;
  const sliceColors = [
    primary.main,
    success.main,
    warning.main,
    info.main,
    secondary.main,
    error.main,
  ];

  return (
    <Box
      component="section"
      aria-label={t("reports.dashboard.charts.title")}
      sx={{ display: "grid", gap: 2 }}
    >
      <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 700 }}>
        {t("reports.dashboard.charts.title")}
      </Typography>
      <StatGrid>
        {showMoney && (
          <StatTile
            label={t("reports.dashboard.charts.netMargin")}
            value={formatPercent(data?.marginPercent ?? null)}
            hint={t("reports.dashboard.charts.lastMonths", { count: MONTHS })}
          />
        )}
        <StatTile
          label={t("reports.dashboard.charts.fill")}
          value={formatPercent(data?.fillPercent ?? null)}
          hint={t("reports.kpi.averageFillHint")}
        />
      </StatGrid>
      {showMoney && (
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" } }}>
          <ChartBox title={t("reports.dashboard.charts.monthlyProfit")} empty={monthlyEmpty}>
            <ZtoChart
              type="bar"
              height={CHART_HEIGHT}
              legend={false}
              valueFormat="n2"
              ariaLabel={t("reports.dashboard.charts.monthlyProfit")}
              data={{
                labels: monthRows.map((row) => row.key),
                datasets: [
                  {
                    label: t("reports.dashboard.charts.profit"),
                    data: monthRows.map((row) => num(row.marginTl)),
                    backgroundColor: monthRows.map((row) =>
                      num(row.marginTl) < 0 ? error.main : success.main,
                    ),
                  },
                ],
              }}
            />
          </ChartBox>
          <ChartBox title={t("reports.dashboard.charts.monthlyRevenue")} empty={monthlyEmpty}>
            <ZtoChart
              type="line"
              height={CHART_HEIGHT}
              legend={false}
              valueFormat="n2"
              ariaLabel={t("reports.dashboard.charts.monthlyRevenue")}
              data={{
                labels: monthRows.map((row) => row.key),
                datasets: [
                  {
                    label: t("reports.dashboard.charts.revenue"),
                    data: monthRows.map((row) => num(row.revenueTl)),
                    borderColor: primary.main,
                    backgroundColor: primary.main,
                  },
                ],
              }}
            />
          </ChartBox>
          <ChartBox title={t("reports.dashboard.charts.distribution")} empty={slices.length === 0}>
            <ZtoChart
              type="doughnut"
              height={CHART_HEIGHT}
              legend="right"
              valueFormat="n2"
              ariaLabel={t("reports.dashboard.charts.distribution")}
              data={{
                labels: slices.map((slice) => slice.label),
                datasets: [
                  {
                    data: slices.map((slice) => slice.value),
                    backgroundColor: slices.map((_, i) => sliceColors[i % sliceColors.length]),
                  },
                ],
              }}
            />
          </ChartBox>
        </Box>
      )}
    </Box>
  );
}
