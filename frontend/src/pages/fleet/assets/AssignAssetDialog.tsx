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
import { useDriverOptions } from "../../../components/costs/costsApi";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { today } from "../../finance/common";
import { blankToNull, focusFirstError } from "../maintenance/formUtils";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import { type FleetAsset, isSerial, useAssignableAssets } from "./assetApi";

const S = "assets.assign";
type TargetKind = "VEHICLE" | "DRIVER";

/** Hedef sabitse (araç ya da sürücü çekmecesinden) hedef türü/seçimi gösterilmez. */
export interface FixedTarget {
  kind: TargetKind;
  id: string;
  label: string;
}

/**
 * Zimmet ver (P7-F5, 8.2): demirbaş (kartta sabit, çekmecede seçilir), hedef türü + hedef, araç
 * hedefinde isteğe bağlı sürücü, adet (seri numaralı kalemde alan yok; adet 1) ve tarih. Eldeki
 * adedi aşan istek istemcide de engellenir; kesin kural sunucudadır.
 */
export function AssignAssetDialog({
  asset,
  target,
  onClose,
}: {
  asset?: FleetAsset;
  target?: FixedTarget;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const assets = useAssignableAssets(asset === undefined);
  const vehicles = useVehicleOptions();
  const drivers = useDriverOptions();
  const [assetId, setAssetId] = useState(asset?.id ?? "");
  const [kind, setKind] = useState<TargetKind>(target?.kind ?? "VEHICLE");
  const [targetId, setTargetId] = useState(target?.id ?? "");
  const [driverId, setDriverId] = useState("");
  const [quantity, setQuantity] = useState("1");
  const [date, setDate] = useState(today());
  const [notes, setNotes] = useState("");
  const [touched, setTouched] = useState(false);

  const chosen = asset ?? assets.data?.find((candidate) => candidate.id === assetId);
  const serial = chosen ? isSerial(chosen) : false;
  const available = chosen?.availableQuantity ?? 0;
  const quantityNumber = serial ? 1 : Number(quantity);
  const errors = {
    asset: chosen === undefined,
    target: targetId === "",
    quantity:
      chosen !== undefined &&
      (!Number.isInteger(quantityNumber) || quantityNumber < 1 || quantityNumber > available),
    date: date === "",
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: () =>
      apiRequest("POST", `/fleet/assets/${chosen?.id}/assignments`, {
        vehicleId: kind === "VEHICLE" ? targetId : null,
        driverId: kind === "DRIVER" ? targetId : blankToNull(driverId),
        quantity: quantityNumber,
        date,
        notes: blankToNull(notes.trim()),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onClose();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.asset, "zimmet-demirbas"],
        [errors.target, "zimmet-hedef"],
        [errors.quantity, "zimmet-adet"],
        [errors.date, "zimmet-tarih"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const required = t("assets.required");
  const targetOptions =
    kind === "VEHICLE"
      ? (vehicles.data ?? []).map((v) => ({ id: v.id, label: v.plate }))
      : (drivers.data ?? []).map((d) => ({ id: d.id, label: d.fullName }));

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="zimmet-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="zimmet-baslik">{t(`${S}.title`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            {asset ? (
              <Typography variant="body2" color="text.secondary">
                {t(`${S}.intro`, { name: asset.name, available: asset.availableQuantity })}
              </Typography>
            ) : (
              <TextField
                id="zimmet-demirbas"
                select
                required
                label={t(`${S}.asset`)}
                value={assetId}
                onChange={(event) => setAssetId(event.target.value)}
                error={touched && errors.asset}
                helperText={touched && errors.asset ? required : undefined}
              >
                {(assets.data ?? []).map((candidate) => (
                  <MenuItem key={candidate.id} value={candidate.id}>
                    {candidate.name} ({candidate.availableQuantity})
                  </MenuItem>
                ))}
              </TextField>
            )}
            {!target && (
              <FormControl>
                <FormLabel id="zimmet-tur-etiket">{t(`${S}.targetKind`)}</FormLabel>
                <RadioGroup
                  row
                  aria-labelledby="zimmet-tur-etiket"
                  value={kind}
                  onChange={(event) => {
                    setKind(event.target.value as TargetKind);
                    setTargetId("");
                    setDriverId("");
                  }}
                >
                  <FormControlLabel value="VEHICLE" control={<Radio />} label={t(`${S}.VEHICLE`)} />
                  <FormControlLabel value="DRIVER" control={<Radio />} label={t(`${S}.DRIVER`)} />
                </RadioGroup>
              </FormControl>
            )}
            {target ? (
              <Typography variant="body2">
                {t(`${S}.${target.kind}`)}: <strong>{target.label}</strong>
              </Typography>
            ) : (
              <TextField
                id="zimmet-hedef"
                select
                required
                label={t(`${S}.${kind === "VEHICLE" ? "vehicle" : "driver"}`)}
                value={targetId}
                onChange={(event) => setTargetId(event.target.value)}
                error={touched && errors.target}
                helperText={touched && errors.target ? required : undefined}
              >
                {targetOptions.map((option) => (
                  <MenuItem key={option.id} value={option.id}>
                    {option.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {kind === "VEHICLE" && (
              <TextField
                id="zimmet-surucu"
                select
                label={t(`${S}.driverOptional`)}
                value={driverId}
                onChange={(event) => setDriverId(event.target.value)}
              >
                <MenuItem value="">—</MenuItem>
                {(drivers.data ?? []).map((driver) => (
                  <MenuItem key={driver.id} value={driver.id}>
                    {driver.fullName}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {chosen && serial && (
              <Typography variant="body2" color="text.secondary">
                {t(`${S}.serialQuantity`)}
              </Typography>
            )}
            {chosen && !serial && (
              <TextField
                id="zimmet-adet"
                label={t(`${S}.quantity`)}
                value={quantity}
                onChange={(event) => setQuantity(event.target.value)}
                error={touched && errors.quantity}
                helperText={
                  touched && errors.quantity && available === 0
                    ? t(`${S}.noStock`)
                    : t(`${S}.quantityMax`, { max: available })
                }
                slotProps={{ htmlInput: { inputMode: "numeric", pattern: "[0-9]*" } }}
              />
            )}
            <DateField
              id="zimmet-tarih"
              label={t(`${S}.date`)}
              fullWidth
              value={date}
              onChange={setDate}
              error={touched && errors.date}
            />
            <TextField
              id="zimmet-not"
              label={t(`${S}.notes`)}
              value={notes}
              onChange={(event) => setNotes(event.target.value)}
              multiline
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${S}.submit`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
