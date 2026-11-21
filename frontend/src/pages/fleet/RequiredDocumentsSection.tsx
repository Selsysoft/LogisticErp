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
  Typography,
} from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { SectionHeader } from "../finance/common";
import { DocumentPolicy, FleetSettings } from "./types";

const VEHICLE_DOCS = [
  "INSPECTION",
  "TRAFFIC_INSURANCE",
  "KASKO",
  "K_CERTIFICATE",
  "U_ETT",
  "EXHAUST",
  "VEHICLE_ADR",
  "REGISTRATION",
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
          <Typography component="span">{t("fleet.requiredDocs.driver")}:</Typography>
          {chips(settings.requiredDriverDocuments)}
        </Stack>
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
  const [personnel, setPersonnel] = useState(settings.personnelDocumentsRequired);

  const save = useMutation({
    mutationFn: () =>
      apiRequest("PUT", "/fleet/settings", {
        documentPolicy: policy,
        requiredVehicleDocuments: vehicle,
        requiredDriverDocuments: driver,
        personnelDocumentsRequired: personnel,
        reminderDays: settings.reminderDays,
      }),
    onSuccess: onSaved,
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    save.mutate();
  };

  const group = (
    label: string,
    all: string[],
    selected: string[],
    set: (values: string[]) => void,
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
          <Stack spacing={2} sx={{ pt: 1 }}>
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
            {group(t("fleet.requiredDocs.driver"), DRIVER_DOCS, driver, setDriver)}
            <FormControlLabel
              control={
                <Checkbox
                  checked={personnel}
                  onChange={(event) => setPersonnel(event.target.checked)}
                />
              }
              label={t("fleet.requiredDocs.personnel")}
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
