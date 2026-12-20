import { Box, Stack, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { formatDate } from "../finance/common";
import { useMyEarnings } from "./api";
import { formatSelfAmount, Section, SelfError } from "./parts";
import type { DriverEarningsLine } from "./types";

/** Kazanç kalemleri (görünüm sırası). Sunucu yalnız oturumdaki sürücünün satırlarını döner. */
export const EARNING_KEYS = [
  "officialSalary",
  "cashSalary",
  "perDiem",
  "bonus",
  "other",
  "deductions",
  "advancesPaid",
  "openAdvance",
  "openDebt",
  "paid",
  "remaining",
] as const satisfies readonly (keyof DriverEarningsLine)[];

/** Hesabım › Kazançlarım: dönem seçilebilir; para birimi başına bir kutu. */
export function SelfEarningsPage() {
  const { t } = useTranslation();
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const earnings = useMyEarnings(from, to);
  const data = earnings.data;

  return (
    <Stack spacing={2}>
      <Stack direction="row" sx={{ gap: 1, flexWrap: "wrap" }}>
        <DateField label={t("finance.field.from")} value={from} onChange={setFrom} size="small" />
        <DateField label={t("finance.field.to")} value={to} onChange={setTo} size="small" />
      </Stack>
      <SelfError error={earnings.error} />
      {data && (
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.earnings.period", {
            from: formatDate(data.from),
            to: formatDate(data.to),
          })}
        </Typography>
      )}
      {data && data.lines.length === 0 && (
        <EmptyState
          dense
          title={t("driverSelf.earnings.empty")}
          description={t("driverSelf.earnings.emptyHint")}
        />
      )}
      {data?.lines.map((line) => (
        <Section key={line.currency} title={line.currency}>
          <Box component="dl" sx={{ m: 0 }}>
            {EARNING_KEYS.map((key) => (
              <Box
                key={key}
                sx={{ display: "flex", justifyContent: "space-between", gap: 1, py: 0.5 }}
              >
                <Typography component="dt" color="text.secondary">
                  {t(`driverSelf.earnings.${key}`)}
                </Typography>
                <Typography component="dd" sx={{ m: 0, fontVariantNumeric: "tabular-nums" }}>
                  {formatSelfAmount(line[key], line.currency)}
                </Typography>
              </Box>
            ))}
            {line.currency !== "TRY" && line.tlRemaining != null && (
              <Box sx={{ display: "flex", justifyContent: "space-between", gap: 1, py: 0.5 }}>
                <Typography component="dt" color="text.secondary" title={t("driverSelf.tl.note")}>
                  {t("driverSelf.tl.equivalent")}
                </Typography>
                <Typography component="dd" sx={{ m: 0, fontVariantNumeric: "tabular-nums" }}>
                  {formatSelfAmount(line.tlRemaining, "TRY")}
                </Typography>
              </Box>
            )}
          </Box>
          {line.currency !== "TRY" && line.tlRemaining != null && (
            <Typography variant="caption" color="text.secondary">
              {t("driverSelf.tl.note")}
            </Typography>
          )}
        </Section>
      ))}
    </Stack>
  );
}
