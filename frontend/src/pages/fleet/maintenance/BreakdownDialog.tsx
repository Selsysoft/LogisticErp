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
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { useBranchOptions, useCan } from "../../finance/common";
import type { ShipmentListResponse } from "../../operations/types";
import { blankToNull, focusFirstError } from "./formUtils";
import {
  BREAKDOWN_LOCATIONS,
  BREAKDOWN_TYPES,
  type Breakdown,
  useVehicleOptions,
} from "./maintenanceApi";
import { instantToLocal, localToInstant, serviceRangeError } from "./maintenanceRules";

const S = "maintenance.breakdowns";

/** `datetime-local` alanı: etiket her zaman üstte (tarayıcı biçimi yerel saattir). */
function DateTimeField({
  id,
  label,
  value,
  onChange,
  required,
  error,
  helperText,
}: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  required?: boolean;
  error?: boolean;
  helperText?: string;
}) {
  return (
    <TextField
      id={id}
      type="datetime-local"
      required={required}
      fullWidth
      label={label}
      value={value}
      onChange={(event) => onChange(event.target.value)}
      error={error}
      helperText={helperText}
      slotProps={{ inputLabel: { shrink: true } }}
    />
  );
}

/**
 * Arıza/duruş kaydı (P7-F4, 7.14): zaman, tür, yolda/tesiste, servise giriş–çıkış, etkilenen sefer.
 * `breakdown` verilirse düzenleme (PUT), yoksa yeni kayıt. Çıkış boşsa duruş sürüyor sayılır.
 */
