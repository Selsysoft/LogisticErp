import ArrowDownwardIcon from "@mui/icons-material/ArrowDownward";
import ArrowUpwardIcon from "@mui/icons-material/ArrowUpward";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  IconButton,
  Link,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, SectionHeader, useCan, useConfirm } from "../finance/common";
import { Page } from "../finance/types";
import { formatDateTime, toInstant, useShipmentOptions } from "./common";
import { toLocalInput } from "./shipmentEdit";
import {
  LocationPoint,
  RouteSummary,
  Shipment,
  ShipmentStatus,
  Stop,
  StopKind,
  StopRequest,
  StopStatus,
} from "./types";

export const STOP_KINDS: StopKind[] = ["PICKUP", "DELIVERY"];

/** Durak durum geçişleri (sunucu `ShipmentStopService` ile aynı; sunucu yine son sözü söyler). */
export const STOP_TRANSITIONS: Record<StopStatus, StopStatus[]> = {
  PENDING: ["ARRIVED", "COMPLETED", "SKIPPED"],
  ARRIVED: ["COMPLETED", "SKIPPED"],
  COMPLETED: [],
  SKIPPED: [],
};

/** Durak durumu yalnız planlanmış, yüklenmiş ya da yoldaki seferde değişir. */
const STATUS_SHIPMENT: ShipmentStatus[] = ["PLANNED", "LOADED", "IN_TRANSIT"];

const STOP_STATUS_COLORS: Record<StopStatus, "default" | "info" | "success" | "warning"> = {
  PENDING: "default",
  ARRIVED: "info",
  COMPLETED: "success",
  SKIPPED: "warning",
};

/** Tamamlanan ya da atlanan durak değişmez, silinmez, taşınmaz (422 STOP_COMPLETED). */
export function isStopFinal(stop: Stop) {
  return stop.status === "COMPLETED" || stop.status === "SKIPPED";
}

/**
 * Yapısal değişiklik (ekle, düzenle, sırala, sil) kilidinin nedeni (i18n anahtarı); yalnız teklif ve
 * planlı seferde (editLevel FULL) serbest. Sunucu karşılığı 422 FIELD_NOT_EDITABLE (field=stops).
 */
export function stopLockReason(status: ShipmentStatus): string | null {
  return status === "QUOTED" || status === "PLANNED" ? null : "operations.stops.locked";
}

/**
 * Durağı bir yukarı (-1) ya da aşağı (+1) taşıyınca oluşan yeni sıra (`PUT .../stops/order` gövdesi).
 * Uçta, tamamlanmış durakla yer değişiminde ya da durak kendisi tamamlanmışsa null.
 */
export function moveStop(stops: Stop[], id: string, delta: -1 | 1): string[] | null {
  const ordered = [...stops].sort((a, b) => a.sequenceNo - b.sequenceNo);
  const index = ordered.findIndex((stop) => stop.id === id);
  const target = index + delta;
  if (index < 0 || target < 0 || target >= ordered.length) {
    return null;
  }
  if (isStopFinal(ordered[index]) || isStopFinal(ordered[target])) {
    return null;
  }
  [ordered[index], ordered[target]] = [ordered[target], ordered[index]];
  return ordered.map((stop) => stop.id);
}

/** Harita bağlantısı (koordinat varsa). */
export function mapsUrl(latitude: number | null, longitude: number | null) {
  return latitude != null && longitude != null
    ? `https://www.google.com/maps?q=${latitude},${longitude}`
    : null;
}

/** Koordinat metni: boşsa null, "40,99" ya da "40.99" okunur; geçersizse NaN. */
function coordinate(value: string): number | null {
  const text = value.trim().replace(",", ".");
  if (text === "") {
    return null;
  }
  return /^-?\d+(\.\d+)?$/.test(text) ? Number(text) : Number.NaN;
}

export type StopFormValues = Record<
  | "kind"
  | "accountId"
  | "name"
  | "address"
  | "city"
  | "district"
  | "latitude"
  | "longitude"
  | "contactName"
  | "contactPhone"
  | "plannedAt"
  | "notes",
  string
>;

/**
 * Formdan `StopRequest`; hata varsa i18n anahtarı döner. Ad ya da nokta zorunlu
 * (400 STOP_PLACE_REQUIRED); enlem ve boylam birlikte verilir.
 */
