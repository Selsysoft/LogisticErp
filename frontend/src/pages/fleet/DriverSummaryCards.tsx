import { Box, ButtonBase, Paper, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { formatAmount, formatDate, useCan } from "../finance/common";
import type { DriverEarnings, DriverEarningsLine } from "../selfservice/types";

type Amount = Exclude<keyof DriverEarningsLine, "currency">;

interface CardDef {
  key: Amount;
  /** Tıklayınca "Döküm" sekmesinin süzüleceği tür; yoksa kart tıklanmaz. */
  ledgerType?: string;
  /** Maaş kartları yalnız PAYROLL_VIEW ile görünür. */
  payroll?: boolean;
}

export const SUMMARY_CARDS: readonly CardDef[] = [
  { key: "officialSalary", payroll: true },
  { key: "cashSalary", payroll: true },
  { key: "deductions", payroll: true },
  { key: "paid", payroll: true },
  { key: "remaining", payroll: true },
  { key: "perDiem", ledgerType: "PER_DIEM" },
  { key: "bonus", ledgerType: "BONUS" },
  { key: "advancesPaid", ledgerType: "DRIVER_ADVANCE" },
  { key: "openAdvance", ledgerType: "DRIVER_ADVANCE" },
  { key: "openDebt" },
  { key: "other" },
];

function amountText(lines: DriverEarningsLine[], key: Amount) {
  return lines.map((line) => `${formatAmount(line[key])} ${line.currency}`).join(" · ") || "—";
}

/**
 * Sürücü çekmecesi dönem özeti (P8-F4): `GET /fleet/drivers/{id}/summary`. Karta tıklayınca
 * "Döküm" sekmesi o türe süzülür; maaş kartları yalnız PAYROLL_VIEW ile gösterilir.
 */
export function DriverSummaryCards({
  driverId,
  onSelectType,
}: {
  driverId: string;
  onSelectType: (type: string) => void;
}) {
  const { t } = useTranslation();
  const canPayroll = useCan("PAYROLL_VIEW");
  const summary = useQuery({
    queryKey: ["fleet", "drivers", "earnings-summary", driverId],
    queryFn: () => apiGet<DriverEarnings>(`/fleet/drivers/${driverId}/summary`),
  });
  const data = summary.data;
  if (!data || !Array.isArray(data.lines)) return null;
  const cards = SUMMARY_CARDS.filter((card) => canPayroll || !card.payroll);
  return (
    <Box component="section" aria-label={t("driverSelf.summaryCards.title")} sx={{ mb: 2 }}>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        {t("driverSelf.summaryCards.title")} ·{" "}
        {t("driverSelf.summaryCards.period", {
          from: formatDate(data.from),
          to: formatDate(data.to),
        })}
      </Typography>
      {data.lines.length === 0 ? (
        <Typography color="text.secondary">{t("driverSelf.summaryCards.empty")}</Typography>
      ) : (
        <Box
          sx={{
            display: "grid",
            gap: 1,
            gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(3, 1fr)" },
          }}
        >
          {cards.map((card) => {
            const label = t(`driverSelf.earnings.${card.key}`);
            const body = (
              <>
                <Typography variant="body2" color="text.secondary">
                  {label}
                </Typography>
                <Typography
                  variant="subtitle1"
                  sx={{ fontVariantNumeric: "tabular-nums", overflowWrap: "anywhere" }}
                >
                  {amountText(data.lines, card.key)}
                </Typography>
              </>
            );
            return card.ledgerType ? (
              <Paper key={card.key} variant="outlined">
                <ButtonBase
                  onClick={() => onSelectType(card.ledgerType as string)}
                  aria-label={t("driverSelf.summaryCards.open", { label })}
                  sx={{ display: "block", width: "100%", textAlign: "left", p: 1.5 }}
                >
                  {body}
                </ButtonBase>
              </Paper>
            ) : (
              <Paper key={card.key} variant="outlined" sx={{ p: 1.5 }}>
                {body}
              </Paper>
            );
          })}
        </Box>
      )}
    </Box>
  );
}
