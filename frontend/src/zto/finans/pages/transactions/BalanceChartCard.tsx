import type { Chart, ChartData, ChartOptions, Plugin, TooltipItem } from "chart.js";
import { Suspense, useMemo } from "react";
import { useTranslation } from "react-i18next";
import type { AccountTransactionRow } from "../../../../pages/finance/types";
import { ZtoChartLazy, formatN2, type ZtoChartType } from "../../../components";
import {
  balanceTick,
  lastBalanceSeries,
  pointColor,
  splitBySign,
  yBounds,
  type BalancePoint,
} from "./balanceChartLogic";

const COL_GREEN = "#1db954";
const COL_ORANGE = "#f39c12";
const HUGE = 1e15;

const GREEN_DOT = { background: COL_GREEN };
const ORANGE_DOT = { background: COL_ORANGE };
const HINT = { color: "#9aa3af", border: "none", background: "none", fontSize: 9 };
const HINT_ICON = { fontSize: 7 };

/** ZTO `bcZoneBg`: sıfırın üstü açık yeşil, altı açık turuncu zemin. */
const zoneBgPlugin: Plugin<"line"> = {
  id: "bcZoneBg",
  beforeDatasetsDraw(chart: Chart<"line">) {
    const { ctx, scales } = chart;
    const y = scales.y;
    const x = scales.x;
    if (!y || !x) return;
    const band = (y0: number, y1: number, color: string) => {
      const p0 = Math.max(y.top, Math.min(y.bottom, y.getPixelForValue(y0)));
      const p1 = Math.max(y.top, Math.min(y.bottom, y.getPixelForValue(y1)));
      const top = Math.min(p0, p1);
      const h = Math.abs(p0 - p1);
      if (h < 1) return;
      ctx.save();
      ctx.fillStyle = color;
      ctx.fillRect(x.left, top, x.right - x.left, h);
      ctx.restore();
    };
    band(HUGE, 0, "rgba(29,185,84,0.05)");
    band(0, -HUGE, "rgba(243,156,18,0.05)");
  },
};

/** ZTO `bcFill`: çizgi ile sıfır arası, bölgesine göre yeşil/turuncu dolgu. */
function fillPlugin(values: readonly number[]): Plugin<"line"> {
  return {
    id: "bcFill",
    beforeDatasetsDraw(chart: Chart<"line">) {
      const { ctx, scales } = chart;
      const y = scales.y;
      const x = scales.x;
      if (!y || !x || values.length < 2) return;
      const clampY = (v: number) => Math.min(y.bottom, Math.max(y.top, v));
      const pts = values.map((v, i) => ({ x: x.getPixelForValue(i), y: y.getPixelForValue(v) }));
      const zeroY = clampY(y.getPixelForValue(0));
      const zones = [
        { y0: HUGE, y1: 0, color: "rgba(29,185,84,0.15)" },
        { y0: 0, y1: -HUGE, color: "rgba(243,156,18,0.13)" },
      ];
      for (const zone of zones) {
        const p0 = clampY(y.getPixelForValue(zone.y0));
        const p1 = clampY(y.getPixelForValue(zone.y1));
        const top = Math.min(p0, p1);
        const h = Math.abs(p0 - p1);
        if (h < 1) continue;
        ctx.save();
        ctx.beginPath();
        ctx.rect(x.left, top, x.right - x.left, h);
        ctx.clip();
        ctx.beginPath();
        ctx.moveTo(pts[0].x, clampY(pts[0].y));
        for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i].x, clampY(pts[i].y));
        ctx.lineTo(pts[pts.length - 1].x, zeroY);
        ctx.lineTo(pts[0].x, zeroY);
        ctx.closePath();
        ctx.fillStyle = zone.color;
        ctx.fill();
        ctx.restore();
      }
    },
  };
}

/** ZTO `bcCrosshair`: ipucu açıkken kesik dikey çizgi. */
const crosshairPlugin: Plugin<"line"> = {
  id: "bcCrosshair",
  afterDraw(chart: Chart<"line">) {
    const active = chart.tooltip?.getActiveElements() ?? [];
    if (active.length === 0) return;
    const xPos = chart.tooltip?.caretX;
    if (xPos == null) return;
    const { ctx, scales } = chart;
    ctx.save();
    ctx.beginPath();
    ctx.moveTo(xPos, scales.y.top);
    ctx.lineTo(xPos, scales.y.bottom);
    ctx.lineWidth = 1;
    ctx.setLineDash([4, 3]);
    ctx.strokeStyle = "rgba(0,0,0,0.22)";
    ctx.stroke();
    ctx.restore();
  },
};

export type BalanceChartCardProps = {
  /** Sekmedeki satırlar (sunucu sırası: en yeni önce). */
  rows: readonly AccountTransactionRow[];
  balances: ReadonlyMap<string, number>;
};

/**
 * "Son 30 Hareket - Bakiye Grafiği" kartı (ZTO Transactions.cshtml:1179-1199, transactions.js
 * `renderBalanceChart` :667-897): son 30 hareketin yürüyen bakiyesi; ≥ 0 yeşil ("Borçlu Durumda"),
 * < 0 turuncu ("Alacaklı Durumda"), nokta rengi işlem türü, sağ eksen K/M kısaltmalı, ipucunda tür ve
 * tutar. Stiller account-transactions.css (.erp-chart-*).
 */
