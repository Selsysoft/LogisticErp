import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { useBranchOptions, useCan, useCurrencies } from "../../finance/common";
import { blankToNull, focusFirstError } from "../maintenance/formUtils";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import { useDriverOptions, useTrailerOptions } from "../vehicleApi";
import { TOURS_KEY, TOURS_PATH, numberOrNull } from "./tourApi";
import type { VehicleTour } from "./tourTypes";

const S = "tours.form";

/** Sayı alanları (litre, km, saat, oran): boş = null, eksi ya da okunamayan = hata. */
const NUMBER_FIELDS = [
  "startTankLiters",
  "endTankLiters",
  "tankPrice",
  "telemetryLiters",
  "telemetryKm",
  "reeferValue",
  "reeferLitersPerUnit",
  "heaterLiters",
  "shortageToleranceLiters",
] as const;
type NumberField = (typeof NUMBER_FIELDS)[number];

const text = (value: number | null | undefined) =>
  value === null || value === undefined ? "" : String(value).replace(".", ",");

function invalidNumber(raw: string) {
  if (raw.trim() === "") return false;
  const value = numberOrNull(raw);
  return value === null || value < 0;
}

/**
 * Tur oluşturma/düzenleme (K12; 14 §5.8): çekici, dorse, şoför, tarihler, görüntü para birimi (USD
 * varsayılan), mazot (gidiş/dönüş depo litresi, depo fiyatı — boşsa otomatik), Seyir tüketimi ve km,
 * frigo motor saati ya da gün + litre oranı, Webasto litresi, açık toleransı ve not. Depo fiyatı
 * mali alan: FINANCIAL_VIEW yoksa alan gösterilmez.
 */
