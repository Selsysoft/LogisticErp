import { Box, ButtonBase, Paper, TextField, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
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
  { key: "earned", payroll: true },
  { key: "officialSalary", payroll: true },
  { key: "cashSalary", payroll: true },
  { key: "tripFee", payroll: true },
  { key: "expenses" },
  { key: "charges" },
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
  return lines.map((line) => `${formatAmount(line[key] ?? 0)} ${line.currency}`).join(" · ") || "—";
}

/** Ayın ilk ve son günü (YYYY-MM-DD). */
function monthRange(month: string) {
  const [year, mon] = month.split("-").map(Number);
  const last = new Date(Date.UTC(year, mon, 0)).getUTCDate();
  return { from: `${month}-01`, to: `${month}-${String(last).padStart(2, "0")}` };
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
  // DA-20b P4: boş = son 3 ay (eski davranış); ay seçilirse o ayın hak ediş dökümü.
  const [month, setMonth] = useState("");
  const range = month ? monthRange(month) : null;
  const summary = useQuery({
    queryKey: ["fleet", "drivers", "earnings-summary", driverId, month],
    queryFn: () =>
      apiGet<DriverEarnings>(
        `/fleet/drivers/${driverId}/summary${range ? `?from=${range.from}&to=${range.to}` : ""}`,
      ),
  });
  const data = summary.data;
  if (!data || !Array.isArray(data.lines)) return null;
  const cards = SUMMARY_CARDS.filter((card) => canPayroll || !card.payroll);
  return (
    <Box component="section" aria-label={t("driverSelf.summaryCards.title")} sx={{ mb: 2 }}>
      <Box sx={{ display: "flex", alignItems: "center", gap: 2, mb: 1, flexWrap: "wrap" }}>
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.summaryCards.title")} ·{" "}
          {t("driverSelf.summaryCards.period", {
            from: formatDate(data.from),
            to: formatDate(data.to),
          })}
        </Typography>
        <TextField
          type="month"
          size="small"
          label={t("driverSelf.summaryCards.month")}
          value={month}
          onChange={(event) => setMonth(event.target.value)}
          InputLabelProps={{ shrink: true }}
        />
      </Box>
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
