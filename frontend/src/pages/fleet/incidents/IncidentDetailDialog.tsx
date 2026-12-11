import {
  Alert,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet, apiRequest, apiUpload } from "../../../api/client";
import { CostSharesDialog } from "../../../components/costs/CostSharesDialog";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { formatDate, formatMoney, today, useCan, useConfirm } from "../../finance/common";
import { StoredFile } from "../../crm/types";
import { type FleetIncident, INCIDENT_OWNER } from "./incidentApi";
import { shareAmountError, shareRequest } from "./incidentRules";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "incidents.detail";
const filesPath = (id: string) => `/files?ownerType=${INCIDENT_OWNER}&ownerId=${id}`;

/**
 * "Sürücüye yaz": olayın tamamı (tutar boş) ya da kısmi tutar sürücü carisine yazılır. Kısmi tutar
 * sıfırdan büyük ve olay tutarını aşmayan sayıdır; sunucu aynı kuralı uygular.
 */
function DriverShareDialog({
  incident,
  onClose,
}: {
  incident: FleetIncident;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [amount, setAmount] = useState("");
  const [date, setDate] = useState(today());
  const [touched, setTouched] = useState(false);
  const total = incident.money?.amount ?? null;
  const error = shareAmountError(amount, total);
  const save = useMutation({
    mutationFn: () =>
      apiRequest(
        "POST",
        `/fleet/incidents/${incident.id}/driver-share`,
        shareRequest(amount, date),
      ),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (error) {
      document.getElementById("olay-pay-tutar")?.focus();
      return;
    }
    save.mutate();
  };
  const currency = incident.money?.currency ?? "";
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby="olay-pay-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="olay-pay-baslik">{t(`${S}.share.title`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.share.intro`, {
                driver: incident.driverName ?? "—",
                total: incident.money ? formatMoney(incident.money) : "—",
              })}
            </Typography>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              id="olay-pay-tutar"
              label={t(`${S}.share.amount`, { currency })}
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
              error={touched && error !== null}
              helperText={
                touched && error === "invalid"
                  ? t(`${S}.share.invalid`)
                  : touched && error === "exceeds"
                    ? t(`${S}.share.exceeds`, { total: incident.money?.amount ?? "" })
                    : t(`${S}.share.hint`)
              }
              slotProps={{ htmlInput: { inputMode: "decimal" } }}
            />
            <DateField
              id="olay-pay-tarih"
              label={t(`${S}.share.date`)}
              fullWidth
              value={date}
              onChange={setDate}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${S}.share.submit`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Belgeler: yüklü dosyalar (indir) + yeni dosya (yalnız FLEET_EDIT). */
function IncidentFiles({ incidentId }: { incidentId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const key = ["fleet", "incidents", "files", incidentId];
  const files = useQuery({
    queryKey: key,
    queryFn: () => apiGet<StoredFile[]>(filesPath(incidentId)),
  });
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append("file", file);
      return apiUpload(filesPath(incidentId), form);
    },
    onSuccess: () => client.invalidateQueries({ queryKey: key }),
  });
  const download = useMutation({
    mutationFn: (file: StoredFile) => apiDownload(`/files/${file.id}/content`, file.fileName),
  });
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (file) upload.mutate(file);
  };
  return (
    <Stack spacing={0.5} sx={{ alignItems: "flex-start" }}>
      <Typography variant="subtitle2" component="h3">
        {t(`${S}.files`)}
      </Typography>
      {files.data?.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.noFiles`)}
        </Typography>
      )}
      {(files.data ?? []).map((file) => (
        <Button
          key={file.id}
          size="small"
          sx={{ p: 0, minWidth: 0, textTransform: "none" }}
          onClick={() => download.mutate(file)}
        >
          {file.fileName}
        </Button>
      ))}
      {canEdit && (
        <Button size="small" component="label" disabled={upload.isPending}>
          {t(`${S}.upload`)}
          <input hidden type="file" accept=".pdf,.png,.jpg,.jpeg" onChange={onPick} />
        </Button>
      )}
      {(upload.isError || download.isError) && (
        <ErrorState error={upload.error ?? download.error} />
      )}
    </Stack>
  );
}

/**
 * Ceza/hasar kaydı (P7-F4): özet, belgeler ve işlemler — ödendi işareti, sürücüye yaz (tam/kısmi),
 * sürücü payını geri al, iptal (masraf ters kayıtla kapanır; silme yok).
 */