export function TourDialog({
  tour,
  onClose,
  onSaved,
}: {
  tour?: VehicleTour;
  onClose: () => void;
  onSaved: (saved: VehicleTour) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canFinance = useCan("FINANCIAL_VIEW");
  const vehicles = useVehicleOptions();
  const trailers = useTrailerOptions(true);
  const drivers = useDriverOptions(true);
  const currencies = useCurrencies();
  const { optionsFor } = useBranchOptions();
  const branchList = optionsFor(tour?.branchId);
  const [branchId, setBranchId] = useState(tour?.branchId ?? "");
  const [tractorId, setTractorId] = useState(tour?.tractorId ?? "");
  const [trailerId, setTrailerId] = useState(tour?.trailerId ?? "");
  const [driverId, setDriverId] = useState(tour?.driverId ?? "");
  const [startDate, setStartDate] = useState(tour?.startDate ?? "");
  const [endDate, setEndDate] = useState(tour?.endDate ?? "");
  const [displayCurrency, setDisplayCurrency] = useState(tour?.displayCurrency ?? "USD");
  const [tankPriceCurrency, setTankPriceCurrency] = useState(tour?.tankPriceCurrency ?? "");
  const [reeferMode, setReeferMode] = useState<"HOURS" | "DAYS">(
    tour?.reeferDays != null && tour.reeferHours == null ? "DAYS" : "HOURS",
  );
  const [numbers, setNumbers] = useState<Record<NumberField, string>>({
    startTankLiters: text(tour?.startTankLiters),
    endTankLiters: text(tour?.endTankLiters),
    tankPrice: text(tour?.tankPrice),
    telemetryLiters: text(tour?.telemetryLiters),
    telemetryKm: text(tour?.telemetryKm),
    reeferValue: text(tour?.reeferHours ?? tour?.reeferDays),
    reeferLitersPerUnit: text(tour?.reeferLitersPerUnit),
    heaterLiters: text(tour?.heaterLiters),
    shortageToleranceLiters: text(tour?.shortageToleranceLiters),
  });
  const [note, setNote] = useState(tour?.note ?? "");
  const [touched, setTouched] = useState(false);

  const tractors = (vehicles.data ?? []).filter((v) => v.kind !== "TRAILER");
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const errors = {
    branch: chosenBranch === "",
    tractor: tractorId === "",
    start: startDate === "",
    end: endDate === "" || (startDate !== "" && endDate < startDate),
    ...Object.fromEntries(NUMBER_FIELDS.map((field) => [field, invalidNumber(numbers[field])])),
  } as Record<string, boolean>;
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: () => {
      const reefer = numberOrNull(numbers.reeferValue);
      const body = {
        branchId: chosenBranch,
        tractorId,
        trailerId: blankToNull(trailerId),
        driverId: blankToNull(driverId),
        startDate,
        endDate,
        displayCurrency,
        startTankLiters: numberOrNull(numbers.startTankLiters),
        endTankLiters: numberOrNull(numbers.endTankLiters),
        tankPrice: numberOrNull(numbers.tankPrice),
        tankPriceCurrency: blankToNull(tankPriceCurrency),
        telemetryLiters: numberOrNull(numbers.telemetryLiters),
        telemetryKm: numberOrNull(numbers.telemetryKm),
        reeferHours: reeferMode === "HOURS" ? reefer : null,
        reeferDays: reeferMode === "DAYS" ? reefer : null,
        reeferLitersPerUnit: numberOrNull(numbers.reeferLitersPerUnit),
        heaterLiters: numberOrNull(numbers.heaterLiters),
        shortageToleranceLiters: numberOrNull(numbers.shortageToleranceLiters),
        note: blankToNull(note.trim()),
      };
      return tour
        ? apiRequest<VehicleTour>("PUT", `${TOURS_PATH}/${tour.id}`, body)
        : apiRequest<VehicleTour>("POST", TOURS_PATH, body);
    },
    onSuccess: (saved) => {
      void client.invalidateQueries({ queryKey: TOURS_KEY });
      onSaved(saved);
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [string, string][] = [
        ["branch", "tur-isyeri"],
        ["tractor", "tur-cekici"],
        ["start", "tur-gidis"],
        ["end", "tur-donus"],
        ...NUMBER_FIELDS.map((field): [string, string] => [field, `tur-${field}`]),
      ];
      focusFirstError(order.filter(([key]) => errors[key]).map(([, id]) => id));
      return;
    }
    save.mutate();
  };

  const req = t(`${S}.required`);
  const numberField = (field: NumberField, label: string, helper?: string) => (
    <TextField
      id={`tur-${field}`}
      fullWidth
      label={label}
      value={numbers[field]}
      onChange={(event) => setNumbers((prev) => ({ ...prev, [field]: event.target.value }))}
      error={touched && errors[field]}
      helperText={touched && errors[field] ? t(`${S}.number`) : helper}
      slotProps={{ htmlInput: { inputMode: "decimal" } }}
    />
  );
  const currencyCodes = (currencies.data ?? [{ code: "USD", name: "USD" }]).map((c) => c.code);
  const title = tour ? t(`${S}.editTitle`) : t(`${S}.createTitle`);

  return (
    <Dialog open fullWidth maxWidth="md" onClose={onClose} aria-labelledby="tur-form-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="tur-form-baslik">{title}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            {branchList.length > 1 && (
              <TextField
                id="tur-isyeri"
                select
                required
                label={t(`${S}.branch`)}
                value={chosenBranch}
                onChange={(event) => setBranchId(event.target.value)}
                error={touched && errors.branch}
                helperText={touched && errors.branch ? req : undefined}
              >
                {branchList.map((b) => (
                  <MenuItem key={b.value} value={b.value}>
                    {b.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {branchList.length <= 1 && touched && errors.branch && (
              <Typography color="error" role="alert">
                {`${t(`${S}.branch`)}: ${req}`}
              </Typography>
            )}
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="tur-cekici"
                select
                required
                fullWidth
                label={t(`${S}.tractor`)}
                value={tractorId}
                onChange={(event) => {
                  const id = event.target.value;
                  setTractorId(id);
                  const own = vehicles.data?.find((v) => v.id === id)?.branchId;
                  if (own && branchList.some((b) => b.value === own)) setBranchId(own);
                }}
                error={touched && errors.tractor}
                helperText={touched && errors.tractor ? req : undefined}
              >
                {tractors.map((v) => (
                  <MenuItem key={v.id} value={v.id}>
                    {v.plate}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                id="tur-dorse"
                select
                fullWidth
                label={t(`${S}.trailer`)}
                value={trailerId}
                onChange={(event) => setTrailerId(event.target.value)}
              >
                <MenuItem value="">{t(`${S}.none`)}</MenuItem>
                {(trailers.data ?? []).map((v) => (
                  <MenuItem key={v.id} value={v.id}>
                    {v.plate}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                id="tur-sofor"
                select
                fullWidth
                label={t(`${S}.driver`)}
                value={driverId}
                onChange={(event) => setDriverId(event.target.value)}
              >
                <MenuItem value="">{t(`${S}.none`)}</MenuItem>
                {(drivers.data ?? []).map((d) => (
                  <MenuItem key={d.id} value={d.id}>
                    {d.fullName}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateField
                id="tur-gidis"
                label={t(`${S}.startDate`)}
                required
                fullWidth
                value={startDate}
                onChange={setStartDate}
                error={touched && errors.start}
                helperText={touched && errors.start ? req : undefined}
              />
              <DateField
                id="tur-donus"
                label={t(`${S}.endDate`)}
                required
                fullWidth
                value={endDate}
                onChange={setEndDate}
                error={touched && errors.end}
                helperText={
                  touched && errors.end
                    ? endDate === ""
                      ? req
                      : t(`${S}.endBeforeStart`)
                    : undefined
                }
              />
              <TextField
                id="tur-para"
                select
                fullWidth
                label={t(`${S}.displayCurrency`)}
                value={displayCurrency}
                onChange={(event) => setDisplayCurrency(event.target.value)}
              >
                {currencyCodes.map((code) => (
                  <MenuItem key={code} value={code}>
                    {code}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <Typography variant="subtitle2" component="h3">
              {t(`${S}.fuelGroup`)}
            </Typography>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {numberField("startTankLiters", t(`${S}.startTank`))}
              {numberField("endTankLiters", t(`${S}.endTank`))}
            </Stack>
            {canFinance && (
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                {numberField("tankPrice", t(`${S}.tankPrice`), t(`${S}.tankPriceHelp`))}
                <TextField
                  id="tur-depo-para"
                  select
                  fullWidth
                  label={t(`${S}.tankPriceCurrency`)}
                  value={tankPriceCurrency}
                  onChange={(event) => setTankPriceCurrency(event.target.value)}
                >
                  <MenuItem value="">{t(`${S}.none`)}</MenuItem>
                  {currencyCodes.map((code) => (
                    <MenuItem key={code} value={code}>
                      {code}
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
            )}
            <Typography variant="subtitle2" component="h3">
              {t(`${S}.telemetryGroup`)}
            </Typography>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {numberField("telemetryLiters", t(`${S}.telemetryLiters`))}
              {numberField("telemetryKm", t(`${S}.telemetryKm`))}
            </Stack>
            <FormControl>
              <FormLabel id="tur-frigo-etiket">{t(`${S}.reeferMode`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="tur-frigo-etiket"
                value={reeferMode}
                onChange={(event) => setReeferMode(event.target.value as "HOURS" | "DAYS")}
              >
                <FormControlLabel value="HOURS" control={<Radio />} label={t(`${S}.reeferHours`)} />
                <FormControlLabel value="DAYS" control={<Radio />} label={t(`${S}.reeferDays`)} />
              </RadioGroup>
            </FormControl>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {numberField(
                "reeferValue",
                `${t(`${S}.reeferValue`)} (${
                  reeferMode === "HOURS" ? t(`${S}.reeferHours`) : t(`${S}.reeferDays`)
                })`,
              )}
              {numberField("reeferLitersPerUnit", t(`${S}.reeferRate`))}
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {numberField("heaterLiters", t(`${S}.heaterLiters`))}
              {numberField("shortageToleranceLiters", t(`${S}.tolerance`))}
            </Stack>
            <TextField
              id="tur-not"
              label={t(`${S}.note`)}
              value={note}
              multiline
              minRows={2}
              onChange={(event) => setNote(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 1000 } }}
            />
          </Stack>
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
