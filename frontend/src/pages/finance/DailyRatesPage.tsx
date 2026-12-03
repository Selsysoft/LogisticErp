import {
  Box,
  Button,
  Paper,
  Snackbar,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useQueries } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { formatDate, today, useCan, useCurrencies } from "./common";
import { formatRate } from "./DailyRateNotice";
import {
  DailyRate,
  dailyRateKey,
  fetchDailyRate,
  parseRate,
  useSetDailyRate,
} from "./dailyRateApi";

const SEARCH_KEY = "ara";

export function formatStamp(iso: string | null) {
  if (!iso) return null;
  const date = new Date(iso);
  // Tarih de saat gibi yerel saatten alınır (UTC dilimi 00:00-03:00 arası önceki günü gösterirdi).
  return `${date.toLocaleDateString("tr-TR", { day: "2-digit", month: "2-digit", year: "numeric" })} ${date.toLocaleTimeString("tr-TR", { hour: "2-digit", minute: "2-digit" })}`;
}

/**
 * Günlük kur ekranı (P5-F3): seçilen günün TCMB kuru, elle kur ve fiilen geçerli kur para birimi
 * başına bir satırda. Elle kur FINANCE_MANAGE ile girilir; yetki yoksa ekran salt okunurdur.
 */
export function DailyRatesPage() {
  const { t } = useTranslation();
  const canManage = useCan("FINANCE_MANAGE");
  const [date, setDate] = useState(today());
  const [search] = useSearchParams();
  const [saved, setSaved] = useState(false);
  const currencies = useCurrencies();
  const term = (search.get(SEARCH_KEY) ?? "").trim().toLowerCase();
  const codes = (currencies.data ?? [])
    .filter((c) => c.code !== "TRY")
    .filter((c) => !term || `${c.code} ${c.name}`.toLowerCase().includes(term))
    .map((c) => c.code);
  const rates = useQueries({
    queries: codes.map((code) => ({
      queryKey: dailyRateKey(date, code),
      queryFn: () => fetchDailyRate(date, code),
      enabled: /^\d{4}-\d{2}-\d{2}$/.test(date),
    })),
  });

  return (
    <Paper sx={{ p: 2 }}>
      <Stack
        direction="row"
        useFlexGap
        sx={{ flexWrap: "wrap", gap: 1, alignItems: "center", mb: 2 }}
      >
        <Typography id="gunluk-kur-baslik" variant="h6" component="h2" sx={{ mr: 2 }}>
          {t("dailyRates.title")}
        </Typography>
        <DateField
          id="kur-tarih"
          size="small"
          label={t("dailyRates.date")}
          value={date}
          onChange={(value) => value && setDate(value)}
        />
        <UrlSearchField id="kur-ara" urlKey={SEARCH_KEY} label={t("common.filters.search")} />
      </Stack>
      {!canManage && (
        <Typography variant="body2" color="text.secondary" role="status" sx={{ mb: 1 }}>
          {t("dailyRates.readOnly")}
        </Typography>
      )}
      {currencies.isError && <ErrorState error={currencies.error} />}
      {currencies.isSuccess && codes.length === 0 && (
        <EmptyState title={t("dailyRates.empty")} description={t("dailyRates.emptyHint")} dense />
      )}
      {codes.length > 0 && (
        <TableContainer role="region" aria-labelledby="gunluk-kur-baslik" tabIndex={0}>
          <Table size="small" aria-labelledby="gunluk-kur-baslik">
            <TableHead>
              <TableRow>
                <TableCell>{t("dailyRates.currency")}</TableCell>
                <TableCell align="right">{t("dailyRates.tcmb")}</TableCell>
                <TableCell align="right">{t("dailyRates.tcmbSelling")}</TableCell>
                <TableCell sx={{ minWidth: 200 }}>{t("dailyRates.override")}</TableCell>
                <TableCell align="right">{t("dailyRates.effective")}</TableCell>
                <TableCell>{t("dailyRates.setBy")}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {codes.map((code, index) => (
                <RateRow
                  key={`${date}-${code}`}
                  date={date}
                  code={code}
                  data={rates[index]?.data}
                  error={rates[index]?.error}
                  canManage={canManage}
                  onSaved={() => setSaved(true)}
                />
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      <Snackbar
        open={saved}
        autoHideDuration={3000}
        onClose={() => setSaved(false)}
        message={t("dailyRates.saved")}
        ContentProps={{ role: "status" }}
      />
    </Paper>
  );
}

function RateRow({
  date,
  code,
  data,
  error,
  canManage,
  onSaved,
}: {
  date: string;
  code: string;
  data: DailyRate | undefined;
  error: unknown;
  canManage: boolean;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const save = useSetDailyRate();
  const [value, setValue] = useState<string | null>(null);
  const shown = value ?? (data?.overrideRate != null ? String(data.overrideRate) : "");
  const invalid = value !== null && value.trim() !== "" && parseRate(value) === null;
  const dash = t("dailyRates.none");
  const stamp = formatStamp(data?.setAt ?? null);

  const submit = () => {
    const rate = parseRate(shown);
    if (rate === null) return;
    save.mutate(
      { date, currency: code, rate: String(rate) },
      {
        onSuccess: () => {
          setValue(null);
          onSaved();
        },
      },
    );
  };

  return (
    <TableRow hover>
      <TableCell component="th" scope="row">
        {code}
      </TableCell>
      <TableCell align="right">
        {data?.tcmbRate != null ? formatRate(data.tcmbRate) : dash}
        {data?.tcmbRateDate && data.tcmbRateDate !== date && (
          <Typography variant="caption" color="text.secondary" component="div">
            {t("dailyRates.tcmbDate")}: {formatDate(data.tcmbRateDate)}
          </Typography>
        )}
      </TableCell>
      <TableCell align="right">
        {data?.tcmbSellingRate != null ? formatRate(data.tcmbSellingRate) : dash}
      </TableCell>
      <TableCell>
        {canManage ? (
          <Box
            component="form"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              submit();
            }}
            sx={{ display: "flex", gap: 1, alignItems: "flex-start" }}
          >
            <TextField
              size="small"
              label={`${t("dailyRates.override")} ${code}`}
              value={shown}
              onChange={(event) => setValue(event.target.value)}
              error={invalid}
              helperText={invalid ? t("dailyRates.invalid") : undefined}
              slotProps={{ htmlInput: { inputMode: "decimal" } }}
            />
            <Button
              type="submit"
              size="small"
              variant="contained"
              disabled={save.isPending}
              aria-label={`${code} ${t("dailyRates.save")}`}
            >
              {t("common.save")}
            </Button>
          </Box>
        ) : data?.overrideRate != null ? (
          formatRate(data.overrideRate)
        ) : (
          dash
        )}
        {save.isError && <ErrorState error={save.error} />}
      </TableCell>
      <TableCell align="right">
        {data?.effectiveRate != null ? formatRate(data.effectiveRate) : dash}
        {data?.effectiveSource && (
          <Typography variant="caption" color="text.secondary" component="div">
            {t(`dailyRates.source.${data.effectiveSource}`)}
          </Typography>
        )}
      </TableCell>
      <TableCell>
        {data?.setBy ? (
          <>
            {data.setBy}
            {stamp && (
              <Typography variant="caption" color="text.secondary" component="div">
                {stamp}
              </Typography>
            )}
          </>
        ) : error ? (
          <ErrorState error={error} />
        ) : (
          dash
        )}
      </TableCell>
    </TableRow>
  );
}
