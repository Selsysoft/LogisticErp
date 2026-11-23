import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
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
import { formatAmount, normalizeAmount, today, useBranchOptions } from "../../finance/common";
import { blankToNull, focusFirstError } from "./formUtils";
import { type Tyre, useVehicleOptions } from "./maintenanceApi";
import { mountKmError } from "./maintenanceRules";

const S = "maintenance.tyres";

/** Yeni lastik kaydı (envanter): marka, ebat, seri no, adet, alım tarihi. */
export function TyreCreateDialog({
  onClose,
  onSaved,
}: {
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const { optionsFor } = useBranchOptions();
  const [branchId, setBranchId] = useState("");
  const [brand, setBrand] = useState("");
  const [size, setSize] = useState("");
  const [serialNo, setSerialNo] = useState("");
  const [quantity, setQuantity] = useState("1");
  const [purchasedOn, setPurchasedOn] = useState("");
  const [note, setNote] = useState("");
  const [touched, setTouched] = useState(false);
  const branchList = optionsFor();
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const quantityNumber = Number(normalizeAmount(quantity));
  const errors = {
    branch: chosenBranch === "",
    brand: brand.trim() === "",
    size: size.trim() === "",
    quantity: !Number.isInteger(quantityNumber) || quantityNumber < 1,
  };
  const save = useMutation({
    mutationFn: () =>
      apiRequest("POST", "/fleet/maintenance/tyres", {
        branchId: chosenBranch,
        brand: brand.trim(),
        size: size.trim(),
        serialNo: blankToNull(serialNo.trim()),
        quantity: quantityNumber,
        purchasedOn: purchasedOn === "" ? null : purchasedOn,
        note: blankToNull(note.trim()),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet", "maintenance"] });
      onSaved();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (Object.values(errors).some(Boolean)) {
      const order: [boolean, string][] = [
        [errors.branch, "lastik-isyeri"],
        [errors.brand, "lastik-marka"],
        [errors.size, "lastik-ebat"],
        [errors.quantity, "lastik-adet"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const req = t(`${S}.required`);
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="lastik-ekle-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="lastik-ekle-baslik">{t(`${S}.add`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              id="lastik-isyeri"
              select
              required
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
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="lastik-marka"
                required
                fullWidth
                label={t(`${S}.field.brand`)}
                value={brand}
                onChange={(event) => setBrand(event.target.value)}
                error={touched && errors.brand}
                helperText={touched && errors.brand ? req : undefined}
                slotProps={{ htmlInput: { maxLength: 60 } }}
              />
              <TextField
                id="lastik-ebat"
                required
                fullWidth
                label={t(`${S}.field.size`)}
                value={size}
                onChange={(event) => setSize(event.target.value)}
                error={touched && errors.size}
                helperText={touched && errors.size ? req : t(`${S}.sizeHint`)}
                slotProps={{ htmlInput: { maxLength: 30 } }}
              />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="lastik-seri"
                fullWidth
                label={t(`${S}.field.serialNo`)}
                value={serialNo}
                onChange={(event) => setSerialNo(event.target.value)}
                slotProps={{ htmlInput: { maxLength: 50, spellCheck: false } }}
              />
              <TextField
                id="lastik-adet"
                required
                fullWidth
                label={t(`${S}.field.quantity`)}
                value={quantity}
                onChange={(event) => setQuantity(event.target.value)}
                error={touched && errors.quantity}
                helperText={touched && errors.quantity ? t(`${S}.quantityInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "numeric" } }}
              />
            </Stack>
            <DateField
              id="lastik-alim"
              label={t(`${S}.field.purchasedOn`)}
              fullWidth
              value={purchasedOn}
              onChange={setPurchasedOn}
            />
            <TextField
              id="lastik-not"
              label={t(`${S}.field.note`)}
              value={note}
              multiline
              minRows={2}
              onChange={(event) => setNote(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 300 } }}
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

/**
 * Lastik takma (araç, tarih, km, pozisyon) ya da sökme (tarih, km). Söküm km'si takma km'sinden
 * küçük olamaz; sunucu da aynı kuralı uygular (geriye giden km reddedilir).
 */
export function TyreMountDialog({
  tyre,
  mode,
  onClose,
  onSaved,
}: {
  tyre: Tyre;
  mode: "mount" | "unmount";
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const vehicles = useVehicleOptions();
  const open = tyre.mounts.find((m) => m.open) ?? null;
  const [vehicleId, setVehicleId] = useState("");
  const [date, setDate] = useState(today());
  const [km, setKm] = useState("");
  const [position, setPosition] = useState("");
  const [touched, setTouched] = useState(false);
  const kmError = mountKmError(km, mode === "unmount" ? (open?.mountKm ?? null) : null);
  const errors = { vehicle: mode === "mount" && vehicleId === "", date: date === "", km: kmError };
  const invalid = errors.vehicle || errors.date || errors.km !== null;
  const save = useMutation({
    mutationFn: () =>
      mode === "mount"
        ? apiRequest("POST", `/fleet/maintenance/tyres/${tyre.id}/mount`, {
            vehicleId,
            date,
            km: normalizeAmount(km),
            position: blankToNull(position.trim()),
          })
        : apiRequest("POST", `/fleet/maintenance/tyres/${tyre.id}/unmount`, {
            date,
            km: normalizeAmount(km),
          }),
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
        [errors.vehicle, "lastik-takma-arac"],
        [errors.date, "lastik-takma-tarih"],
        [errors.km !== null, "lastik-takma-km"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const name = `${tyre.brand} ${tyre.size}${tyre.serialNo ? ` · ${tyre.serialNo}` : ""}`;
  const kmHelper =
    errors.km === "invalid"
      ? t(`${S}.kmInvalid`)
      : errors.km === "backwards"
        ? t(`${S}.kmBackwards`, { km: formatAmount(open?.mountKm ?? 0) })
        : mode === "unmount" && open
          ? t(`${S}.unmountKmHint`, { km: formatAmount(open.mountKm) })
          : undefined;
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby="lastik-takma-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="lastik-takma-baslik">
          {t(mode === "mount" ? `${S}.mountTitle` : `${S}.unmountTitle`)}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            <Typography variant="body2" color="text.secondary">
              {name}
            </Typography>
            {save.isError && <ErrorState error={save.error} />}
            {mode === "mount" && (
              <TextField
                id="lastik-takma-arac"
                select
                required
                label={t(`${S}.field.vehicle`)}
                value={vehicleId}
                onChange={(event) => {
                  const id = event.target.value;
                  setVehicleId(id);
                  const current = vehicles.data?.find((v) => v.id === id)?.odometerKm;
                  if (km === "" && current != null) setKm(String(current));
                }}
                error={touched && errors.vehicle}
                helperText={touched && errors.vehicle ? t(`${S}.required`) : undefined}
              >
                {(vehicles.data ?? []).map((v) => (
                  <MenuItem key={v.id} value={v.id}>
                    {v.plate}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <DateField
              id="lastik-takma-tarih"
              label={t(`${S}.field.date`)}
              required
              fullWidth
              value={date}
              onChange={setDate}
              error={touched && errors.date}
              helperText={touched && errors.date ? t(`${S}.required`) : undefined}
            />
            <TextField
              id="lastik-takma-km"
              required
              label={t(`${S}.field.km`)}
              value={km}
              onChange={(event) => setKm(event.target.value)}
              error={touched && errors.km !== null}
              helperText={kmHelper}
              slotProps={{ htmlInput: { inputMode: "decimal" } }}
            />
            {mode === "mount" && (
              <TextField
                id="lastik-takma-pozisyon"
                label={t(`${S}.field.position`)}
                value={position}
                onChange={(event) => setPosition(event.target.value)}
                helperText={t(`${S}.positionHint`)}
                slotProps={{ htmlInput: { maxLength: 30 } }}
              />
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(mode === "mount" ? `${S}.mount` : `${S}.unmount`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
