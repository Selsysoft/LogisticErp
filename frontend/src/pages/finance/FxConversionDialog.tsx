import { Typography } from "@mui/material";
import { MutableRefObject, useEffect, useMemo, useRef } from "react";
import { useTranslation } from "react-i18next";
import { BranchOption, defaultBranchValue } from "./branchOptions";
import { FieldDef, FormDialog, formatAmount, today } from "./common";
import { useDailyRate } from "./dailyRateApi";
import {
  conversionPreview,
  convertibleCurrencies,
  createFxConversion,
  defaultConversionAmount,
  suggestConversionRate,
} from "./fxConversionApi";
import type { Account } from "./types";

/**
 * Kur önerisi ve önizleme (P9-F4): günlük kurdan türetilen kur boş/önceki öneriyle aynı kur alanına
 * yazılır (elle değiştirilen kur korunur); eski/yeni bakiye çevrilecek tutar ve kurla hesaplanır.
 */
function FxHelper({
  values,
  balances,
  applyRef,
}: {
  values: Record<string, string | boolean>;
  balances: Account["balances"];
  applyRef: MutableRefObject<((name: string, value: string) => void) | null>;
}) {
  const { t } = useTranslation();
  const str = (name: string) => String(values[name] ?? "");
  const from = str("fromCurrency");
  const to = str("toCurrency");
  const date = str("date");
  const fromDaily = useDailyRate(date, from);
  const toDaily = useDailyRate(date, to);
  const suggested = suggestConversionRate(
    from,
    to,
    fromDaily.data?.effectiveRate,
    toDaily.data?.effectiveRate,
  );
  const rate = str("rate");
  const lastApplied = useRef("");
  useEffect(() => {
    if (suggested === null) return;
    const text = String(suggested);
    if (rate.trim() === "" || rate === lastApplied.current) {
      lastApplied.current = text;
      applyRef.current?.("rate", text);
    }
  }, [suggested, rate, applyRef]);
  const preview = conversionPreview(balances, from, to, str("amount"), rate);
  return (
    <>
      {suggested !== null && (
        <Typography variant="caption" color="text.secondary" component="p">
          {t("finance.fxConversion.suggest", { rate: formatAmount(suggested) })}
        </Typography>
      )}
      {preview && (
        <Typography variant="body2" component="div" data-testid="fx-preview">
          <div>
            {t("finance.fxConversion.previewFrom", {
              currency: from,
              oldBalance: formatAmount(preview.fromOld),
              newBalance: formatAmount(preview.fromNew),
            })}
          </div>
          <div>
            {t("finance.fxConversion.previewTo", {
              currency: to,
              oldBalance: formatAmount(preview.toOld),
              newBalance: formatAmount(preview.toNew),
            })}
          </div>
        </Typography>
      )}
    </>
  );
}

/**
 * Cari döviz çevirme formu (P9-B7, 11.35): seçilen dövizin bakiyesi verilen kurla TL'ye ya da başka
 * dövize çevrilir; sunucu iki bacak yazar. Aynı istek anahtarıyla tekrar gönderim tek belgedir.
 */
export function FxConversionDialog({
  accountId,
  balances,
  idempotencyKey,
  branchOptions,
  defaultBranchId,
  currencies,
  onClose,
  onSaved,
}: {
  accountId: string;
  balances: Account["balances"];
  idempotencyKey: string;
  branchOptions: BranchOption[];
  defaultBranchId: string | null | undefined;
  currencies: string[];
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const applyRef = useRef<((name: string, value: string) => void) | null>(null);
  const sources = useMemo(() => convertibleCurrencies(balances), [balances]);
  const firstForeign = sources.find((code) => code !== "TRY") ?? sources[0] ?? "";
  const targets = useMemo(() => (currencies.length > 0 ? currencies : ["TRY"]), [currencies]);
  const fields = useMemo(
    (): FieldDef[] => [
      {
        name: "branchId",
        label: t("finance.field.branch"),
        type: "select",
        required: true,
        options: branchOptions,
        defaultValue: defaultBranchValue(branchOptions, defaultBranchId),
      },
      {
        name: "fromCurrency",
        label: t("finance.fxConversion.from"),
        type: "select",
        required: true,
        defaultValue: firstForeign,
        options: sources.map((code) => ({ value: code, label: code })),
      },
      {
        name: "toCurrency",
        label: t("finance.fxConversion.to"),
        type: "select",
        required: true,
        defaultValue: firstForeign === "TRY" ? "" : "TRY",
        options: targets.map((code) => ({ value: code, label: code })),
      },
      {
        name: "amount",
        label: t("finance.fxConversion.amount"),
        type: "amount",
        required: true,
        defaultValue: defaultConversionAmount(balances, firstForeign),
        helperText: t("finance.fxConversion.amountHint"),
      },
      { name: "rate", label: t("finance.fxConversion.rate"), type: "amount", required: true },
      {
        name: "tlRate",
        label: t("finance.fxConversion.tlRate"),
        type: "amount",
        helperText: t("finance.fxConversion.tlRateHint"),
      },
      {
        name: "date",
        label: t("finance.field.date"),
        type: "date",
        required: true,
        defaultValue: today(),
      },
      { name: "description", label: t("finance.field.description") },
    ],
    [t, branchOptions, defaultBranchId, balances, sources, firstForeign, targets],
  );
  return (
    <FormDialog
      title={t("finance.fxConversion.title")}
      fields={fields}
      applyRef={applyRef}
      notice={(values) => <FxHelper values={values} balances={balances} applyRef={applyRef} />}
      onClose={onClose}
      onSubmit={(values) => createFxConversion(accountId, values, idempotencyKey)}
      onSaved={onSaved}
    />
  );
}
