import {
  Alert,
  Box,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { SectionBox } from "../../components/SectionBox";
import { formatAmount, formatDate, QueryState } from "../finance/common";
import {
  pick,
  type ProfitAmount,
  type ProfitCurrency,
  type ProfitDetail,
  type ProfitDetailLine,
  type ProfitSectionKey,
} from "./profitDetailTypes";

const P = "operations.profitTab";
const D = "operations.profitDetail";

function money(value: number | null, currency: ProfitCurrency) {
  if (value === null) return "—";
  return currency === "USD" ? `${formatAmount(value)} $` : `${formatAmount(value)} TL`;
}

function negate(amount: ProfitAmount): ProfitAmount {
  return {
    tl: amount.tl === null ? null : -amount.tl,
    usd: amount.usd === null ? null : -amount.usd,
  };
}

/**
 * Kârlılık özeti + maliyet ve hak ediş detayı (2026-12-04). Başlıktaki anahtar USD (varsayılan) /
 * TL; USD'de her kalem kendi gününün kuruyla (USD girilen kalem kendi tutarıyla), gelir fatura ya
 * da sefer açılış gününün kuruyla çevrilir. Özet, panel ve sefer giderleri tablosu aynı anda
 * değişir.
 *
 * DA-22 (tek kaynak): özet Gider = Şoför hak edişi + Turun sabit payları + Sefer giderleri
 * (sunucunun bölüm toplamları); sağ panel yalnız hak ediş ve sabit pay ayrıntısı; alttaki tablo yalnız
 * sefer giderleri grubunun kalemleri (toplamı özetteki "Sefer giderleri" ile aynı). Aynı tutar
 * iki yerde sayılmaz.
 */
export function ProfitOverview({
  shipmentId,
  operationActions,
  tourNo,
}: {
  shipmentId: string;
  /** Sefer giderleri başlığındaki düğmeler (ör. "Yakıt ekle"). */
  operationActions?: ReactNode;
  tourNo?: string | null;
}) {
  const { t } = useTranslation();
  const [currency, setCurrency] = useState<ProfitCurrency>("USD");
  const detail = useQuery({
    queryKey: ["shipment", "profit-detail", shipmentId],
    queryFn: () => apiGet<ProfitDetail>(`/shipment/shipments/${shipmentId}/profit/detail`),
  });
  const toggle = (
    <ToggleButtonGroup
      size="small"
      exclusive
      value={currency}
      onChange={(_, next: ProfitCurrency | null) => next && setCurrency(next)}
      aria-label={t(`${D}.currency`)}
    >
      <ToggleButton value="USD">USD</ToggleButton>
      <ToggleButton value="TL">TL</ToggleButton>
    </ToggleButtonGroup>
  );
  const operations = detail.data?.groups.find((group) => group.key === "OPERATION");
  return (
    <Stack spacing={3}>
      <SectionBox title={t(`${D}.title`)} tone="primary" actions={toggle}>
        <QueryState isPending={detail.isPending} error={detail.error} />
        {detail.data && <Body data={detail.data} currency={currency} />}
      </SectionBox>
      <SectionBox
        title={
          tourNo
            ? `${t(`${D}.operationsTitle`)} · ${t(`${D}.operationsTour`, { no: tourNo })}`
            : t(`${D}.operationsTitle`)
        }
        actions={operationActions}
      >
        {detail.data && (
          <OperationsTable
            lines={operations?.lines ?? []}
            total={operations?.total ?? null}
            currency={currency}
          />
        )}
      </SectionBox>
    </Stack>
  );
}

function useKindLabel() {
  const { t } = useTranslation();
  return (kind: string) =>
    t(`operations.costKind.${kind}`, { defaultValue: t(`${D}.kind.${kind}`, kind) });
}

function Body({ data, currency }: { data: ProfitDetail; currency: ProfitCurrency }) {
  const { t } = useTranslation();
  const kindLabel = useKindLabel();
  const zero: ProfitAmount = { tl: 0, usd: 0 };
  const section = (key: ProfitSectionKey) =>
    data.sections.find((row) => row.kind === key)?.amount ?? zero;
  const rows: { key: string; label: string; amount: ProfitAmount; strong?: boolean }[] = [
    {
      key: "revenue",
      label: `${t(`${D}.revenue`)}${data.invoiced ? "" : ` (${t("operations.field.estimated")})`}`,
      amount: data.revenue,
      strong: true,
    },
    ...(["DRIVER", "FIXED", "OPERATION"] as const).map((key) => ({
      key,
      label: t(`${D}.section.${key}`),
      amount: negate(section(key)),
    })),
    { key: "cost", label: t(`${D}.cost`), amount: negate(data.cost), strong: true },
    { key: "margin", label: t(`${D}.margin`), amount: data.margin, strong: true },
  ];
  const percent = currency === "USD" ? data.marginPercentUsd : data.marginPercentTl;
  const panelGroups = data.groups.filter((group) => group.key !== "OPERATION");
  const revenueLines = data.revenueLines ?? [];
  return (
    <Stack spacing={2}>
      {currency === "USD" && data.usdMissing > 0 && (
        <Alert severity="warning">{t(`${D}.usdMissing`, { count: data.usdMissing })}</Alert>
      )}
      <Box
        sx={(theme) => ({
          display: "grid",
          gap: 3,
          alignItems: "start",
          gridTemplateColumns: "minmax(0, 1fr)",
          [theme.breakpoints.up("lg")]: { gridTemplateColumns: "minmax(0, 5fr) minmax(0, 6fr)" },
        })}
      >
        <Box>
          <Table size="small" aria-label={t(`${D}.title`)}>
            <TableBody>
              {rows.map((row) => {
                // Net kâr/zarar ilk bakışta: büyük, kalın, işaretine göre yeşil/kırmızı.
                const margin = row.key === "margin";
                const value = pick(row.amount, currency);
                const sign = value === null ? 0 : Math.sign(Number(value));
                return (
                  <TableRow
                    key={row.key}
                    sx={margin ? { backgroundColor: "background.default" } : undefined}
                  >
                    <TableCell
                      sx={{
                        fontWeight: row.strong ? 700 : undefined,
                        fontSize: margin ? 15 : undefined,
                      }}
                    >
                      {row.label}
                    </TableCell>
                    <TableCell
                      align="right"
                      sx={{
                        fontWeight: row.strong ? 700 : undefined,
                        fontSize: margin ? 16 : undefined,
                        fontVariantNumeric: "tabular-nums",
                        color: margin
                          ? sign < 0
                            ? "error.main"
                            : sign > 0
                              ? "success.main"
                              : undefined
                          : undefined,
                      }}
                    >
                      {money(value, currency)}
                    </TableCell>
                  </TableRow>
                );
              })}
              {percent !== null && (
                <TableRow>
                  <TableCell>{t("operations.field.marginPercent")}</TableCell>
                  <TableCell align="right">%{formatAmount(percent)}</TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
            {currency === "USD"
              ? t(`${D}.usdNote`, {
                  date: formatDate(data.revenueDate),
                  rate: data.revenueUsdRate === null ? "—" : formatAmount(data.revenueUsdRate),
                })
              : t(`${P}.basisNote`)}
          </Typography>
        </Box>
        <DetailPanel
          groups={panelGroups}
          revenueLines={revenueLines}
          revenue={data.revenue}
          currency={currency}
          kindLabel={kindLabel}
        />
      </Box>
    </Stack>
  );
}

/** DA-22: yalnız sefer giderleri grubunun kalemleri; toplam özetteki "Sefer giderleri"dir. */
function OperationsTable({
  lines,
  total,
  currency,
}: {
  lines: ProfitDetailLine[];
  total: ProfitAmount | null;
  currency: ProfitCurrency;
}) {
  const { t } = useTranslation();
  const kindLabel = useKindLabel();
  if (lines.length === 0) {
    return (
      <Typography variant="body2" color="text.secondary">
        {t(`${D}.operationsEmpty`)}
      </Typography>
    );
  }
  const sourceOf = (line: ProfitDetailLine) =>
    t(`${D}.source.${line.source ?? line.kind}`, { defaultValue: "—" });
  return (
    <Box sx={{ overflowX: "auto" }}>
      <Table size="small" aria-label={t(`${D}.operationsTitle`)}>
        <TableHead>
          <TableRow>
            <TableCell>{t(`${D}.column.date`)}</TableCell>
            <TableCell>{t(`${D}.column.kind`)}</TableCell>
            <TableCell>{t(`${D}.column.description`)}</TableCell>
            <TableCell>{t(`${D}.column.source`)}</TableCell>
            <TableCell align="right">{t(`${D}.column.original`)}</TableCell>
            <TableCell align="right">
              {t(`${D}.column.amount`, { currency: currency === "USD" ? "USD" : "TL" })}
            </TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {lines.map((line, i) => (
            <TableRow key={line.sourceId ?? `${line.kind}-${i}`}>
              <TableCell sx={{ whiteSpace: "nowrap" }}>
                {line.date ? formatDate(line.date) : "—"}
              </TableCell>
              <TableCell>{kindLabel(line.kind)}</TableCell>
              <TableCell>{line.label?.trim() ? line.label : "—"}</TableCell>
              <TableCell>{sourceOf(line)}</TableCell>
              <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                {line.originalAmount !== null && line.currency
                  ? `${formatAmount(line.originalAmount)} ${line.currency}`
                  : "—"}
              </TableCell>
              <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                {money(pick(line.amount, currency), currency)}
              </TableCell>
            </TableRow>
          ))}
          {total && (
            <TableRow>
              <TableCell colSpan={5} sx={{ fontWeight: 600 }}>
                {t(`${D}.operationsTotal`)}
              </TableCell>
              <TableCell align="right" sx={{ fontWeight: 600, whiteSpace: "nowrap" }}>
                {money(pick(total, currency), currency)}
              </TableCell>
            </TableRow>
          )}
        </TableBody>
      </Table>
    </Box>
  );
}

function DetailPanel({
  groups,
  revenueLines,
  revenue,
  currency,
  kindLabel,
}: {
  groups: ProfitDetail["groups"];
  revenueLines: ProfitDetailLine[];
  revenue: ProfitAmount;
  currency: ProfitCurrency;
  kindLabel: (kind: string) => string;
}) {
  const { t } = useTranslation();
  const lineLabel = (line: ProfitDetailLine) => {
    const base = line.label?.trim() ? line.label : kindLabel(line.kind);
    return line.info ? `↳ ${base}` : base;
  };
  return (
    <Box
      component="section"
      aria-labelledby="kar-detay-baslik"
      sx={{ border: 1, borderColor: "divider", borderRadius: 1, p: 2 }}
    >
      <Typography id="kar-detay-baslik" variant="subtitle1" component="h3" sx={{ mb: 1 }}>
        {t(`${D}.panelTitle`)}
      </Typography>
      {groups.length === 0 && revenueLines.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          {t(`${D}.empty`)}
        </Typography>
      ) : (
        <Table size="small" aria-label={t(`${D}.panelTitle`)}>
          <TableBody>
            {revenueLines.length > 0 && (
              <GroupRows
                key="REVENUE"
                title={t(`${D}.group.REVENUE`)}
                lines={revenueLines}
                total={revenue}
                currency={currency}
                lineLabel={lineLabel}
              />
            )}
            {groups.map((group) => (
              <GroupRows
                key={group.key}
                title={t(`${D}.group.${group.key}`)}
                lines={group.lines}
                total={group.total}
                currency={currency}
                lineLabel={lineLabel}
              />
            ))}
          </TableBody>
        </Table>
      )}
    </Box>
  );
}

function GroupRows({
  title,
  lines,
  total,
  currency,
  lineLabel,
}: {
  title: string;
  lines: ProfitDetailLine[];
  total: ProfitAmount;
  currency: ProfitCurrency;
  lineLabel: (line: ProfitDetailLine) => string;
}) {
  const { t } = useTranslation();
  return (
    <>
      <TableRow sx={{ bgcolor: "action.hover" }}>
        <TableCell sx={{ fontWeight: 600 }}>{title}</TableCell>
        <TableCell align="right" sx={{ fontWeight: 600 }}>
          {money(pick(total, currency), currency)}
        </TableCell>
      </TableRow>
      {lines.map((line, i) => (
        <TableRow key={`${line.kind}-${i}`}>
          <TableCell
            sx={{
              pl: line.info ? 5 : 3,
              color: line.info ? "text.secondary" : undefined,
              fontStyle: line.info ? "italic" : undefined,
            }}
          >
            {lineLabel(line)}
            <Typography variant="caption" color="text.secondary" component="div">
              {[
                line.date ? formatDate(line.date) : null,
                line.currency && line.currency !== "TRY" && line.originalAmount !== null
                  ? `${formatAmount(line.originalAmount)} ${line.currency}`
                  : null,
                currency === "USD" && line.usdRate !== null
                  ? t("operations.profitDetail.rate", { rate: formatAmount(line.usdRate) })
                  : null,
                line.info ? t("operations.profitDetail.infoOnly") : null,
              ]
                .filter(Boolean)
                .join(" · ")}
            </Typography>
          </TableCell>
          <TableCell
            align="right"
            sx={{ color: line.info ? "text.secondary" : undefined, whiteSpace: "nowrap" }}
          >
            {money(pick(line.amount, currency), currency)}
          </TableCell>
        </TableRow>
      ))}
    </>
  );
}
