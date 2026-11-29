import { Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { DataTable, formatAmount } from "../finance/common";
import { PriceBreakdown } from "./types";

/**
 * Hangi kalemin ne kattığını gösterir. `FINANCIAL_VIEW` yoksa sunucu tutarları boş gönderir (P6-B6):
 * tutar sütunu ve toplamlar çizilmez, yalnız kalemler ve hesap kaynağı görünür.
 */
export function PriceBreakdownTable({ price }: { price: PriceBreakdown }) {
  const { t } = useTranslation();
  const amount = (value: number | null) =>
    value == null ? "" : `${formatAmount(value)} ${price.currency}`;
  const financial = price.net != null;
  // P9-B4: müşteri çarpanı uygulandıysa "tarife × çarpan = öneri" ayrı satırda.
  const adjusted =
    financial &&
    price.priceMultiplier != null &&
    price.tariffPrice != null &&
    price.suggestedPrice != null &&
    Number(price.priceMultiplier) !== 1;

  return (
    <Stack spacing={1}>
      <Typography variant="body2" color="text.secondary">
        {t("crm.field.source")}: {t(`crm.source.${price.source}`)}
        {price.tariffCode ? ` · ${price.tariffCode}` : ""}
      </Typography>
      {adjusted && (
        <Typography variant="body2" data-testid="price-suggestion">
          {t("crm.priceAdjustment.tariffPrice")}: {amount(price.tariffPrice ?? null)} ·{" "}
          {t("crm.priceAdjustment.multiplier")}: ×{formatAmount(price.priceMultiplier ?? 1)} ·{" "}
          {t("crm.priceAdjustment.suggestedPrice")}: {amount(price.suggestedPrice ?? null)}
        </Typography>
      )}
      <DataTable
        rows={price.components}
        rowKey={(row) => row.code}
        columns={[
          { header: t("crm.field.component"), render: (r) => t(`crm.component.${r.code}`) },
          {
            header: t("crm.field.basis"),
            // Elle tutarda sunucu ham "MANUAL" gönderir (P4b-F1); diğerleri hesap metnidir.
            render: (r) => (r.basis === "MANUAL" ? t("crm.lists.basisManual") : r.basis),
          },
          ...(financial
            ? [
                {
                  header: t("crm.field.amount"),
                  align: "right" as const,
                  render: (r: PriceBreakdown["components"][number]) => amount(r.amount),
                },
              ]
            : []),
        ]}
      />
      {financial && (
        <Stack sx={{ alignItems: "flex-end" }}>
          <Typography variant="body2">
            {t("crm.field.net")}: {amount(price.net)}
          </Typography>
          <Typography variant="body2">
            {t("crm.field.vat")} (%{formatAmount(price.vatPercent ?? 0)}): {amount(price.vat)}
          </Typography>
          {Number(price.withholding) > 0 && (
            <Typography variant="body2">
              {t("crm.field.withholding")}: −{amount(price.withholding)}
            </Typography>
          )}
          <Typography variant="subtitle1" sx={{ fontWeight: 600 }}>
            {t("crm.field.total")}: {amount(price.total)}
          </Typography>
        </Stack>
      )}
    </Stack>
  );
}
