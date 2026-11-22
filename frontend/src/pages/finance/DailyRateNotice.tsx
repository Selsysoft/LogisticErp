import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { formatAmount } from "./common";
import { parseRate, tryEquivalent, useDailyRate } from "./dailyRateApi";

const rateFormat = new Intl.NumberFormat("tr-TR", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 6,
});
export const formatRate = (value: number) => rateFormat.format(value);

/**
 * Gider formlarının kur notu (P5-F3): döviz seçilince günün kuru önerilir (kur alanı boşsa kayıtta bu
 * kur kullanılır); döviz tutarı ve TL karşılığı birlikte gösterilir. TRY'de hiçbir şey çizilmez.
 */
export function DailyRateNotice({
  date,
  currency,
  amount,
  enteredRate,
}: {
  date: string;
  currency: string;
  amount: string;
  enteredRate: string;
}) {
  const { t } = useTranslation();
  const daily = useDailyRate(date, currency);
  if (!currency || currency === "TRY") return null;
  const suggested = daily.data?.effectiveRate ?? null;
  const { rate, tl } = tryEquivalent(amount, currency, enteredRate, suggested);
  const entered = enteredRate.trim() !== "" && rate !== suggested;
  return (
    <div data-testid="kur-notu">
      {suggested !== null && (
        <Typography variant="caption" color="text.secondary" component="p">
          {t("dailyRates.suggest", {
            rate: formatRate(suggested),
            source: t(`dailyRates.source.${daily.data?.effectiveSource ?? "TCMB"}`),
          })}
        </Typography>
      )}
      {daily.isSuccess && suggested === null && !entered && (
        <Typography variant="caption" color="warning.dark" component="p">
          {t("dailyRates.noRate", { currency })}
        </Typography>
      )}
      {tl !== null && rate !== null && (
        <Typography variant="body2" component="p">
          {t("dailyRates.equivalent", {
            foreign: `${formatAmount(parseRate(amount) ?? 0)} ${currency}`,
            rate: formatRate(rate),
            tl: formatAmount(tl),
          })}
        </Typography>
      )}
    </div>
  );
}