export function stopBody(
  values: StopFormValues,
  locationPointId: string | null,
  cargoIds: string[],
): StopRequest | { error: string } {
  const text = (value: string) => (value.trim() === "" ? null : value.trim());
  if (!locationPointId && !text(values.name)) {
    return { error: "operations.stops.placeRequired" };
  }
  const latitude = coordinate(values.latitude);
  const longitude = coordinate(values.longitude);
  if (
    Number.isNaN(latitude) ||
    Number.isNaN(longitude) ||
    (latitude === null) !== (longitude === null)
  ) {
    return { error: "operations.points.coordinatesIncomplete" };
  }
  return {
    kind: values.kind as StopKind,
    locationPointId,
    accountId: text(values.accountId),
    name: text(values.name),
    address: text(values.address),
    city: text(values.city),
    district: text(values.district),
    latitude,
    longitude,
    contactName: text(values.contactName),
    contactPhone: text(values.contactPhone),
    plannedAt: values.plannedAt ? toInstant(values.plannedAt) : null,
    notes: text(values.notes),
    cargoIds,
  };
}

/** Seçilen nokta kartının değerleri forma kopyalanır (sonradan değiştirilen alan isteği kazanır). */
export function applyPoint(values: StopFormValues, point: LocationPoint): StopFormValues {
  const pick = (value: string | number | null, current: string) =>
    value === null || value === "" ? current : String(value);
  return {
    ...values,
    name: pick(point.name, values.name),
    address: pick(point.address, values.address),
    city: pick(point.city, values.city),
    district: pick(point.district, values.district),
    latitude: pick(point.latitude, values.latitude),
    longitude: pick(point.longitude, values.longitude),
    accountId: pick(point.accountId, values.accountId),
    contactName: pick(point.contactName, values.contactName),
    contactPhone: pick(point.contactPhone, values.contactPhone),
  };
}

function initialValues(stop: Stop | null, kind: StopKind): StopFormValues {
  return {
    kind: stop?.kind ?? kind,
    accountId: stop?.accountId ?? "",
    name: stop?.name ?? "",
    address: stop?.address ?? "",
    city: stop?.city ?? "",
    district: stop?.district ?? "",
    latitude: stop?.latitude != null ? String(stop.latitude) : "",
    longitude: stop?.longitude != null ? String(stop.longitude) : "",
    contactName: stop?.contactName ?? "",
    contactPhone: stop?.contactPhone ?? "",
    plannedAt: stop?.plannedAt ? toLocalInput(stop.plannedAt) : "",
    notes: stop?.notes ?? "",
  };
}

/** Nokta kartından aramalı seçim (yalnız etkin noktalar; LIMITED kendi iş yerininkileri görür). */
export function LocationPointPicker({
  value,
  onChange,
}: {
  value: LocationPoint | null;
  onChange: (point: LocationPoint | null) => void;
}) {
  const { t } = useTranslation();
  const [input, setInput] = useState("");
  const points = useQuery({
    queryKey: ["shipment", "location-points", "pick", input],
    queryFn: () =>
      apiGet<Page<LocationPoint>>(
        `/shipment/location-points?active=true&size=20&sort=name&search=${encodeURIComponent(input)}`,
      ),
    placeholderData: keepPreviousData,
  });
  const options = points.data?.content ?? [];
  return (
    <Autocomplete
      id="durak-nokta"
      options={value && !options.some((p) => p.id === value.id) ? [value, ...options] : options}
      value={value}
      onChange={(_, next) => onChange(next)}
      inputValue={input}
      onInputChange={(_, next) => setInput(next)}
      filterOptions={(list) => list}
      isOptionEqualToValue={(option, selected) => option.id === selected.id}
      getOptionLabel={(option) =>
        [option.name, option.district, option.city].filter(Boolean).join(" · ")
      }
      loading={points.isFetching}
      noOptionsText={t("operations.stops.noPoints")}
      renderInput={(params) => (
        <TextField
          {...params}
          size="small"
          label={t("operations.stops.point")}
          helperText={t("operations.stops.pointHelp")}
        />
      )}
    />
  );
}

