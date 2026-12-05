import {
  Alert,
  AlertTitle,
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
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { SearchSelectField } from "../../../components/SearchSelectField";
import { ApiError, apiGet, apiRequest } from "../../../api/client";
import type { TrackingOdometer } from "../../integrations/types";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { formatDate, useBranchOptions, useCan, useCurrencies } from "../../finance/common";
import { blankToNull, focusFirstError } from "../maintenance/formUtils";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import { useDriverOptions, useTrailerOptions } from "../vehicleApi";
import { useAvailability, useAvailabilityOptions } from "../availabilityOptions";
import { TOURS_KEY, TOURS_PATH, numberOrNull } from "./tourApi";
import type { TourShipmentDraft, VehicleTour } from "./tourTypes";
import { FieldGrid } from "../../../components/FieldGrid";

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

/** 409 TOUR_OVERLAP: aynı çekicide tarihleri çakışan tur (K12b; uçlar dahil). */
function isOverlap(error: unknown) {
  return error instanceof ApiError && error.body.code === "TOUR_OVERLAP";
}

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
 *
 * <p>DA-22: yeni turda sefer seçilebilir (tura bağlı olmayanlar); seçilen seferin çekici, dorse,
 * şoför, iş yeri ve tarihleri forma dolar, güzergâh salt okunur görünür, kayıtta sefer aynı işlemde
 * tura bağlanır. {@code shipmentId} verilirse (sefer kârlılığından "Tur aç") o sefer seçili gelir.
 */
export function TourDialog({
  tour,
  shipmentId: fromShipment,
  onClose,
  onSaved,
}: {
  tour?: VehicleTour;
  /** Yeni turda önceden seçili sefer. */
  shipmentId?: string;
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
  const [overlapAt, setOverlapAt] = useState<string | null>(null);
  const [shipmentId, setShipmentId] = useState(fromShipment ?? "");

  // DA-22: tura bağlı olmayan seferler (son 50); seçilen sefer turu önceden doldurur.
  const drafts = useQuery({
    queryKey: [...TOURS_KEY, "shipment-drafts", fromShipment ?? ""],
    queryFn: () =>
      apiGet<TourShipmentDraft[]>(
        `${TOURS_PATH}/shipment-drafts${fromShipment ? `?shipmentId=${fromShipment}` : ""}`,
      ),
    enabled: !tour,
  });
  const draftList = Array.isArray(drafts.data) ? drafts.data : [];
  const draft = draftList.find((d) => d.shipmentId === shipmentId) ?? null;
  const applyDraft = (d: TourShipmentDraft) => {
    if (d.branchId && branchList.some((b) => b.value === d.branchId)) setBranchId(d.branchId);
    if (d.tractorId) setTractorId(d.tractorId);
    setTrailerId(d.trailerId ?? "");
    setDriverId(d.driverId ?? "");
    if (d.startDate) setStartDate(d.startDate);
    if (d.endDate ?? d.startDate) setEndDate((d.endDate ?? d.startDate) as string);
  };
  const applied = useRef(false);
  useEffect(() => {
    if (applied.current || !fromShipment || !Array.isArray(drafts.data)) return;
    const own = drafts.data.find((d) => d.shipmentId === fromShipment);
    applied.current = true;
    if (own) applyDraft(own);
    // applyDraft yalnız ilk yanıtta bir kez uygulanır.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [drafts.data, fromShipment]);

  // DA-21c: takip cihazının km sayacından tur aralığındaki km; yalnız öneri, elle uygulanır.
  const trackingRange = tractorId && startDate && (!endDate || endDate >= startDate);
  const trackingKm = useQuery({
    queryKey: ["tour", "tracking-km", tractorId, startDate, endDate],
    queryFn: () =>
      apiGet<TrackingOdometer>(
        `/integration/gps/vehicles/${tractorId}/odometer?from=${startDate}${endDate ? `&to=${endDate}` : ""}`,
      ),
    enabled: Boolean(trackingRange),
    retry: false,
  });
  const trackingDistance = trackingRange ? (trackingKm.data?.distanceKm ?? null) : null;

  const tractors = (vehicles.data ?? []).filter((v) => v.kind !== "TRAILER");
  // 2026-12-02: tur tarihlerinde seferde, izinde ya da belgesi engelleyenler varsayılan gizlenir.
  const vehicleAvailability = useAvailability("VEHICLE", startDate, endDate);
  const driverAvailability = useAvailability("DRIVER", startDate, endDate);
  const tractorOptions = useAvailabilityOptions(
    tractors.map((v) => ({ value: v.id, label: v.plate })),
    vehicleAvailability.data,
  );
  const trailerOptions = useAvailabilityOptions(
    (trailers.data ?? []).map((v) => ({ value: v.id, label: v.plate })),
    vehicleAvailability.data,
  );
  const driverOptions = useAvailabilityOptions(
    (drivers.data ?? []).map((d) => ({ value: d.id, label: d.fullName })),
    driverAvailability.data,
  );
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
    onMutate: () => setOverlapAt(null),
    mutationFn: () => {
      const reefer = numberOrNull(numbers.reeferValue);
      const body = {
        branchId: chosenBranch,
        tractorId,
        shipmentId: tour ? null : blankToNull(shipmentId),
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
    onError: (error) => {
      if (isOverlap(error)) {
        setOverlapAt(`${tractorId}|${startDate}|${endDate}`);
        document.getElementById("tur-gidis")?.focus();
      }
    },
  });
  // Çakışma uyarısı yalnız gönderilen çekici/tarihler değişmedikçe alanlarda kalır.
  const overlap =
    save.isError && isOverlap(save.error) && overlapAt === `${tractorId}|${startDate}|${endDate}`;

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
          <FieldGrid>
            {save.isError && isOverlap(save.error) ? (
              <Alert severity="error" role="alert" data-testid="tur-cakisma">
                <AlertTitle>{t(`${S}.overlapTitle`)}</AlertTitle>
                {(save.error as ApiError).message}
                <div>{t(`${S}.overlapHint`)}</div>
              </Alert>
            ) : (
              save.isError && <ErrorState error={save.error} />
            )}
            {!tour && (
              <SearchSelectField
                id="tur-sefer"
                label={t(`${S}.shipment`)}
                value={shipmentId}
                onChange={(value) => {
                  setShipmentId(value);
                  const picked = draftList.find((d) => d.shipmentId === value);
                  if (picked) applyDraft(picked);
                }}
                options={draftList.map((d) => ({
                  value: d.shipmentId,
                  label: [d.number, d.tractorPlate, d.customerName].filter(Boolean).join(" · "),
                  hint: [d.origin, d.destination].filter(Boolean).join(" → ") || undefined,
                }))}
                placeholder={t(`${S}.shipmentNone`)}
                helperText={t(`${S}.shipmentHelp`)}
              />
            )}
            {draft && (
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  label={t(`${S}.route`)}
                  value={[draft.origin ?? "—", draft.destination ?? "—"].join(" → ")}
                  slotProps={{ input: { readOnly: true } }}
                />
                <TextField
                  fullWidth
                  label={t(`${S}.customer`)}
                  value={draft.customerName ?? "—"}
                  slotProps={{ input: { readOnly: true } }}
                />
              </Stack>
            )}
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
              <SearchSelectField
                id="tur-cekici"
                label={t(`${S}.tractor`)}
                required
                value={tractorId}
                onChange={(value) => {
                  const id = value;
                  setTractorId(id);
                  const own = vehicles.data?.find((v) => v.id === id)?.branchId;
                  if (own && branchList.some((b) => b.value === own)) setBranchId(own);
                }}
                error={touched && errors.tractor}
                helperText={touched && errors.tractor ? req : undefined}
                options={tractorOptions}
              />
              <SearchSelectField
                id="tur-dorse"
                label={t(`${S}.trailer`)}
                value={trailerId}
                onChange={(value) => setTrailerId(value)}
                options={trailerOptions}
                placeholder={t(`${S}.none`)}
              />
              <SearchSelectField
                id="tur-sofor"
                label={t(`${S}.driver`)}
                value={driverId}
                onChange={(value) => setDriverId(value)}
                options={driverOptions}
                placeholder={t(`${S}.none`)}
              />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateField
                id="tur-gidis"
                label={t(`${S}.startDate`)}
                required
                fullWidth
                value={startDate}
                onChange={setStartDate}
                error={(touched && errors.start) || overlap}
                helperText={
                  touched && errors.start ? req : overlap ? t(`${S}.overlapField`) : undefined
                }
              />
              <DateField
                id="tur-donus"
                label={t(`${S}.endDate`)}
                required
                fullWidth
                value={endDate}
                onChange={setEndDate}
                error={(touched && errors.end) || overlap}
                helperText={
                  touched && errors.end
                    ? endDate === ""
                      ? req
                      : t(`${S}.endBeforeStart`)
                    : overlap
                      ? t(`${S}.overlapField`)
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
            {trackingDistance !== null && trackingKm.data && (
              <Alert
                severity="info"
                data-testid="tur-takip-km"
                action={
                  <Button
                    color="inherit"
                    size="small"
                    onClick={() =>
                      setNumbers((prev) => ({ ...prev, telemetryKm: text(trackingDistance) }))
                    }
                  >
                    {t(`${S}.trackingKmUse`)}
                  </Button>
                }
              >
                {t(`${S}.trackingKm`, {
                  km: String(trackingDistance).replace(".", ","),
                  from: formatDate(trackingKm.data.from),
                  to: formatDate(trackingKm.data.to),
                })}
              </Alert>
            )}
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
