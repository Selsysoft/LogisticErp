import CloseIcon from "@mui/icons-material/Close";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Drawer,
  FormControlLabel,
  IconButton,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, KeyboardEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../../components/sideDrawer";
import { useCan, useConfirm } from "../../finance/common";
import { formatDateTime } from "../../operations/common";
import {
  ARVENTO_DEFAULT_URL,
  TRACKING_KINDS,
  TRACKING_PROVIDERS_KEY,
  TrackingKind,
  TrackingPollResult,
  TrackingProviderAdmin,
} from "./trackingProviderApi";

const P = "trackingProviders";

/** `?saglayici=<id>` ya da `yeni` adres parametresi. */
export const PROVIDER_PARAM = "saglayici";
export const NEW_PROVIDER = "yeni";

function ProviderForm({
  provider,
  onSaved,
  onDeleted,
}: {
  provider: TrackingProviderAdmin | null;
  onSaved: (saved: TrackingProviderAdmin) => void;
  onDeleted: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [name, setName] = useState(provider?.name ?? "Arvento");
  const [kind, setKind] = useState<TrackingKind>(provider?.kind ?? "ARVENTO");
  const [enabled, setEnabled] = useState(provider?.enabled ?? true);
  const [endpointUrl, setEndpointUrl] = useState(provider?.endpointUrl ?? "");
  const [username, setUsername] = useState(provider?.username ?? "");
  const [pin1, setPin1] = useState("");
  const [pin2, setPin2] = useState("");
  const [clearPin, setClearPin] = useState(false);
  const [pollingEnabled, setPollingEnabled] = useState(provider?.pollingEnabled ?? true);
  const [pollMinutes, setPollMinutes] = useState(String(provider?.pollMinutes ?? 5));
  const [touched, setTouched] = useState(false);

  const arvento = kind === "ARVENTO";
  const nameInvalid = name.trim() === "";
  const pinInvalid = arvento && (pin1 === "") !== (pin2 === "");
  const minutes = Number(pollMinutes);
  const minutesInvalid = !Number.isInteger(minutes) || minutes < 1 || minutes > 1440;
  const refresh = () => void client.invalidateQueries({ queryKey: TRACKING_PROVIDERS_KEY });
  const confirmDelete = useConfirm({
    title: t(`${P}.delete`),
    confirm: t(`${P}.delete`),
    cancel: t(`${P}.cancel`),
  });

  const save = useMutation({
    mutationFn: () => {
      const payload = {
        name: name.trim(),
        kind,
        enabled,
        endpointUrl: arvento ? endpointUrl.trim() || null : null,
        username: arvento ? username.trim() || null : null,
        password: arvento && pin1 ? pin1 : null,
        password2: arvento && pin2 ? pin2 : null,
        clearPassword: clearPin,
        pollingEnabled: arvento && pollingEnabled,
        pollMinutes: minutes,
      };
      return provider
        ? apiRequest<TrackingProviderAdmin>(
            "PUT",
            `/integration/tracking-providers/${provider.id}`,
            payload,
          )
        : apiRequest<TrackingProviderAdmin>("POST", "/integration/tracking-providers", payload);
    },
    onSuccess: (saved) => {
      setPin1("");
      setPin2("");
      setClearPin(false);
      refresh();
      void client.invalidateQueries({ queryKey: ["fleet", "tracking-providers"] });
      onSaved(saved);
    },
  });
  const poll = useMutation({
    mutationFn: () =>
      apiRequest<TrackingPollResult>(
        "POST",
        `/integration/tracking-providers/${provider?.id}/poll`,
      ),
    onSettled: refresh,
  });
  const remove = useMutation({
    mutationFn: () => apiRequest<void>("DELETE", `/integration/tracking-providers/${provider?.id}`),
    onSuccess: () => {
      refresh();
      void client.invalidateQueries({ queryKey: ["fleet", "tracking-providers"] });
      onDeleted();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (nameInvalid || pinInvalid || (arvento && pollingEnabled && minutesInvalid)) return;
    save.mutate();
  };

  const result = poll.data;
  return (
    <Box component="form" noValidate onSubmit={submit}>
      <Stack spacing={2}>
        {save.isError && <ErrorState error={save.error} />}
        {remove.isError && <ErrorState error={remove.error} />}
        {save.isSuccess && <Alert severity="success">{t(`${P}.saved`)}</Alert>}
        <TextField
          label={t(`${P}.field.name`)}
          required
          value={name}
          onChange={(event) => setName(event.target.value)}
          error={touched && nameInvalid}
          helperText={touched && nameInvalid ? t(`${P}.nameRequired`) : undefined}
          slotProps={{ htmlInput: { maxLength: 100 } }}
        />
        <TextField
          select
          label={t(`${P}.field.kind`)}
          value={kind}
          onChange={(event) => setKind(event.target.value as TrackingKind)}
          helperText={t(`${P}.kindHint.${kind}`)}
        >
          {TRACKING_KINDS.map((k) => (
            <MenuItem key={k} value={k}>
              {t(`${P}.kind.${k}`)}
            </MenuItem>
          ))}
        </TextField>
        {arvento && (
          <>
            <TextField
              label={t(`${P}.field.endpointUrl`)}
              value={endpointUrl}
              placeholder={ARVENTO_DEFAULT_URL}
              onChange={(event) => setEndpointUrl(event.target.value)}
              helperText={t(`${P}.field.endpointHint`, { url: ARVENTO_DEFAULT_URL })}
              slotProps={{ htmlInput: { maxLength: 300 } }}
            />
            <TextField
              label={t(`${P}.field.username`)}
              value={username}
              autoComplete="off"
              onChange={(event) => setUsername(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                label={t(`${P}.field.pin1`)}
                type="password"
                autoComplete="new-password"
                fullWidth
                value={pin1}
                onChange={(event) => setPin1(event.target.value)}
                error={touched && pinInvalid}
                slotProps={{ htmlInput: { maxLength: 200 } }}
              />
              <TextField
                label={t(`${P}.field.pin2`)}
                type="password"
                autoComplete="new-password"
                fullWidth
                value={pin2}
                onChange={(event) => setPin2(event.target.value)}
                error={touched && pinInvalid}
                slotProps={{ htmlInput: { maxLength: 200 } }}
              />
            </Stack>
            <Typography variant="body2" color={touched && pinInvalid ? "error" : "text.secondary"}>
              {touched && pinInvalid
                ? t(`${P}.pinPair`)
                : provider?.hasPassword
                  ? t(`${P}.field.pinKept`)
                  : t(`${P}.field.pinNew`)}
            </Typography>
            {provider?.hasPassword && (
              <FormControlLabel
                label={t(`${P}.field.clearPin`)}
                control={
                  <Checkbox
                    checked={clearPin}
                    onChange={(event) => setClearPin(event.target.checked)}
                  />
                }
              />
            )}
            <FormControlLabel
              label={t(`${P}.field.pollingEnabled`)}
              control={
                <Checkbox
                  checked={pollingEnabled}
                  onChange={(event) => setPollingEnabled(event.target.checked)}
                />
              }
            />
            {pollingEnabled && (
              <TextField
                label={t(`${P}.field.pollMinutes`)}
                value={pollMinutes}
                onChange={(event) => setPollMinutes(event.target.value)}
                error={minutesInvalid}
                helperText={minutesInvalid ? t(`${P}.minutesInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "numeric" } }}
              />
            )}
          </>
        )}
        <FormControlLabel
          label={t(`${P}.field.enabled`)}
          control={
            <Checkbox checked={enabled} onChange={(event) => setEnabled(event.target.checked)} />
          }
        />
        {provider?.lastPolledAt && (
          <Alert severity={provider.lastStatus === "OK" ? "info" : "warning"}>
            {t(`${P}.lastResult`)}: {formatDateTime(provider.lastPolledAt)} —{" "}
            {t(`${P}.status.${provider.lastStatus ?? "OK"}`)}
            {provider.lastMessage ? ` · ${provider.lastMessage}` : ""}
          </Alert>
        )}
        {poll.isError && <ErrorState error={poll.error} />}
        {result &&
          (result.ok ? (
            <Alert severity={result.unknownVehicles > 0 ? "warning" : "success"}>
              {t(`${P}.pollOk`, { ...result })}
              {result.unknownVehicles > 0 && (
                <>
                  <br />
                  {t(`${P}.pollUnknown`, { count: result.unknownVehicles })}
                </>
              )}
            </Alert>
          ) : (
            <Alert severity="error">
              {t(`${P}.pollFailed`, { message: result.message ?? "" })}
            </Alert>
          ))}
        {canEdit && (
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <Button type="submit" variant="contained" disabled={save.isPending}>
              {t(`${P}.save`)}
            </Button>
            {provider && provider.kind === "ARVENTO" && (
              <Button variant="outlined" disabled={poll.isPending} onClick={() => poll.mutate()}>
                {poll.isPending ? t(`${P}.polling`) : t(`${P}.pollNow`)}
              </Button>
            )}
            {provider && (
              <Button
                color="error"
                disabled={remove.isPending}
                onClick={() => {
                  void confirmDelete.ask(t(`${P}.deleteConfirm`)).then((ok) => {
                    if (ok) remove.mutate();
                  });
                }}
              >
                {t(`${P}.delete`)}
              </Button>
            )}
          </Stack>
        )}
      </Stack>
      {confirmDelete.dialog}
    </Box>
  );
}

/** Sağlayıcı kartı: sağ kalıcı çekmece. `id` = sağlayıcı kimliği ya da `yeni`. */
export function TrackingProviderDrawer({
  id,
  providers,
  onClose,
  onSelect,
}: {
  id: string | null;
  providers: TrackingProviderAdmin[];
  onClose: () => void;
  onSelect: (id: string) => void;
}) {
  const { t } = useTranslation();
  const creating = id === NEW_PROVIDER;
  const provider = id && !creating ? (providers.find((p) => p.id === id) ?? null) : null;
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!id}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 460 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "saglayici-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") onClose();
          },
        },
      }}
    >
      {id && (
        <Box>
          <Stack
            direction="row"
            sx={{ alignItems: "center", justifyContent: "space-between", mb: 2 }}
          >
            <Typography id="saglayici-cekmece-baslik" variant="h6" component="h2">
              {creating ? t(`${P}.newTitle`) : (provider?.name ?? t(`${P}.cardTitle`))}
            </Typography>
            <IconButton aria-label={t(`${P}.close`)} onClick={onClose}>
              <CloseIcon />
            </IconButton>
          </Stack>
          {(creating || provider) && (
            <ProviderForm
              key={id}
              provider={provider}
              onSaved={(saved) => {
                if (creating) onSelect(saved.id);
              }}
              onDeleted={onClose}
            />
          )}
        </Box>
      )}
    </Drawer>
  );
}