/** Durak ekle/düzenle penceresi. */
function StopDialog({
  shipment,
  stop,
  onClose,
  onSaved,
}: {
  shipment: Shipment;
  stop: Stop | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const options = useShipmentOptions();
  const stops = shipment.stops ?? [];
  // Yeni durak: ilk durak alım, sonrakiler teslim varsayılır.
  const [values, setValues] = useState(() =>
    initialValues(stop, stops.length === 0 ? "PICKUP" : "DELIVERY"),
  );
  const [point, setPoint] = useState<LocationPoint | null>(
    stop?.locationPointId
      ? ({ id: stop.locationPointId, name: stop.name ?? "" } as LocationPoint)
      : null,
  );
  const [cargoIds, setCargoIds] = useState<string[]>(stop?.cargoIds ?? []);
  const [problem, setProblem] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: (body: StopRequest) =>
      stop
        ? apiRequest("PUT", `/shipment/stops/${stop.id}`, body)
        : apiRequest("POST", `/shipment/shipments/${shipment.id}/stops`, body),
    onSuccess: onSaved,
  });
  const set = (name: keyof StopFormValues) => (event: { target: { value: string } }) => {
    setProblem(null);
    setValues((current) => ({ ...current, [name]: event.target.value }));
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    const body = stopBody(values, point?.id ?? null, cargoIds);
    if ("error" in body) {
      setProblem(t(body.error));
      return;
    }
    save.mutate(body);
  };
  const customers = options.data?.customers ?? [];
  const field = (name: keyof StopFormValues, extra: object = {}) => (
    <TextField
      id={`durak-${name}`}
      size="small"
      label={t(`operations.stops.field.${name}`)}
      value={values[name]}
      onChange={set(name)}
      {...extra}
    />
  );

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose}>
      <form noValidate onSubmit={submit}>
        <DialogTitle>{t(stop ? "operations.stops.edit" : "operations.stops.add")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            {problem && <Alert severity="error">{problem}</Alert>}
            <TextField
              id="durak-kind"
              size="small"
              select
              required
              label={t("operations.stops.field.kind")}
              value={values.kind}
              onChange={set("kind")}
            >
              {STOP_KINDS.map((kind) => (
                <MenuItem key={kind} value={kind}>
                  {t(`operations.stops.kind.${kind}`)}
                </MenuItem>
              ))}
            </TextField>
            <LocationPointPicker
              value={point}
              onChange={(next) => {
                setProblem(null);
                setPoint(next);
                if (next) {
                  setValues((current) => applyPoint(current, next));
                }
              }}
            />
            {field("name", { required: !point })}
            <TextField
              id="durak-accountId"
              size="small"
              select
              label={t("operations.stops.field.accountId")}
              value={values.accountId}
              onChange={set("accountId")}
            >
              <MenuItem value="">—</MenuItem>
              {customers.map((customer) => (
                <MenuItem key={customer.id} value={customer.id}>
                  {customer.label}
                </MenuItem>
              ))}
            </TextField>
            {field("address", { multiline: true })}
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {field("city", { fullWidth: true })}
              {field("district", { fullWidth: true })}
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {field("latitude", {
                fullWidth: true,
                slotProps: { htmlInput: { inputMode: "decimal" } },
              })}
              {field("longitude", {
                fullWidth: true,
                slotProps: { htmlInput: { inputMode: "decimal" } },
              })}
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              {field("contactName", { fullWidth: true })}
              {field("contactPhone", { fullWidth: true })}
            </Stack>
            {field("plannedAt", {
              type: "datetime-local",
              slotProps: { inputLabel: { shrink: true } },
            })}
            {field("notes", { multiline: true })}
            {shipment.cargo.length > 0 && (
              <Box role="group" aria-label={t("operations.stops.field.cargo")}>
                <Typography variant="subtitle2">{t("operations.stops.field.cargo")}</Typography>
                {shipment.cargo.map((cargo) => (
                  <FormControlLabel
                    key={cargo.id}
                    label={cargo.description}
                    control={
                      <Checkbox
                        checked={cargoIds.includes(cargo.id)}
                        onChange={(event) =>
                          setCargoIds((current) =>
                            event.target.checked
                              ? [...current, cargo.id]
                              : current.filter((id) => id !== cargo.id),
                          )
                        }
                      />
                    }
                  />
                ))}
              </Box>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Rota özeti: durak, tamamlanan, bekleyen (varılan dahil), teslim edilen / teslim durağı. */
export function RouteSummaryLine({ summary }: { summary: RouteSummary | null | undefined }) {
  const { t } = useTranslation();
  if (!summary || summary.stopCount === 0) {
    return null;
  }
  return (
    <Typography variant="body2" sx={{ mb: 1 }} data-testid="rota-ozeti">
      {t("operations.stops.summary", { ...summary })}
    </Typography>
  );
}

/**
 * Sefer çekmecesi "Duraklar" sekmesi (P4-UI2b, 1.17/1.18): sıra (yukarı/aşağı), nokta kartından
 * aramalı seçim, il/ilçe, koordinat ve harita bağlantısı, durak durumu ve rota özeti. Durak varken
 * çıkış/varış duraklardan türetilir (Genel sekmede kilitli).
 */
export function StopsSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [editing, setEditing] = useState<Stop | "new" | null>(null);
  const confirm = useConfirm({
    title: t("operations.stops.deleteTitle"),
    confirm: t("common.delete"),
    cancel: t("common.cancel"),
  });
  const stops = [...(shipment.stops ?? [])].sort((a, b) => a.sequenceNo - b.sequenceNo);
  const lock = stopLockReason(shipment.status);
  const structural = canDispatch && lock === null;
  const statusAllowed = canDispatch && STATUS_SHIPMENT.includes(shipment.status);
  const refresh = () => {
    setEditing(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
  };
  const reorder = useMutation({
    mutationFn: (stopIds: string[]) =>
      apiRequest("PUT", `/shipment/shipments/${shipment.id}/stops/order`, { stopIds }),
    onSuccess: refresh,
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/shipment/stops/${id}`),
    onSuccess: refresh,
  });
  const status = useMutation({
    mutationFn: ({ id, next }: { id: string; next: StopStatus }) =>
      apiRequest("POST", `/shipment/stops/${id}/status`, { status: next }),
    onSuccess: refresh,
  });
  const busy = reorder.isPending || remove.isPending || status.isPending;
  const error = reorder.error ?? remove.error ?? status.error;
  const place = (stop: Stop) => stop.name ?? "—";

  return (
    <Box>
      <SectionHeader title={t("operations.stops.title")}>
        {structural && (
          <Button variant="outlined" onClick={() => setEditing("new")}>
            {t("operations.stops.add")}
          </Button>
        )}
      </SectionHeader>
      {canDispatch && lock && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
          {t(lock)}
        </Typography>
      )}
      <RouteSummaryLine summary={shipment.routeSummary} />
      {error && <ErrorState error={error} />}
      {stops.length === 0 ? (
        <Typography color="text.secondary">{t("operations.stops.empty")}</Typography>
      ) : (
        <DataTable
          rows={stops}
          rowKey={(stop) => stop.id}
          columns={[
            { id: "seq", header: "#", render: (s) => s.sequenceNo },
            {
              id: "kind",
              header: t("operations.stops.field.kind"),
              render: (s) => t(`operations.stops.kind.${s.kind}`),
            },
            {
              id: "place",
              header: t("operations.stops.field.name"),
              render: (s) => (
                <>
                  <Typography variant="body2">{place(s)}</Typography>
                  {s.accountName && (
                    <Typography variant="caption" color="text.secondary">
                      {s.accountName}
                    </Typography>
                  )}
                </>
              ),
            },
            {
              id: "city",
              header: t("operations.stops.field.city"),
              render: (s) => [s.district, s.city].filter(Boolean).join(" / ") || "—",
            },
            {
              id: "map",
              header: t("operations.stops.coordinates"),
              render: (s) => {
                const url = mapsUrl(s.latitude, s.longitude);
                return url ? (
                  <Link href={url} target="_blank" rel="noopener noreferrer">
                    {t("operations.stops.openMap")}
                  </Link>
                ) : (
                  "—"
                );
              },
            },
            {
              id: "plannedAt",
              header: t("operations.stops.field.plannedAt"),
              render: (s) => (s.plannedAt ? formatDateTime(s.plannedAt) : "—"),
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (s) => (
                <Chip
                  size="small"
                  color={STOP_STATUS_COLORS[s.status]}
                  label={t(`operations.stops.status.${s.status}`)}
                />
              ),
            },
            {
              id: "actions",
              header: t("common.actions"),
              align: "right",
              render: (s) => {
                const up = moveStop(stops, s.id, -1);
                const down = moveStop(stops, s.id, 1);
                const final = isStopFinal(s);
                return (
                  <Stack
                    direction="row"
                    spacing={0.5}
                    useFlexGap
                    sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}
                  >
                    {structural && (
                      <>
                        <IconButton
                          size="small"
                          aria-label={t("operations.stops.moveUp", { name: place(s) })}
                          disabled={!up || busy}
                          onClick={() => up && reorder.mutate(up)}
                        >
                          <ArrowUpwardIcon fontSize="small" />
                        </IconButton>
                        <IconButton
                          size="small"
                          aria-label={t("operations.stops.moveDown", { name: place(s) })}
                          disabled={!down || busy}
                          onClick={() => down && reorder.mutate(down)}
                        >
                          <ArrowDownwardIcon fontSize="small" />
                        </IconButton>
                        <Button size="small" disabled={final} onClick={() => setEditing(s)}>
                          {t("common.edit")}
                        </Button>
                        <Button
                          size="small"
                          color="error"
                          disabled={final || busy}
                          onClick={async () => {
                            if (
                              await confirm.ask(
                                t("operations.stops.deleteBody", { name: place(s) }),
                              )
                            ) {
                              remove.mutate(s.id);
                            }
                          }}
                        >
                          {t("common.delete")}
                        </Button>
                      </>
                    )}
                    {statusAllowed &&
                      STOP_TRANSITIONS[s.status].map((next) => (
                        <Button
                          key={next}
                          size="small"
                          variant={next === "COMPLETED" ? "contained" : "text"}
                          disabled={busy}
                          onClick={() => status.mutate({ id: s.id, next })}
                        >
                          {t(`operations.stops.to.${next}`)}
                        </Button>
                      ))}
                  </Stack>
                );
              },
            },
          ]}
        />
      )}
      {editing && (
        <StopDialog
          shipment={shipment}
          stop={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={refresh}
        />
      )}
      {confirm.dialog}
    </Box>
  );
}
