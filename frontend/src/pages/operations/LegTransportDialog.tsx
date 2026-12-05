import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  Link,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { type ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { useCurrencies } from "../finance/common";
import { toInstant } from "./common";
import { Leg, TransportMode } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

export const TRANSPORT_MODES: TransportMode[] = ["ROAD", "SEA", "RAIL", "AIR"];

const TEXT_FIELDS = [
  "containerNo",
  "containerType",
  "billOfLadingType",
  "insuranceType",
  "deliveryNo",
  "batchNo",
  "trackingCompany",
  "trackingNo",
  "secondCarrierName",
] as const;
const INT_FIELDS = ["palletCount", "boxCount"] as const;
const DECIMAL_FIELDS = ["emptyWeightKg", "fullWeightKg", "grossKg", "netKg"] as const;
const INSTANT_FIELDS = ["emptyWeighedAt", "fullWeighedAt"] as const;

const INT_PATTERN = /^\d{1,9}$/;
const DECIMAL_PATTERN = /^\d{1,12}([.,]\d{1,3})?$/;
const URL_PATTERN = /^https?:\/\/\S+$/i;

type Values = Record<string, string>;

function localDate(iso: string | null | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** Uluslararası seferde (ülkeler farklı) ya da karayolu dışı taşımada ayrıntı bölümü açık gelir. */
export function detailsOpenByDefault(
  mode: TransportMode,
  origin: string | null | undefined,
  destination: string | null | undefined,
  international?: boolean,
): boolean {
  const differentCountries = Boolean(origin && destination && origin !== destination);
  return mode !== "ROAD" || Boolean(international) || differentCountries;
}

function initialValues(leg: Leg): Values {
  const values: Values = {};
  for (const name of [...TEXT_FIELDS, ...INT_FIELDS, ...DECIMAL_FIELDS]) {
    const raw = leg[name];
    values[name] = raw == null ? "" : String(raw);
  }
  values.trackingUrl = leg.trackingUrl ?? "";
  values.vesselDepartureDate = leg.vesselDepartureDate ?? "";
  for (const name of INSTANT_FIELDS) values[name] = localDate(leg[name]);
  values.secondCarrierAmount = leg.secondCarrierAmount?.amount ?? "";
  values.secondCarrierCurrency = leg.secondCarrierAmount?.currency ?? "TRY";
  return values;
}

function validate(values: Values, t: (key: string) => string): Record<string, string> {
  const errors: Record<string, string> = {};
  for (const name of INT_FIELDS) {
    if (values[name] && !INT_PATTERN.test(values[name])) {
      errors[name] = t("legTransport.error.integer");
    }
  }
  for (const name of [...DECIMAL_FIELDS, "secondCarrierAmount"]) {
    if (values[name] && !DECIMAL_PATTERN.test(values[name])) {
      errors[name] = t("legTransport.error.decimal");
    }
  }
  if (values.trackingUrl && !URL_PATTERN.test(values.trackingUrl)) {
    errors.trackingUrl = t("legTransport.error.url");
  }
  return errors;
}

function blankToNull(value: string | undefined): string | null {
  const trimmed = (value ?? "").trim();
  return trimmed === "" ? null : trimmed;
}

/** Form değerlerinden `PUT /shipment/legs/{id}/transport` gövdesi (grup bütün olarak gider). */
export function transportBody(mode: TransportMode, values: Values, leg: Leg) {
  const body: Record<string, unknown> = { transportMode: mode };
  for (const name of TEXT_FIELDS) body[name] = blankToNull(values[name]);
  body.trackingUrl = blankToNull(values.trackingUrl);
  for (const name of INT_FIELDS) body[name] = values[name] ? Number(values[name]) : null;
  for (const name of DECIMAL_FIELDS) {
    body[name] = values[name] ? Number(values[name].replace(",", ".")) : null;
  }
  body.vesselDepartureDate = blankToNull(values.vesselDepartureDate);
  for (const name of INSTANT_FIELDS) {
    const day = values[name];
    // Gün değişmediyse özgün an korunur (saat bilgisi kaybolmaz).
    body[name] = !day ? null : day === localDate(leg[name]) ? leg[name] : toInstant(`${day}T00:00`);
  }
  body.secondCarrierAmount = values.secondCarrierAmount
    ? {
        amount: values.secondCarrierAmount.replace(",", "."),
        currency: values.secondCarrierCurrency,
      }
    : null;
  return body;
}

export function LegTransportDialog({
  leg,
  shipmentInternational,
  originCountry,
  destinationCountry,
  onClose,
  onSaved,
}: {
  leg: Leg;
  shipmentInternational?: boolean;
  originCountry?: string | null;
  destinationCountry?: string | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const currencies = useCurrencies();
  const [mode, setMode] = useState<TransportMode>(leg.transportMode ?? "ROAD");
  const [values, setValues] = useState<Values>(() => initialValues(leg));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [open, setOpen] = useState(() =>
    detailsOpenByDefault(
      leg.transportMode ?? "ROAD",
      originCountry,
      destinationCountry,
      shipmentInternational,
    ),
  );
  const save = useMutation({
    mutationFn: () =>
      apiRequest("PUT", `/shipment/legs/${leg.id}/transport`, transportBody(mode, values, leg)),
    onSuccess: onSaved,
  });

  const set = (name: string, value: string) =>
    setValues((current) => ({ ...current, [name]: value }));
  const text = (
    name: string,
    extra: { inputMode?: "numeric" | "decimal"; helper?: string } = {},
  ) => (
    <TextField
      key={name}
      id={`leg-transport-${name}`}
      label={t(`legTransport.field.${name}`)}
      value={values[name]}
      onChange={(event) => {
        set(name, event.target.value);
        if (errors[name]) setErrors((current) => ({ ...current, [name]: "" }));
      }}
      error={Boolean(errors[name])}
      helperText={errors[name] || extra.helper}
      slotProps={{
        htmlInput: { inputMode: extra.inputMode, spellCheck: false, autoComplete: "off" },
      }}
      fullWidth
    />
  );
  const date = (name: string) => (
    <DateField
      key={name}
      id={`leg-transport-${name}`}
      label={t(`legTransport.field.${name}`)}
      value={values[name]}
      onChange={(iso) => set(name, iso)}
      fullWidth
    />
  );
  const group = (key: string, children: ReactNode) => (
    <Stack component="fieldset" spacing={2} sx={{ border: 0, p: 0, m: 0 }}>
      <Typography component="legend" variant="subtitle2" sx={{ mb: 1 }}>
        {t(`legTransport.groups.${key}`)}
      </Typography>
      {children}
    </Stack>
  );

  const submit = () => {
    const found = validate(values, t);
    setErrors(found);
    if (Object.keys(found).length > 0) {
      setOpen(true);
      return;
    }
    save.mutate();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md" aria-labelledby="leg-transport-title">
      <form
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <DialogTitle id="leg-transport-title">
          {`${t("legTransport.dialogTitle")} · ${leg.sequenceNo}`}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <FormControl>
              <FormLabel id="leg-transport-mode-label">{t("legTransport.mode")}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="leg-transport-mode-label"
                value={mode}
                onChange={(event) => {
                  const next = event.target.value as TransportMode;
                  setMode(next);
                  if (next !== "ROAD") setOpen(true);
                }}
              >
                {TRANSPORT_MODES.map((item) => (
                  <FormControlLabel
                    key={item}
                    value={item}
                    control={<Radio />}
                    label={t(`legTransport.modes.${item}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            <Accordion
              expanded={open}
              onChange={(_, expanded) => setOpen(expanded)}
              disableGutters
              variant="outlined"
            >
              <AccordionSummary
                expandIcon={<ExpandMoreIcon />}
                aria-controls="leg-transport-details"
                id="leg-transport-details-header"
              >
                <Typography component="span" sx={{ fontWeight: 600 }}>
                  {t("legTransport.details")}
                </Typography>
              </AccordionSummary>
              <AccordionDetails id="leg-transport-details">
                <Stack spacing={3}>
                  <Alert severity="info">{t("legTransport.detailsHint")}</Alert>
                  {group(
                    "container",
                    <>
                      {text("containerNo")}
                      {text("containerType")}
                      {date("vesselDepartureDate")}
                    </>,
                  )}
                  {group(
                    "customs",
                    <>
                      {text("billOfLadingType")}
                      {text("insuranceType")}
                      {text("deliveryNo")}
                      {text("batchNo")}
                      {text("palletCount", { inputMode: "numeric" })}
                      {text("boxCount", { inputMode: "numeric" })}
                    </>,
                  )}
                  {group(
                    "scale",
                    <>
                      {text("emptyWeightKg", { inputMode: "decimal" })}
                      {date("emptyWeighedAt")}
                      {text("fullWeightKg", { inputMode: "decimal" })}
                      {date("fullWeighedAt")}
                      {text("grossKg", { inputMode: "decimal" })}
                      {text("netKg", { inputMode: "decimal" })}
                    </>,
                  )}
                  {group(
                    "tracking",
                    <>
                      {text("trackingCompany")}
                      {text("trackingNo")}
                      {text("trackingUrl", { helper: t("legTransport.hint.trackingUrl") })}
                      {URL_PATTERN.test(values.trackingUrl) && (
                        <Link href={values.trackingUrl} target="_blank" rel="noopener noreferrer">
                          {t("legTransport.openTracking")}
                        </Link>
                      )}
                    </>,
                  )}
                  {group(
                    "second",
                    <>
                      {text("secondCarrierName")}
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                        {text("secondCarrierAmount", {
                          inputMode: "decimal",
                          helper: t("legTransport.hint.secondCarrierAmount"),
                        })}
                        <TextField
                          select
                          id="leg-transport-secondCarrierCurrency"
                          label={t("legTransport.field.secondCarrierCurrency")}
                          value={values.secondCarrierCurrency}
                          onChange={(event) => set("secondCarrierCurrency", event.target.value)}
                          sx={{ minWidth: 140 }}
                        >
                          {(currencies.data ?? [{ code: "TRY" }]).map((c) => (
                            <MenuItem key={c.code} value={c.code}>
                              {c.code}
                            </MenuItem>
                          ))}
                        </TextField>
                      </Stack>
                    </>,
                  )}
                </Stack>
              </AccordionDetails>
            </Accordion>
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
