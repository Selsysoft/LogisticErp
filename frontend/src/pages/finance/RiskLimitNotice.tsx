import ErrorOutline from "@mui/icons-material/ErrorOutline";
import InfoOutlined from "@mui/icons-material/InfoOutlined";
import { Alert, Stack } from "@mui/material";
import { useTranslation } from "react-i18next";
import { formatAmount } from "./common";
import { exceededCheck, type RiskLimitSummary } from "./riskLimitApi";

/** `null` tutar (FINANCIAL_VIEW yok) gösterilmez; metin tutarsız varyanta düşer. */
function money(value: number | null | undefined, currency: string) {
  return value === null || value === undefined ? null : `${formatAmount(value)} ${currency}`;
}

/**
 * Risk limiti özeti (K7): limit yoksa ya da aşım/kur sorunu yoksa hiçbir şey çizilmez. Aşım uyarı
 * (renk + simge + metin), kur eksikliği bilgi kutusudur. Sefer/fatura kaydı engellenmez; aşım
 * yönetici onayına düşer.
 */
export function RiskLimitNotice({ summary }: { summary: RiskLimitSummary | null | undefined }) {
  const { t } = useTranslation();
  if (!summary || !summary.limited) return null;
  const check = summary.exceeded ? exceededCheck(summary) : undefined;
  const limit = money(check?.limit, summary.currency);
  const projected = money(check?.projected, summary.currency);
  const excess = money(check?.excess, summary.currency);
  const scope = check?.scope === "COMPANY" ? "company" : "total";
  if (!summary.exceeded && !summary.rateMissing) return null;
  return (
    <Stack spacing={1} data-testid="risk-limit-notice">
      {summary.exceeded && (
        <Alert severity="warning" role="alert" icon={<ErrorOutline fontSize="inherit" />}>
          {limit && projected && excess
            ? t(`finance.riskLimit.exceeded.${scope}`, { limit, balance: projected, excess })
            : t(`finance.riskLimit.exceededNoFigures.${scope}`)}
        </Alert>
      )}
      {summary.rateMissing && (
        <Alert severity="info" role="status" icon={<InfoOutlined fontSize="inherit" />}>
          {t("finance.riskLimit.rateMissing", {
            currencies: summary.missingCurrencies.join(", "),
          })}
        </Alert>
      )}
    </Stack>
  );
}
