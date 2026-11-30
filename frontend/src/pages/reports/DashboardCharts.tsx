import { Box, Typography, useTheme } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { lazy, ReactNode, Suspense } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { SectionBox } from "../../components/SectionBox";
import { useCan } from "../finance/common";
import { formatPercent, reportQuery } from "./common";
import { StatGrid, StatTile } from "./components";
import { KpiReport } from "./types";

// chart.js ana pakete girmez: grafik bileşeni tembel yüklenir.
const ZtoChart = lazy(() => import("../../zto/components/ZtoChart"));

const MONTHS = 6;
const TOP_CUSTOMERS = 5;
const CHART_HEIGHT = 240;

/** /reports/profit-tonnage satırı; yalnız grafiğin okuduğu alanlar. */
interface TonnageRow {
  key: string;
  label: string;
  revenueTl: number | null;
  costTl: number | null;
  marginTl: number | null;
}
interface TonnageReport {
  rows: TonnageRow[];
  revenueTl: number | null;
  marginTl: number | null;
  marginPercent: number | null;
}

function pad(value: number) {
  return String(value).padStart(2, "0");
}

function iso(date: Date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** Son 6 takvim ayı (bu ay dahil): aralık ve "YYYY-MM" anahtarları. */
export function lastMonths(today: Date) {
  const keys: string[] = [];
  for (let i = MONTHS - 1; i >= 0; i--) {
    const d = new Date(today.getFullYear(), today.getMonth() - i, 1);
    keys.push(`${d.getFullYear()}-${pad(d.getMonth() + 1)}`);
  }
  const first = new Date(today.getFullYear(), today.getMonth() - (MONTHS - 1), 1);
  return { keys, from: iso(first), to: iso(today) };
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
 * Ana pano grafikleri (P11-F3): aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, net kâr %, doluluk %.
 * Rakamlar mevcut rapor uçlarından gelir. Mali grafikler FINANCIAL_VIEW yoksa hiç istenmez/çizilmez
 * (sunucu zaten null maskeler).
 */
export function DashboardCharts() {
  const { t } = useTranslation();
  const theme = useTheme();
  const canReport = useCan("REPORT_VIEW");
  const canShipment = useCan("SHIPMENT_VIEW");
  const canFinancial = useCan("FINANCIAL_VIEW");
  const allowed = canReport && canShipment;
  const showMoney = allowed && canFinancial;
  const range = lastMonths(new Date());

  const profit = (group: "MONTH" | "CUSTOMER") =>
    apiGet<TonnageReport>(
      `/reports/profit-tonnage${reportQuery({ group, from: range.from, to: range.to })}`,
    );
  const monthly = useQuery({
    queryKey: ["reports", "dashboard-charts", "month", range.from, range.to],
    queryFn: () => profit("MONTH"),
    enabled: showMoney,
  });
  const customers = useQuery({
    queryKey: ["reports", "dashboard-charts", "customer", range.from, range.to],
    queryFn: () => profit("CUSTOMER"),
    enabled: showMoney,
  });
  const kpi = useQuery({
    queryKey: ["reports", "dashboard-charts", "kpi", range.from, range.to],
    queryFn: () =>
      apiGet<KpiReport>(`/reports/kpi${reportQuery({ from: range.from, to: range.to })}`),
    enabled: allowed,
  });

  if (!allowed) {
    return null;
  }

  const num = (value: number | null | undefined) => Number(value ?? 0);
  const byMonth = new Map((monthly.data?.rows ?? []).map((row) => [row.key, row]));
  const monthRows = range.keys.map((key) => byMonth.get(key));
  const monthlyEmpty = !monthRows.some((row) => row);

  const sorted = [...(customers.data?.rows ?? [])].sort(
    (a, b) => num(b.revenueTl) - num(a.revenueTl),
  );
  const rest = sorted.slice(TOP_CUSTOMERS).reduce((sum, row) => sum + num(row.revenueTl), 0);
  const slices = [
    ...sorted
      .slice(0, TOP_CUSTOMERS)
      .map((row) => ({ label: row.label, value: num(row.revenueTl) })),
    ...(rest > 0 ? [{ label: t("reports.dashboard.charts.other"), value: rest }] : []),
  ].filter((slice) => slice.value > 0);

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
            value={formatPercent(monthly.data?.marginPercent ?? null)}
            hint={t("reports.dashboard.charts.lastMonths", { count: MONTHS })}
          />
        )}
        <StatTile
          label={t("reports.dashboard.charts.fill")}
          value={formatPercent(kpi.data?.averageFillPercent ?? null)}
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
                labels: range.keys,
                datasets: [
                  {
                    label: t("reports.dashboard.charts.profit"),
                    data: monthRows.map((row) => num(row?.marginTl)),
                    backgroundColor: monthRows.map((row) =>
                      num(row?.marginTl) < 0 ? error.main : success.main,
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
                labels: range.keys,
                datasets: [
                  {
                    label: t("reports.dashboard.charts.revenue"),
                    data: monthRows.map((row) => num(row?.revenueTl)),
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
