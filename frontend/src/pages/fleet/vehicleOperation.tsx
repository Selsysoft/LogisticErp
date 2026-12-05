import {
  Alert,
  Button,
  Chip,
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
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { Vehicle, VehicleOperation } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

/** Operasyon durumu kodları (P6-B10); sıra süzgeç çiplerinin sırasıdır. */
export const OPERATION_STATUSES = [
  "UNLOADED_AVAILABLE",
  "LOADED_EN_ROUTE",
  "EMPTY_RETURN",
  "AT_GARAGE",
  "IN_MAINTENANCE",
  "OUT_OF_SERVICE",
] as const;

/** Elle yazılabilen durumlar; diğerleri sefer/bakım kayıtlarından türetilir (sunucu 422 verir). */
export const MANUAL_OPERATION_STATUSES = ["EMPTY_RETURN", "AT_GARAGE"] as const;

/** 05 §5 durum sözlüğü: yolda=birincil, müsait=başarı, boş dönüş=bilgi, garaj=varsayılan, bakım=uyarı, hizmet dışı=tehlike. */
const OPERATION_COLORS: Record<
  VehicleOperation["status"],
  "primary" | "success" | "info" | "default" | "warning" | "error"
> = {
  LOADED_EN_ROUTE: "primary",
  UNLOADED_AVAILABLE: "success",
  EMPTY_RETURN: "info",
  AT_GARAGE: "default",
  IN_MAINTENANCE: "warning",
  OUT_OF_SERVICE: "error",
};

/** Operasyon durumu etiketi; metin her zaman taşınır, renk yalnız pekiştirir. */
export function OperationStatusChip({
  operation,
}: {
  operation: VehicleOperation | null | undefined;
}) {
  const { t } = useTranslation();
  if (!operation) {
    return <Chip size="small" variant="outlined" label={t("vehicleStatus.none")} />;
  }
  return (
    <Chip
      size="small"
      color={OPERATION_COLORS[operation.status] ?? "default"}
      label={t(`vehicleStatus.operation.${operation.status}`)}
    />
  );
}

/** Yer, not ve "ne zamandan beri" satırları; boş alan gösterilmez. */
export function operationLines(
  operation: VehicleOperation | null | undefined,
  t: (key: string, options?: Record<string, string>) => string,
): string[] {
  if (!operation) {
    return [];
  }
  return [
    operation.location && t("vehicleStatus.detail.location", { place: operation.location }),
    operation.expectedAt &&
      t("vehicleStatus.detail.expected", {
        place: operation.expectedPlace ?? "—",
        date: formatDateTime(operation.expectedAt),
      }),
    operation.note && t("vehicleStatus.detail.note", { note: operation.note }),
    operation.since && t("vehicleStatus.detail.since", { date: formatDateTime(operation.since) }),
  ].filter((line): line is string => !!line);
}

/** Elle durum yazımı: boş dönüşte / garajda + not (FLEET_EDIT; sunucu yolda/bakımda aracı reddeder). */
function OperationStatusDialog({ vehicle, onClose }: { vehicle: Vehicle; onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const current = vehicle.operation?.status;
  const [status, setStatus] = useState<string>(
    (MANUAL_OPERATION_STATUSES as readonly string[]).includes(current ?? "")
      ? (current as string)
      : "EMPTY_RETURN",
  );
  const [note, setNote] = useState(vehicle.operation?.note ?? "");
  const done = () => {
    void client.invalidateQueries({ queryKey: ["fleet"] });
    onClose();
  };
  const save = useMutation({
    mutationFn: () =>
      apiRequest("PUT", `/fleet/vehicles/${vehicle.id}/operation-status`, {
        status,
        note: note.trim() || null,
      }),
    onSuccess: done,
  });
  const clear = useMutation({
    mutationFn: () => apiRequest("DELETE", `/fleet/vehicles/${vehicle.id}/operation-status`),
    onSuccess: done,
  });
  const busy = save.isPending || clear.isPending;
  const submit = (event: FormEvent) => {
    event.preventDefault();
    save.mutate();
  };
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby="arac-durum-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="arac-durum-baslik">
          {t("vehicleStatus.set.title")} · {vehicle.plate}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Alert severity="info">{t("vehicleStatus.set.help")}</Alert>
            {save.isError && <ErrorState error={save.error} />}
            {clear.isError && <ErrorState error={clear.error} />}
            <TextField
              id="arac-durum-secim"
              select
              size="small"
              label={t("vehicleStatus.set.status")}
              value={status}
              onChange={(event) => setStatus(event.target.value)}
            >
              {MANUAL_OPERATION_STATUSES.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`vehicleStatus.operation.${value}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="arac-durum-not"
              size="small"
              multiline
              minRows={2}
              label={t("vehicleStatus.set.note")}
              helperText={t("vehicleStatus.set.noteHelp")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="button" disabled={busy} onClick={() => clear.mutate()}>
            {t("vehicleStatus.set.clear")}
          </Button>
          <Button type="submit" variant="contained" disabled={busy}>
            {t("vehicleStatus.set.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Araç kartı başlığının altında: durum çipi, yer/not/süre satırları ve "Durumu ayarla" (FLEET_EDIT). */
export function VehicleOperationBar({ vehicle }: { vehicle: Vehicle }) {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [open, setOpen] = useState(false);
  const lines = operationLines(vehicle.operation, t);
  return (
    <Stack
      direction="row"
      spacing={1}
      useFlexGap
      sx={{ alignItems: "center", flexWrap: "wrap", mb: 1 }}
      aria-label={t("vehicleStatus.column")}
      role="group"
    >
      <OperationStatusChip operation={vehicle.operation} />
      {lines.length > 0 && (
        <Typography variant="body2" color="text.secondary">
          {lines.join(" · ")}
        </Typography>
      )}
      {canEdit && (
        <Button size="small" variant="outlined" onClick={() => setOpen(true)}>
          {t("vehicleStatus.set.button")}
        </Button>
      )}
      {open && <OperationStatusDialog vehicle={vehicle} onClose={() => setOpen(false)} />}
    </Stack>
  );
}