export function IncidentDetailDialog({
  incident,
  onClose,
}: {
  incident: FleetIncident;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [sharing, setSharing] = useState(false);
  const [splitting, setSplitting] = useState(false);
  const confirm = useConfirm({
    title: t(`${S}.reverseTitle`),
    confirm: t(`${S}.reverse`),
    cancel: t("common.cancel"),
  });
  const act = useMutation({
    mutationFn: (path: string) => apiRequest("POST", `/fleet/incidents/${incident.id}/${path}`, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: ["fleet"] }),
  });
  const active = incident.status === "ACTIVE";
  const reverse = async () => {
    if (await confirm.ask(t(`${S}.reverseBody`, { plate: incident.plate }))) act.mutate("reverse");
  };
  const rows: [string, string][] = [
    [t(`${S}.field.type`), t(`incidents.type.${incident.type}`)],
    [t(`${S}.field.date`), formatDate(incident.date)],
    [t(`${S}.field.plate`), incident.plate],
    [t(`${S}.field.driver`), incident.driverName ?? "—"],
    [t(`${S}.field.location`), incident.location ?? "—"],
    [t(`${S}.field.amount`), incident.money ? formatMoney(incident.money) : "—"],
    [
      t(`${S}.field.discountDeadline`),
      incident.discountDeadline ? formatDate(incident.discountDeadline) : "—",
    ],
    [t(`${S}.field.documentNo`), incident.documentNo ?? "—"],
    [t(`${S}.field.driverShare`), incident.driverShare ? formatMoney(incident.driverShare) : "—"],
  ];
  return (
    <>
      <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="olay-detay-baslik">
        <DialogTitle id="olay-detay-baslik">
          {`${incident.plate} · ${t(`incidents.type.${incident.type}`)}`}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {act.isError && <ErrorState error={act.error} />}
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
              <Chip
                size="small"
                color={active ? "success" : "default"}
                label={t(`incidents.status.${incident.status}`)}
              />
              <Chip
                size="small"
                color={incident.paid ? "success" : "warning"}
                label={incident.paid ? t("incidents.paid") : t("incidents.unpaid")}
              />
              {incident.discountDueSoon && (
                <Chip size="small" color="error" label={t("incidents.discountDueSoon")} />
              )}
            </Stack>
            {incident.discountDueSoon && incident.discountDeadline && (
              <Alert severity="warning">
                {t(`${S}.discountAlert`, { date: formatDate(incident.discountDeadline) })}
              </Alert>
            )}
            <Stack component="dl" spacing={0.5} sx={{ m: 0 }}>
              {rows.map(([label, value]) => (
                <Stack key={label} direction="row" spacing={1}>
                  <Typography
                    component="dt"
                    variant="body2"
                    color="text.secondary"
                    sx={{ width: 150, flexShrink: 0 }}
                  >
                    {label}
                  </Typography>
                  <Typography component="dd" variant="body2" sx={{ m: 0 }}>
                    {value}
                  </Typography>
                </Stack>
              ))}
            </Stack>
            {incident.description && (
              <Typography variant="body2">{incident.description}</Typography>
            )}
            <IncidentFiles incidentId={incident.id} />
          </FieldGrid>
        </DialogContent>
        <DialogActions sx={{ flexWrap: "wrap", gap: 1 }}>
          {canEdit && active && (
            <>
              {!incident.paid && (
                <Button type="button" onClick={() => act.mutate("paid")} disabled={act.isPending}>
                  {t(`${S}.markPaid`)}
                </Button>
              )}
              {incident.driverId && !incident.driverShareId && (
                <Button type="button" onClick={() => setSharing(true)} disabled={act.isPending}>
                  {t(`${S}.share.open`)}
                </Button>
              )}
              {incident.vehicleExpenseId && (
                <Button type="button" onClick={() => setSplitting(true)} disabled={act.isPending}>
                  {t(`${S}.split`)}
                </Button>
              )}
              {incident.driverShareId && (
                <Button
                  type="button"
                  onClick={() => act.mutate("driver-share/cancel")}
                  disabled={act.isPending}
                >
                  {t(`${S}.share.cancel`)}
                </Button>
              )}
              <Button
                type="button"
                color="error"
                onClick={() => void reverse()}
                disabled={act.isPending}
              >
                {t(`${S}.reverse`)}
              </Button>
            </>
          )}
          <Button type="button" onClick={onClose}>
            {t(`${S}.close`)}
          </Button>
        </DialogActions>
      </Dialog>
      {sharing && <DriverShareDialog incident={incident} onClose={() => setSharing(false)} />}
      {splitting && incident.vehicleExpenseId && (
        <CostSharesDialog
          sourceType="VEHICLE_EXPENSE"
          sourceId={incident.vehicleExpenseId}
          name={`${incident.plate} · ${t(`incidents.type.${incident.type}`, { defaultValue: incident.type })}`}
          onClose={() => setSplitting(false)}
          onSaved={() => void client.invalidateQueries({ queryKey: ["fleet"] })}
        />
      )}
      {confirm.dialog}
    </>
  );
}