export function BalanceChartCard({ rows, balances }: BalanceChartCardProps) {
  const { t } = useTranslation("ztoFinans");
  const c = (key: string) => t(`transactions.table.balanceChart.${key}`);
  const points = useMemo(() => lastBalanceSeries(rows, balances).points, [rows, balances]);

  const { data, options, plugins } = useMemo(() => {
    const values = points.map((p) => p.balance);
    const { positive, negative } = splitBySign(values);
    const colors = points.map((p) => pointColor(p.kind));
    const pointsOf = (series: Array<number | null>) => ({
      colors: colors.map((col, i) => (series[i] != null ? col : "transparent")),
      radius: series.map((v) => (v != null ? 4 : 0)),
    });
    const green = pointsOf(positive);
    const orange = pointsOf(negative);
    const dataset = (
      label: string,
      series: Array<number | null>,
      color: string,
      pts: { colors: string[]; radius: number[] },
    ) => ({
      label,
      data: series,
      borderColor: color,
      borderWidth: 2.5,
      tension: 0.4,
      pointRadius: pts.radius,
      pointHoverRadius: 6,
      pointBackgroundColor: pts.colors,
      pointBorderColor: pts.colors,
      pointBorderWidth: 2,
      fill: false,
      spanGaps: false,
    });
    const chartData: ChartData<"line", Array<number | null>, string> = {
      labels: points.map((p) => p.label),
      datasets: [
        dataset(c("debtor"), positive, COL_GREEN, green),
        dataset(c("creditor"), negative, COL_ORANGE, orange),
      ],
    };
    const bounds = yBounds(values);
    const n2 = (v: number) => formatN2(v);
    const point = (index: number): BalancePoint | undefined => points[index];
    const chartOptions: ChartOptions<"line"> = {
      responsive: true,
      maintainAspectRatio: false,
      animation: { duration: 400 },
      interaction: { mode: "index", intersect: false },
      layout: { padding: { top: 4, right: 4, bottom: 0, left: 2 } },
      plugins: {
        legend: { display: false },
        tooltip: {
          backgroundColor: "rgba(20,20,20,0.88)",
          titleColor: "#bbb",
          bodyColor: "#fff",
          borderColor: "rgba(255,255,255,0.12)",
          borderWidth: 1,
          padding: 9,
          displayColors: false,
          filter: (item: TooltipItem<"line">) => item.parsed.y != null,
          callbacks: {
            title: (items: TooltipItem<"line">[]) => items[0]?.label ?? "",
            label: (item: TooltipItem<"line">) => {
              // İki dizide de olan geçiş noktası bir kez yazılır (ilk dolu dizi).
              const first = item.chart.data.datasets.findIndex(
                (ds) => ds.data[item.dataIndex] != null,
              );
              return item.datasetIndex === first
                ? `${c("balance")}: ${n2(item.parsed.y ?? 0)}`
                : "";
            },
            afterBody: (items: TooltipItem<"line">[]) => {
              const p = items[0] ? point(items[0].dataIndex) : undefined;
              if (!p) return [];
              return [
                `${c("type")}: ${t(`transactions.kind.${p.kind}`)}`,
                `${c("amount")}: ${p.amount ? n2(p.amount) : "-"}`,
              ];
            },
          },
        },
      },
      scales: {
        x: {
          display: true,
          grid: { display: false },
          ticks: {
            color: "#9aa3af",
            font: { size: 9 },
            maxTicksLimit: 5,
            autoSkip: true,
            maxRotation: 0,
          },
          border: { display: false },
        },
        y: {
          display: true,
          position: "right",
          min: bounds.min,
          max: bounds.max,
          grid: { color: "rgba(0,0,0,0.06)" },
          ticks: {
            color: "#9aa3af",
            font: { size: 9 },
            maxTicksLimit: 5,
            callback: (value: string | number) => balanceTick(Number(value)),
          },
          border: { display: false },
        },
      },
    };
    return {
      data: chartData,
      options: chartOptions,
      plugins: [zoneBgPlugin, fillPlugin(values), crosshairPlugin],
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps -- c, t'den türer
  }, [points, t]);

  return (
    <div className="erp-chart-card mt-3">
      <div className="erp-chart-header">
        <div className="erp-chart-title">
          <i className="fas fa-chart-line" aria-hidden="true" />
          <span>{c("title")}</span>
        </div>
        <div className="erp-chart-legend">
          <span className="erp-legend-item">
            <span className="dot" style={GREEN_DOT} />
            {c("debtor")}
          </span>
          <span className="erp-legend-item">
            <span className="dot" style={ORANGE_DOT} />
            {c("creditor")}
          </span>
          <span className="erp-legend-item" style={HINT}>
            <i className="fas fa-circle" style={HINT_ICON} aria-hidden="true" /> {c("pointHint")}
          </span>
        </div>
      </div>
      <div className="erp-chart-body">
        <Suspense fallback={null}>
          <ZtoChartLazy
            type="line"
            data={data}
            // ZtoChartLazy genel tipi (ZtoChartType) kaybeder; çizgi grafiği seçenekleri tek türlüdür.
            options={options as unknown as ChartOptions<ZtoChartType>}
            plugins={plugins as unknown as Plugin<ZtoChartType>[]}
            legend={false}
            colorize={false}
            className="h-100"
            ariaLabel={c("aria")}
          />
        </Suspense>
      </div>
    </div>
  );
}