export function BreakdownDialog({
  breakdown,
  onClose,
  onSaved,
}: {
  breakdown: Breakdown | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const vehicles = useVehicleOptions();
  const { optionsFor } = useBranchOptions();
  const canShipment = useCan("SHIPMENT_VIEW");
  const shipments = useQuery({
    queryKey: ["shipment", "shipments", "expense-options"],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        "/shipment/shipments?statusGroup=NOT_DELIVERED&statusGroup=DELIVERED&size=200&sort=plannedPickup,desc",
      ),
    select: (page) =>
      page.content.filter((row) => row.status !== "CLOSED" && row.status !== "CANCELLED"),
    enabled: canShipment,
  });
  const [vehicleId, setVehicleId] = useState(breakdown?.vehicleId ?? "");
  const [branchId, setBranchId] = useState(breakdown?.branchId ?? "");
  const [type, setType] = useState<string>(breakdown?.type ?? "ENGINE");
  const [occurredAt, setOccurredAt] = useState(instantToLocal(breakdown?.occurredAt));
  const [locationKind, setLocationKind] = useState<string>(breakdown?.locationKind ?? "ON_ROAD");
  const [location, setLocation] = useState(breakdown?.location ?? "");
  const [serviceIn, setServiceIn] = useState(instantToLocal(breakdown?.serviceInAt));
  const [serviceOut, setServiceOut] = useState(instantToLocal(breakdown?.serviceOutAt));
  const [shipmentId, setShipmentId] = useState(breakdown?.shipmentId ?? "");
  const [description, setDescription] = useState(breakdown?.description ?? "");
  const [touched, setTouched] = useState(false);

  const branchList = optionsFor(breakdown?.branchId);
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const rangeError = serviceRangeError(serviceIn, serviceOut);
  const errors = {
    vehicle: vehicleId === "",
    branch: chosenBranch === "",
    occurredAt: occurredAt === "",
    range: rangeError,
  };
  const invalid = errors.vehicle || errors.branch || errors.occurredAt || errors.range !== null;

  const save = useMutation({
    mutationFn: () => {
      const body = {
        vehicleId,
        branchId: chosenBranch,
        type,
        occurredAt: localToInstant(occurredAt),
        locationKind,
        location: blankToNull(location.trim()),
        serviceInAt: localToInstant(serviceIn),
        serviceOutAt: localToInstant(serviceOut),
        shipmentId: shipmentId === "" ? null : shipmentId,
        description: blankToNull(description.trim()),
      };
      return breakdown
        ? apiRequest("PUT", `/fleet/maintenance/breakdowns/${breakdown.id}`, body)
        : apiRequest("POST", "/fleet/maintenance/breakdowns", body);
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onSaved();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.vehicle, "ariza-arac"],
        [errors.branch, "ariza-isyeri"],
        [errors.occurredAt, "ariza-zaman"],
        [errors.range !== null, errors.range === "outWithoutIn" ? "ariza-giris" : "ariza-cikis"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const req = t(`${S}.required`);
  const plates = vehicles.data?.find((v) => v.id === vehicleId)?.plate ?? "";
  const shipmentOptions = shipments.data ?? [];
  const own = plates ? shipmentOptions.filter((row) => row.vehiclePlates?.includes(plates)) : [];
  const shipmentList = own.length > 0 ? own : shipmentOptions;

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="ariza-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="ariza-baslik">{t(breakdown ? `${S}.edit` : `${S}.add`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="ariza-arac"
                select
                required
                fullWidth
                label={t(`${S}.field.vehicle`)}
                value={vehicleId}
                onChange={(event) => {
                  const id = event.target.value;
                  setVehicleId(id);
                  setShipmentId("");
                  const ownBranch = vehicles.data?.find((v) => v.id === id)?.branchId;
                  if (ownBranch && branchList.some((b) => b.value === ownBranch)) {
                    setBranchId(ownBranch);
                  }
                }}
                error={touched && errors.vehicle}
                helperText={touched && errors.vehicle ? req : undefined}
              >
                {(vehicles.data ?? []).map((v) => (
                  <MenuItem key={v.id} value={v.id}>
                    {v.plate}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                id="ariza-isyeri"
                select
                required
                fullWidth
                label={t(`${S}.field.branch`)}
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
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="ariza-tur"
                select
                required
                fullWidth
                label={t(`${S}.field.type`)}
                value={type}
                onChange={(event) => setType(event.target.value)}
              >
                {BREAKDOWN_TYPES.map((value) => (
                  <MenuItem key={value} value={value}>
                    {t(`${S}.type.${value}`)}
                  </MenuItem>
                ))}
              </TextField>
              <DateTimeField
                id="ariza-zaman"
                required
                label={t(`${S}.field.occurredAt`)}
                value={occurredAt}
                onChange={setOccurredAt}
                error={touched && errors.occurredAt}
                helperText={touched && errors.occurredAt ? req : undefined}
              />
            </Stack>
            <FormControl>
              <FormLabel id="ariza-yer-etiket">{t(`${S}.field.locationKind`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="ariza-yer-etiket"
                value={locationKind}
                onChange={(event) => setLocationKind(event.target.value)}
              >
                {BREAKDOWN_LOCATIONS.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`${S}.locationKind.${value}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            <TextField
              id="ariza-yer"
              label={t(`${S}.field.location`)}
              value={location}
              onChange={(event) => setLocation(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateTimeField
                id="ariza-giris"
                label={t(`${S}.field.serviceInAt`)}
                value={serviceIn}
                onChange={setServiceIn}
                error={touched && errors.range === "outWithoutIn"}
                helperText={
                  touched && errors.range === "outWithoutIn" ? t(`${S}.outWithoutIn`) : undefined
                }
              />
              <DateTimeField
                id="ariza-cikis"
                label={t(`${S}.field.serviceOutAt`)}
                value={serviceOut}
                onChange={setServiceOut}
                error={touched && errors.range === "outBeforeIn"}
                helperText={
                  touched && errors.range === "outBeforeIn"
                    ? t(`${S}.outBeforeIn`)
                    : t(`${S}.serviceOutHint`)
                }
              />
            </Stack>
            {canShipment && (
              <TextField
                id="ariza-sefer"
                select
                label={t(`${S}.field.shipment`)}
                value={shipmentId}
                onChange={(event) => setShipmentId(event.target.value)}
                helperText={t(`${S}.shipmentHint`)}
              >
                <MenuItem value="">—</MenuItem>
                {breakdown?.shipmentId &&
                  !shipmentList.some((row) => row.id === breakdown.shipmentId) && (
                    <MenuItem value={breakdown.shipmentId}>
                      {breakdown.shipmentNumber ?? breakdown.shipmentId}
                    </MenuItem>
                  )}
                {shipmentList.map((row) => (
                  <MenuItem key={row.id} value={row.id}>
                    {`${row.number} · ${row.origin} → ${row.destination}`}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField
              id="ariza-aciklama"
              label={t(`${S}.field.description`)}
              value={description}
              multiline
              minRows={2}
              onChange={(event) => setDescription(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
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
