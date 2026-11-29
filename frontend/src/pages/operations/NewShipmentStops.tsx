import AddIcon from "@mui/icons-material/Add";
import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import { Alert, Button, IconButton, MenuItem, Stack, TextField, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { formatAmount } from "../finance/common";
import { MAX_STOPS, positiveAmount } from "./StopsSection";
import { StopKind, StopRequest } from "./types";

/** Yeni sefer formundaki bir durak satırının metin değerleri. */
export interface StopRow {
  kind: StopKind;
  name: string;
  city: string;
  chargeAmount: string;
  chargeDescription: string;
}

export const emptyStopRow = (kind: StopKind = "PICKUP"): StopRow => ({
  kind,
  name: "",
  city: "",
  chargeAmount: "",
  chargeDescription: "",
});

/** Satır eklenebilir mi (en çok {@link MAX_STOPS}). */
export const canAddStop = (rows: StopRow[]) => rows.length < MAX_STOPS;

/**
 * Durak satırlarından `StopRequest` listesi; yer (ad ya da şehir) yoksa ya da masraf tutarı geçersizse
 * ilk hatanın i18n anahtarı. Masraf yalnız `canSeeMoney` iken gönderilir (mali izni olmayan kullanıcıda
 * tutar alanı hiç yoktur).
 */
export function buildStopRequests(
  rows: StopRow[],
  canSeeMoney: boolean,
  currency: string,
): { requests: Partial<StopRequest>[] } | { error: string; index: number } {
  const requests: Partial<StopRequest>[] = [];
  for (const [index, row] of rows.entries()) {
    const name = row.name.trim();
    const city = row.city.trim();
    if (!name && !city) {
      return { error: "operations.stops.placeRequired", index };
    }
    const request: Partial<StopRequest> = {
      kind: row.kind,
      name: name || null,
      city: city || null,
    };
    if (canSeeMoney) {
      const amount = positiveAmount(row.chargeAmount);
      if (Number.isNaN(amount)) {
        return { error: "operations.stops.chargeInvalid", index };
      }
      if (amount !== null) {
        request.chargeAmount = amount;
        request.chargeCurrency = currency;
        request.chargeDescription = row.chargeDescription.trim() || null;
      }
    }
    requests.push(request);
  }
  return { requests };
}

/** Bekleme saati ve saat ücretinden (ikisi de sıfırdan büyük/sıfır) tutar; eksik ya da geçersizse null. */
export function waitingAmount(hours: string, rate: string): number | null {
  const h = positiveAmount(hours);
  const r = rate.trim() === "0" ? 0 : positiveAmount(rate);
  if (h === null || r === null || Number.isNaN(h) || Number.isNaN(r)) {
    return null;
  }
  return h * r;
}

/** Saat ve ücret ya birlikte girilir ya da ikisi de boş kalır. */
export function waitingIncomplete(hours: string, rate: string): boolean {
  return (hours.trim() === "") !== (rate.trim() === "");
}

/** Sefer formunda en çok 3 durak satırı (ekle/sil) ve her durakta isteğe bağlı müşteri masrafı. */
export function StopRowsEditor({
  rows,
  onChange,
  canSeeMoney,
  currency,
  errorIndex,
  error,
}: {
  rows: StopRow[];
  onChange: (rows: StopRow[]) => void;
  canSeeMoney: boolean;
  currency: string;
  errorIndex: number | null;
  error: string | null;
}) {
  const { t } = useTranslation();
  const update = (index: number, patch: Partial<StopRow>) =>
    onChange(rows.map((row, i) => (i === index ? { ...row, ...patch } : row)));
  return (
    <Stack spacing={2}>
      {rows.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t("operations.newShipment.stopsEmpty")}
        </Typography>
      )}
      {rows.map((row, index) => {
        const no = index + 1;
        const invalid = errorIndex === index && error !== null;
        return (
          <Stack
            key={index}
            role="group"
            aria-label={t("operations.newShipment.stopN", { n: no })}
            spacing={1}
            sx={{ border: 1, borderColor: "divider", borderRadius: 1, p: 1.5 }}
          >
            <Stack
              direction={{ xs: "column", sm: "row" }}
              spacing={1}
              sx={{ alignItems: "flex-start" }}
            >
              <TextField
                select
                size="small"
                id={`new-shipment-stop-${no}-kind`}
                label={t("operations.stops.field.kind")}
                value={row.kind}
                onChange={(event) => update(index, { kind: event.target.value as StopKind })}
                sx={{ minWidth: 120 }}
              >
                {(["PICKUP", "DELIVERY"] as StopKind[]).map((kind) => (
                  <MenuItem key={kind} value={kind}>
                    {t(`operations.stops.kind.${kind}`)}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                size="small"
                id={`new-shipment-stop-${no}-name`}
                label={t("operations.newShipment.stopName", { n: no })}
                value={row.name}
                error={invalid && error === "operations.stops.placeRequired"}
                helperText={invalid && error === "operations.stops.placeRequired" ? t(error) : " "}
                onChange={(event) => update(index, { name: event.target.value })}
                sx={{ flex: 1 }}
              />
              <TextField
                size="small"
                id={`new-shipment-stop-${no}-city`}
                label={t("operations.newShipment.stopCity", { n: no })}
                value={row.city}
                onChange={(event) => update(index, { city: event.target.value })}
                helperText=" "
                sx={{ flex: 1 }}
              />
              <IconButton
                type="button"
                aria-label={t("operations.newShipment.removeStop", { n: no })}
                onClick={() => onChange(rows.filter((_, i) => i !== index))}
              >
                <DeleteOutlineIcon />
              </IconButton>
            </Stack>
            {canSeeMoney && (
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
                <TextField
                  size="small"
                  id={`new-shipment-stop-${no}-charge`}
                  label={t("operations.newShipment.stopCharge", { n: no })}
                  value={row.chargeAmount}
                  error={invalid && error === "operations.stops.chargeInvalid"}
                  helperText={
                    invalid && error === "operations.stops.chargeInvalid"
                      ? t(error)
                      : `${t("operations.stops.chargeHelp")} ${currency}`.trim()
                  }
                  onChange={(event) => update(index, { chargeAmount: event.target.value })}
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                />
                <TextField
                  size="small"
                  id={`new-shipment-stop-${no}-charge-desc`}
                  label={t("operations.newShipment.stopChargeDescription", { n: no })}
                  value={row.chargeDescription}
                  onChange={(event) => update(index, { chargeDescription: event.target.value })}
                  sx={{ flex: 1 }}
                />
              </Stack>
            )}
          </Stack>
        );
      })}
      {!canAddStop(rows) && (
        <Alert severity="info">{t("operations.stops.limit", { max: MAX_STOPS })}</Alert>
      )}
      <div>
        <Button
          type="button"
          size="small"
          startIcon={<AddIcon />}
          disabled={!canAddStop(rows)}
          onClick={() =>
            onChange([...rows, emptyStopRow(rows.length === 0 ? "PICKUP" : "DELIVERY")])
          }
        >
          {t("operations.stops.add")}
        </Button>
      </div>
    </Stack>
  );
}

/** Bekleme: saat (herkes) ve saat ücreti (yalnız mali izinli); tutar anında hesaplanır. */
export function WaitingFields({
  hours,
  rate,
  onHours,
  onRate,
  canSeeMoney,
  currency,
  hoursError,
  rateError,
  incomplete,
}: {
  hours: string;
  rate: string;
  onHours: (value: string) => void;
  onRate: (value: string) => void;
  canSeeMoney: boolean;
  currency: string;
  hoursError: boolean;
  rateError: boolean;
  incomplete: boolean;
}) {
  const { t } = useTranslation();
  const amount = canSeeMoney ? waitingAmount(hours, rate) : null;
  return (
    <Stack spacing={1}>
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
        <TextField
          size="small"
          id="new-shipment-waitingHours"
          label={t("operations.stops.waiting.hours")}
          value={hours}
          error={hoursError || incomplete}
          helperText={
            hoursError
              ? t("finance.field.amount")
              : incomplete
                ? t("operations.stops.waiting.incomplete")
                : " "
          }
          onChange={(event) => onHours(event.target.value)}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        {canSeeMoney && (
          <TextField
            size="small"
            id="new-shipment-waitingRate"
            label={t("operations.stops.waiting.rate")}
            value={rate}
            error={rateError}
            helperText={rateError ? t("finance.field.amount") : currency || " "}
            onChange={(event) => onRate(event.target.value)}
            slotProps={{ htmlInput: { inputMode: "decimal" } }}
          />
        )}
      </Stack>
      {canSeeMoney && (
        <Typography variant="body2" color="text.secondary" data-testid="yeni-bekleme-tutari">
          {amount === null
            ? " "
            : t("operations.stops.waiting.preview", {
                amount: `${formatAmount(amount)} ${currency}`.trim(),
              })}
        </Typography>
      )}
    </Stack>
  );
}
