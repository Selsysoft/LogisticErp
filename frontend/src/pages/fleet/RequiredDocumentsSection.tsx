import {
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormGroup,
  FormLabel,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { SectionHeader } from "../finance/common";
import { DocumentPolicy, FleetSettings } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

const VEHICLE_DOCS = [
  "INSPECTION",
  "TRAFFIC_INSURANCE",
  "KASKO",
  "K_CERTIFICATE",
  "U_ETT",
  "EXHAUST",
  "VEHICLE_ADR",
  "REGISTRATION",
  "CMR_INSURANCE",
];
const DRIVER_DOCS = ["LICENSE", "SRC", "PSYCHOTECHNIC", "DRIVER_ADR", "HEALTH"];
const POLICIES: DocumentPolicy[] = ["BLOCK", "WARN"];

/** Seçimi sabit (sunucu enum) sırasında tutar. */
function toggle(all: string[], selected: string[], value: string): string[] {
  const next = selected.includes(value)
    ? selected.filter((item) => item !== value)
    : [...selected, value];
  return all.filter((item) => next.includes(item));
}

/**
 * DA-1 1.7: zorunlu belge kümesi ve politika (engelle/uyar) firma ayarıdır. Filo ana sayfasındaki
 * ayar bölümünün altında durur; ayrı sayfa açılmaz.
 */
export function RequiredDocumentsSection({
  settings,
  canEdit,
  onSaved,
}: {
  settings: FleetSettings;
  canEdit: boolean;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const [editing, setEditing] = useState(false);
  const title = t("fleet.requiredDocs.title");

  const chips = (values: string[]) =>
    values.length === 0 ? (
      <Typography component="span">{t("fleet.requiredDocs.none")}</Typography>
    ) : (
      values.map((value) => (
        <Chip key={value} size="small" variant="outlined" label={t(`fleet.docType.${value}`)} />
      ))
    );

  return (
    <Box>
      <SectionHeader title={title}>
        {canEdit && (
          <Button
            variant="outlined"
            aria-label={`${title} ${t("common.edit")}`}
            onClick={() => setEditing(true)}
          >
            {t("common.edit")}
          </Button>
        )}
      </SectionHeader>
      <Stack spacing={1}>
        <div>
          {t("fleet.requiredDocs.policy")}:{" "}
          <strong>{t(`fleet.requiredDocs.policy${settings.documentPolicy}`)}</strong>
        </div>
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{ flexWrap: "wrap", alignItems: "center" }}
        >
          <Typography component="span">{t("fleet.requiredDocs.vehicle")}:</Typography>
          {chips(settings.requiredVehicleDocuments)}
        </Stack>
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{ flexWrap: "wrap", alignItems: "center" }}
        >
          <Typography component="span">{t("fleet.requiredDocs.trailer")}:</Typography>
          {chips(settings.requiredTrailerDocuments ?? [])}
        </Stack>
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{ flexWrap: "wrap", alignItems: "center" }}
        >
          <Typography component="span">{t("fleet.requiredDocs.driver")}:</Typography>
          {chips(settings.requiredDriverDocuments)}
        </Stack>
        <div>
          {t("fleet.requiredDocs.criticalDaysValue", { count: settings.criticalDays ?? 7 })}
        </div>
        <div>
          {settings.personnelDocumentsRequired
            ? t("fleet.requiredDocs.personnelOn")
            : t("fleet.requiredDocs.personnelOff")}
        </div>
      </Stack>
      {editing && (
        <RequiredDocumentsDialog
          settings={settings}
          onClose={() => setEditing(false)}
          onSaved={() => {
            setEditing(false);
            onSaved();
          }}
        />
      )}
    </Box>
  );
}

function RequiredDocumentsDialog({
  settings,
  onClose,
  onSaved,
}: {
  settings: FleetSettings;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const [policy, setPolicy] = useState<DocumentPolicy>(settings.documentPolicy);
  const [vehicle, setVehicle] = useState(settings.requiredVehicleDocuments);
  const [driver, setDriver] = useState(settings.requiredDriverDocuments);
  const [trailer, setTrailer] = useState(settings.requiredTrailerDocuments ?? []);
  const [criticalDays, setCriticalDays] = useState(String(settings.criticalDays ?? 7));
  const [personnel, setPersonnel] = useState(settings.personnelDocumentsRequired);
  const criticalValue = Number(criticalDays);
  const criticalInvalid = !/^\d+$/.test(criticalDays) || criticalValue < 1 || criticalValue > 90;

  const save = useMutation({
    mutationFn: () =>
      apiRequest("PUT", "/fleet/settings", {
        documentPolicy: policy,
        requiredVehicleDocuments: vehicle,
        requiredDriverDocuments: driver,
        requiredTrailerDocuments: trailer,
        criticalDays: criticalValue,
        personnelDocumentsRequired: personnel,
        reminderDays: settings.reminderDays,
      }),
    onSuccess: onSaved,
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (criticalInvalid) {
      return;
    }
    save.mutate();
  };

  const group = (
    label: string,
    all: string[],
    selected: string[],
    set: (values: string[]) => void,
    prefix?: string,
  ) => (
    <FormControl component="fieldset" variant="standard">
      <FormLabel component="legend">{label}</FormLabel>
      <FormGroup row>
        {all.map((value) => (
          <FormControlLabel
            key={value}
            control={
              <Checkbox
                checked={selected.includes(value)}
                onChange={() => set(toggle(all, selected, value))}
                // Aynı belge adı iki grupta olunca ayrışık erişilebilir ad (05 §8-12).
                slotProps={
                  prefix
                    ? { input: { "aria-label": `${prefix} · ${t(`fleet.docType.${value}`)}` } }
                    : undefined
                }
              />
            }
            label={t(`fleet.docType.${value}`)}
          />
        ))}
      </FormGroup>
    </FormControl>
  );

  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} fullWidth maxWidth="sm">
      <form onSubmit={submit}>
        <DialogTitle id={titleId}>{t("fleet.requiredDocs.title")}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <FormControl component="fieldset">
              <FormLabel component="legend">{t("fleet.requiredDocs.policy")}</FormLabel>
              <RadioGroup
                row
                value={policy}
                onChange={(event) => setPolicy(event.target.value as DocumentPolicy)}
              >
                {POLICIES.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`fleet.requiredDocs.policy${value}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            {group(t("fleet.requiredDocs.vehicle"), VEHICLE_DOCS, vehicle, setVehicle)}
            {group(
              t("fleet.requiredDocs.trailer"),
              VEHICLE_DOCS,
              trailer,
              setTrailer,
              t("fleet.requiredDocs.trailer"),
            )}
            {group(t("fleet.requiredDocs.driver"), DRIVER_DOCS, driver, setDriver)}
            <TextField
              label={t("fleet.requiredDocs.criticalDays")}
              value={criticalDays}
              onChange={(event) => setCriticalDays(event.target.value)}
              error={criticalInvalid}
              helperText={t("fleet.requiredDocs.criticalDaysHint")}
              slotProps={{ htmlInput: { inputMode: "numeric" } }}
            />
            <FormControlLabel
              control={
                <Checkbox
                  checked={personnel}
                  onChange={(event) => setPersonnel(event.target.checked)}
                />
              }
              label={t("fleet.requiredDocs.personnel")}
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
