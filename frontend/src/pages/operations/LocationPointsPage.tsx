import CloseIcon from "@mui/icons-material/Close";
import PlaceOutlinedIcon from "@mui/icons-material/PlaceOutlined";
import SendOutlinedIcon from "@mui/icons-material/SendOutlined";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Drawer,
  FormControlLabel,
  IconButton,
  Link,
  MenuItem,
  Stack,
  Switch,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, KeyboardEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { Facet } from "../../components/filters/FacetFilterCard";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { TOKENS } from "../../theme";
import {
  DataTable,
  QueryState,
  SectionHeader,
  useBranchOptions,
  useCan,
  useConfirm,
} from "../finance/common";
import { Page } from "../finance/types";
import { Driver } from "../fleet/types";
import { useDriverOptions } from "../fleet/vehicleApi";
import { formatDateTime, useShipmentOptions } from "./common";
import { useListEmpty } from "./listTools";
import { mapsUrl } from "./StopsSection";
import { LocationPoint, SaveLocationPointRequest } from "./types";

/** Adres anahtarları: `?nokta=<id|yeni>` çekmece; sayfa/boyut; süzgeçler `useLocationPointFilters`. */
export const POINT_PARAM = "nokta";
const NEW_POINT = "yeni";
const PAGE_KEY = "sayfa";
const SIZE_KEY = "boyut";
const SEARCH_KEY = "ara";

export function useLocationPointFilters(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "city",
        urlKey: "il",
        apiParam: "city",
        label: t("operations.points.field.city"),
        searchable: true,
      },
      {
        field: "account",
        urlKey: "cari",
        apiParam: "accountId",
        label: t("operations.points.field.accountId"),
        searchable: true,
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchId",
        label: t("operations.points.field.branchId"),
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
    resetKeys: [PAGE_KEY],
  };
}

const fetchFacets = (params: URLSearchParams) =>
  apiGet<Facet[]>(`/shipment/location-points/facets?${params}`);

type PointValues = Record<
  | "name"
  | "address"
  | "city"
  | "district"
  | "latitude"
  | "longitude"
  | "accountId"
  | "contactName"
  | "contactPhone"
  | "branchId",
  string
> & { active: boolean };

function valuesOf(point: LocationPoint | null): PointValues {
  return {
    name: point?.name ?? "",
    address: point?.address ?? "",
    city: point?.city ?? "",
    district: point?.district ?? "",
    latitude: point?.latitude != null ? String(point.latitude) : "",
    longitude: point?.longitude != null ? String(point.longitude) : "",
    accountId: point?.accountId ?? "",
    contactName: point?.contactName ?? "",
    contactPhone: point?.contactPhone ?? "",
    branchId: point?.branchId ?? "",
    active: point?.active ?? true,
  };
}

function parseCoord(value: string): number | null {
  const normalized = value.trim().replace(",", ".");
  if (normalized === "") return null;
  return /^-?\d+(\.\d+)?$/.test(normalized) ? Number(normalized) : Number.NaN;
}

/**
 * Harita bağlantısı: enlem/boylam varsa doğrudan koordinatı, yoksa adres/ilçe/il (veya nokta adı)
 * ile Google Haritalar aramasını açar.
 */
export function pointMapsUrl(point: {
  latitude?: number | null;
  longitude?: number | null;
  address?: string | null;
  district?: string | null;
  city?: string | null;
  name?: string | null;
}): string | null {
  const exact = mapsUrl(point.latitude ?? null, point.longitude ?? null);
  if (exact) return exact;
  const parts: string[] = [];
  const pushUnique = (value: string | null | undefined) => {
    const text = value?.trim();
    if (!text) return;
    const lower = text.toLocaleLowerCase("tr");
    if (parts.some((existing) => existing.toLocaleLowerCase("tr").includes(lower))) return;
    parts.push(text);
  };
  pushUnique(point.address);
  pushUnique(point.district);
  pushUnique(point.city);
  const query = parts.length > 0 ? parts.join(", ") : point.name?.trim();
  if (!query) return null;
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(query)}`;
}

/** Şoföre gönderilecek konum mesajı metni (harita bağlantısı dahil). */
export function buildLocationMessage(
  point: Pick<
    LocationPoint,
    | "name"
    | "address"
    | "district"
    | "city"
    | "latitude"
    | "longitude"
    | "contactName"
    | "contactPhone"
  >,
  note: string,
  labels: {
    location: string;
    address: string;
    coordinates: string;
    contact: string;
    note: string;
    map: string;
  },
): string {
  const lines: string[] = [`${labels.location}: ${point.name}`];
  const addressParts: string[] = [];
  const pushPart = (value: string | null | undefined) => {
    const text = value?.trim();
    if (!text) return;
    const lower = text.toLocaleLowerCase("tr");
    if (addressParts.some((existing) => existing.toLocaleLowerCase("tr").includes(lower))) return;
    addressParts.push(text);
  };
  pushPart(point.address);
  pushPart(point.district);
  pushPart(point.city);
  if (addressParts.length > 0) {
    lines.push(`${labels.address}: ${addressParts.join(", ")}`);
  }
  if (point.latitude != null && point.longitude != null) {
    lines.push(`${labels.coordinates}: ${point.latitude}, ${point.longitude}`);
  }
  const contact = [point.contactName?.trim(), point.contactPhone?.trim()]
    .filter(Boolean)
    .join(" · ");
  if (contact) {
    lines.push(`${labels.contact}: ${contact}`);
  }
  if (note.trim()) {
    lines.push(`${labels.note}: ${note.trim()}`);
  }
  const url = pointMapsUrl(point);
  if (url) {
    lines.push(`${labels.map}: ${url}`);
  }
  return lines.join("\n");
}

/**
 * Formdan `SaveLocationPointRequest` (PUT tüm alanları değiştirir); hata varsa i18n anahtarı.
 * Enlem ve boylam birlikte verilir (400 COORDINATES_INCOMPLETE); iş yeri boşsa tüm iş yerleri.
 */
export function pointBody(values: PointValues): SaveLocationPointRequest | { error: string } {
  const text = (value: string) => (value.trim() === "" ? null : value.trim());
  if (!text(values.name)) {
    return { error: "common.required" };
  }
  const latitude = parseCoord(values.latitude);
  const longitude = parseCoord(values.longitude);
  if (
    Number.isNaN(latitude) ||
    Number.isNaN(longitude) ||
    (latitude === null) !== (longitude === null)
  ) {
    return { error: "operations.points.coordinatesIncomplete" };
  }
  return {
    name: values.name.trim(),
    address: text(values.address),
    city: text(values.city),
    district: text(values.district),
    latitude,
    longitude,
    accountId: text(values.accountId),
    contactName: text(values.contactName),
    contactPhone: text(values.contactPhone),
    branchId: text(values.branchId),
    active: values.active,
  };
}

/** Nokta konumunu seçilen şoföre Şoför Masası mesajı olarak gönderen pencere. */
function SendLocationDialog({
  point,
  onClose,
  onSent,
}: {
  point: LocationPoint | null;
  onClose: () => void;
  onSent: (sent: { pointName: string; driverId: string; driverName: string }) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const driversQuery = useDriverOptions(!!point);
  const [selectedDriver, setSelectedDriver] = useState<Driver | null>(null);
  const [note, setNote] = useState("");
  const allDrivers = driversQuery.data ?? [];
  const activeDrivers = allDrivers.filter((driver) => driver.status === "ACTIVE");
  const driverOptions = activeDrivers.length > 0 ? activeDrivers : allDrivers;

  const send = useMutation({
    mutationFn: async ({ targetPoint, driver }: { targetPoint: LocationPoint; driver: Driver }) => {
      const body = buildLocationMessage(targetPoint, note, {
        location: t("operations.points.sendToDriverMessage.location"),
        address: t("operations.points.sendToDriverMessage.address"),
        coordinates: t("operations.points.sendToDriverMessage.coordinates"),
        contact: t("operations.points.sendToDriverMessage.contact"),
        note: t("operations.points.sendToDriverMessage.note"),
        map: t("operations.points.sendToDriverMessage.map"),
      });
      const form = new FormData();
      form.set("clientId", crypto.randomUUID());
      form.set("body", body);
      await apiUpload(`/fleet/drivers/${driver.id}/messages`, form);
      return { pointName: targetPoint.name, driverId: driver.id, driverName: driver.fullName };
    },
    onSuccess: (sent) => {
      void client.invalidateQueries({ queryKey: ["chat"] });
      void client.invalidateQueries({ queryKey: ["chat-desk"] });
      setSelectedDriver(null);
      setNote("");
      onSent(sent);
    },
  });

  const handleClose = () => {
    if (send.isPending) return;
    setSelectedDriver(null);
    setNote("");
    send.reset();
    onClose();
  };

  const url = point ? pointMapsUrl(point) : null;
  const addressLine = point
    ? [point.address, [point.district, point.city].filter(Boolean).join(" / ")]
        .filter((part, idx, list) => {
          const text = part?.trim();
          if (!text) return false;
          if (
            idx === 1 &&
            list[0]?.toLocaleLowerCase("tr").includes(text.toLocaleLowerCase("tr"))
          ) {
            return false;
          }
          return true;
        })
        .join(" · ")
    : "";

  return (
    <Dialog open={!!point} onClose={handleClose} fullWidth maxWidth="sm">
      <DialogTitle>
        <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
          <Typography variant="h6" component="span">
            {t("operations.points.sendToDriverTitle")}
          </Typography>
          <IconButton aria-label={t("common.close")} onClick={handleClose} size="small">
            <CloseIcon fontSize="small" />
          </IconButton>
        </Stack>
      </DialogTitle>
      <DialogContent dividers>
        {point && (
          <Stack spacing={2}>
            {send.error && <ErrorState error={send.error} />}
            <Box
              sx={{
                p: 1.5,
                borderRadius: 1.5,
                border: `1px solid ${TOKENS.divider}`,
                bgcolor: TOKENS.dialog.band,
              }}
            >
              <Typography variant="subtitle2" sx={{ fontWeight: 600 }}>
                {point.name}
              </Typography>
              {addressLine && (
                <Typography variant="body2" color="text.secondary" sx={{ mt: 0.25 }}>
                  {addressLine}
                </Typography>
              )}
              {point.latitude != null && point.longitude != null && (
                <Typography
                  variant="caption"
                  color="text.secondary"
                  sx={{ display: "block", mt: 0.25, fontVariantNumeric: "tabular-nums" }}
                >
                  {point.latitude}, {point.longitude}
                </Typography>
              )}
              {url && (
                <Link
                  href={url}
                  target="_blank"
                  rel="noopener noreferrer"
                  variant="body2"
                  sx={{ display: "inline-flex", alignItems: "center", gap: 0.4, mt: 0.75 }}
                >
                  <PlaceOutlinedIcon sx={{ fontSize: 15 }} aria-hidden="true" />
                  {t("operations.stops.openMap")}
                </Link>
              )}
            </Box>
            {driversQuery.error && <ErrorState error={driversQuery.error} />}
            <Autocomplete
              options={driverOptions}
              loading={driversQuery.isPending}
              value={selectedDriver}
              onChange={(_, value) => setSelectedDriver(value)}
              getOptionLabel={(driver) => `${driver.fullName} (${driver.code})`}
              isOptionEqualToValue={(option, value) => option.id === value.id}
              noOptionsText={t("operations.points.sendToDriverNoDrivers")}
              renderInput={(params) => (
                <TextField
                  {...params}
                  size="small"
                  required
                  label={t("operations.points.sendToDriverSelect")}
                />
              )}
            />
            <TextField
              size="small"
              multiline
              minRows={2}
              label={t("operations.points.sendToDriverNote")}
              placeholder={t("operations.points.sendToDriverNotePlaceholder")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </Stack>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 1.5 }}>
        <Button onClick={handleClose} disabled={send.isPending}>
          {t("common.cancel")}
        </Button>
        <Button
          variant="contained"
          startIcon={<SendOutlinedIcon sx={{ fontSize: "16px !important" }} />}
          disabled={!point || !selectedDriver || send.isPending}
          onClick={() => {
            if (point && selectedDriver) {
              send.mutate({ targetPoint: point, driver: selectedDriver });
            }
          }}
        >
          {t("operations.points.sendToDriverSubmit")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/** Nokta kartı formu (çekmece içinde): yeni ya da mevcut nokta; sil (pasif kayıt, geri alınamaz). */
function PointForm({
  point,
  onDone,
  onSendToDriver,
}: {
  point: LocationPoint | null;
  onDone: () => void;
  onSendToDriver?: (point: LocationPoint) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("SHIPMENT_DISPATCH");
  const options = useShipmentOptions();
  const { optionsFor } = useBranchOptions();
  const [values, setValues] = useState(() => valuesOf(point));
  const [problem, setProblem] = useState<string | null>(null);
  const confirm = useConfirm({
    title: t("operations.points.deleteTitle"),
    confirm: t("common.delete"),
    cancel: t("common.cancel"),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["shipment", "location-points"] });
  const save = useMutation({
    mutationFn: (body: SaveLocationPointRequest) =>
      point
        ? apiRequest<LocationPoint>("PUT", `/shipment/location-points/${point.id}`, body)
        : apiRequest<LocationPoint>("POST", "/shipment/location-points", body),
    onSuccess: () => {
      void refresh();
      onDone();
    },
  });
  const remove = useMutation({
    mutationFn: () => apiRequest("DELETE", `/shipment/location-points/${point?.id}`),
    onSuccess: () => {
      void refresh();
      onDone();
    },
  });
  const set =
    (name: Exclude<keyof PointValues, "active">) => (event: { target: { value: string } }) => {
      setProblem(null);
      setValues((current) => ({ ...current, [name]: event.target.value }));
    };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    const body = pointBody(values);
    if ("error" in body) {
      setProblem(t(body.error));
      return;
    }
    save.mutate(body);
  };
  const field = (name: Exclude<keyof PointValues, "active">, extra: object = {}) => (
    <TextField
      id={`nokta-${name}`}
      size="small"
      label={t(`operations.points.field.${name}`)}
      value={values[name]}
      onChange={set(name)}
      disabled={!canEdit}
      {...extra}
    />
  );
  const customers = [...(options.data?.customers ?? [])];
  if (point?.accountId && !customers.some((c) => c.id === point.accountId)) {
    customers.unshift({ id: point.accountId, label: point.accountName ?? point.accountId });
  }
  const lat = parseCoord(values.latitude);
  const lng = parseCoord(values.longitude);
  const url = pointMapsUrl({
    latitude: lat != null && !Number.isNaN(lat) ? lat : null,
    longitude: lng != null && !Number.isNaN(lng) ? lng : null,
    address: values.address,
    district: values.district,
    city: values.city,
    name: values.name,
  });

  return (
    <Box component="form" noValidate onSubmit={submit}>
      <Stack spacing={2}>
        {(save.error ?? remove.error) && <ErrorState error={save.error ?? remove.error} />}
        {problem && (
          <Typography role="alert" color="error" variant="body2">
            {problem}
          </Typography>
        )}
        {field("name", { required: true })}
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
        {(url || (point && onSendToDriver)) && (
          <Stack
            direction="row"
            spacing={1.5}
            useFlexGap
            sx={{ alignItems: "center", flexWrap: "wrap" }}
          >
            {url && (
              <Link
                href={url}
                target="_blank"
                rel="noopener noreferrer"
                variant="body2"
                sx={{ display: "inline-flex", alignItems: "center", gap: 0.4 }}
              >
                <PlaceOutlinedIcon sx={{ fontSize: 16 }} aria-hidden="true" />
                {t("operations.stops.openMap")}
              </Link>
            )}
            {point && onSendToDriver && (
              <Button
                size="small"
                variant="outlined"
                startIcon={<SendOutlinedIcon sx={{ fontSize: "15px !important" }} />}
                onClick={() => onSendToDriver(point)}
              >
                {t("operations.points.sendToDriver")}
              </Button>
            )}
          </Stack>
        )}
        {field("accountId", {
          select: true,
          children: [
            <MenuItem key="" value="">
              —
            </MenuItem>,
            ...customers.map((customer) => (
              <MenuItem key={customer.id} value={customer.id}>
                {customer.label}
              </MenuItem>
            )),
          ],
        })}
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          {field("contactName", { fullWidth: true })}
          {field("contactPhone", { fullWidth: true })}
        </Stack>
        {field("branchId", {
          select: true,
          helperText: t("operations.points.branchHelp"),
          children: [
            <MenuItem key="" value="">
              {t("operations.points.allBranches")}
            </MenuItem>,
            ...optionsFor(point?.branchId).map((option) => (
              <MenuItem key={option.value} value={option.value}>
                {option.label}
              </MenuItem>
            )),
          ],
        })}
        <FormControlLabel
          label={t("operations.points.field.active")}
          control={
            <Switch
              checked={values.active}
              disabled={!canEdit}
              onChange={(event) =>
                setValues((current) => ({ ...current, active: event.target.checked }))
              }
            />
          }
        />
        {canEdit && (
          <Stack direction="row" spacing={1}>
            <Button type="submit" variant="contained" disabled={save.isPending}>
              {t("common.save")}
            </Button>
            {point && (
              <Button
                color="error"
                disabled={remove.isPending}
                onClick={async () => {
                  if (await confirm.ask(t("operations.points.deleteBody", { name: point.name }))) {
                    remove.mutate();
                  }
                }}
              >
                {t("common.delete")}
              </Button>
            )}
          </Stack>
        )}
      </Stack>
      {confirm.dialog}
    </Box>
  );
}

/** Nokta çekmecesi (kalıcı, modal değil): `?nokta=<id>` mevcut, `?nokta=yeni` yeni kayıt. */
function PointDrawer({ onSendToDriver }: { onSendToDriver?: (point: LocationPoint) => void }) {
  const { t } = useTranslation();
  const [search, setSearch] = useSearchParams();
  const id = search.get(POINT_PARAM);
  const isNew = id === NEW_POINT;
  const point = useQuery({
    queryKey: ["shipment", "location-points", "detail", id],
    queryFn: () => apiGet<LocationPoint>(`/shipment/location-points/${id}`),
    enabled: !!id && !isNew,
  });
  const close = () =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      next.delete(POINT_PARAM);
      return next;
    });
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!id}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 560 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "nokta-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") close();
          },
        },
      }}
    >
      {id && (
        <>
          <Stack
            direction="row"
            sx={{ alignItems: "center", justifyContent: "space-between", mb: 2 }}
          >
            <Typography id="nokta-cekmece-baslik" variant="h6" component="h2">
              {isNew
                ? t("operations.points.new")
                : (point.data?.name ?? t("operations.points.title"))}
            </Typography>
            <IconButton aria-label={t("operations.points.close")} onClick={close}>
              <CloseIcon />
            </IconButton>
          </Stack>
          {isNew ? (
            <PointForm key="yeni" point={null} onDone={close} />
          ) : point.data ? (
            <PointForm
              key={point.data.id + point.data.updatedAt}
              point={point.data}
              onDone={close}
              onSendToDriver={onSendToDriver}
            />
          ) : (
            <QueryState isPending={point.isPending} error={point.error} />
          )}
        </>
      )}
    </Drawer>
  );
}

/**
 * Yükleme/teslim noktaları (P4-UI2b, 1.18): aramalı dinamik süzgeç (il, cari, iş yeri) adreste, satıra
 * tıklanınca sağ çekmecede nokta kartı. Seferde durak eklerken bu kartlardan seçilir.
 */
export function LocationPointsPage() {
  const { t } = useTranslation();
  const canEdit = useCan("SHIPMENT_DISPATCH");
  const canSendToDriver = useCan("FLEET_VIEW");
  const config = useLocationPointFilters();
  const [search, setSearch] = useSearchParams();
  const [sendingPoint, setSendingPoint] = useState<LocationPoint | null>(null);
  const [sentNotice, setSentNotice] = useState<{ text: string; driverId: string } | null>(null);
  const page = Math.max(0, Number(search.get(PAGE_KEY) ?? 0) || 0);
  const size = Number(search.get(SIZE_KEY) ?? 20) || 20;
  const params = filterApiParams(search, config);
  params.set("page", String(page));
  params.set("size", String(size));
  params.set("sort", "name,asc");
  const points = useQuery({
    queryKey: ["shipment", "location-points", "list", params.toString()],
    queryFn: () => apiGet<Page<LocationPoint>>(`/shipment/location-points?${params}`),
    placeholderData: keepPreviousData,
  });
  const setParam = (key: string, value: string | null) =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      if (value === null) next.delete(key);
      else next.set(key, value);
      return next;
    });
  const open = (id: string) => setParam(POINT_PARAM, id);
  const listEmpty = useListEmpty(config);

  return (
    <>
      <SectionHeader title={t("operations.points.title")}>
        <UrlSearchField
          id="nokta-ara"
          urlKey={SEARCH_KEY}
          label={t("operations.lists.search")}
          helperText={t("operations.points.search")}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => open(NEW_POINT)}>
            {t("operations.points.new")}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar
        id="nokta-suzgec"
        config={config}
        queryKey={["shipment", "location-points"]}
        fetchFacets={fetchFacets}
      />
      {sentNotice && (
        <Alert
          severity="success"
          onClose={() => setSentNotice(null)}
          action={
            <Button
              size="small"
              color="inherit"
              component={RouterLink}
              to={`/driver-desk?surucu=${sentNotice.driverId}`}
            >
              {t("operations.points.sendToDriverOpenDesk")}
            </Button>
          }
          sx={{ mb: 1.5 }}
        >
          {sentNotice.text}
        </Alert>
      )}
      <QueryState isPending={points.isPending} error={points.error} />
      {points.data && (
        <DataTable
          rows={points.data.content}
          rowKey={(row) => row.id}
          empty={listEmpty({
            title: t("operations.lists.points.empty"),
            description: t("operations.lists.points.emptyHint"),
            action: canEdit ? (
              <Button variant="contained" onClick={() => open(NEW_POINT)}>
                {t("operations.points.new")}
              </Button>
            ) : undefined,
          })}
          pagination={{
            count: points.data.totalElements,
            page,
            size,
            onPage: (next) => setParam(PAGE_KEY, next > 0 ? String(next) : null),
            onSize: (next) => setParam(SIZE_KEY, String(next)),
          }}
          columns={[
            {
              id: "name",
              header: t("operations.points.field.name"),
              render: (r) => (
                <Link
                  component="button"
                  type="button"
                  onClick={() => open(r.id)}
                  sx={{ textAlign: "left" }}
                >
                  {r.name}
                </Link>
              ),
            },
            {
              id: "city",
              header: t("operations.points.field.city"),
              render: (r) => [r.district, r.city].filter(Boolean).join(" / ") || "—",
            },
            {
              id: "address",
              header: t("operations.points.field.address"),
              render: (r) => r.address ?? "—",
            },
            {
              id: "account",
              header: t("operations.points.field.accountId"),
              render: (r) => r.accountName ?? "—",
            },
            {
              id: "branch",
              header: t("operations.points.field.branchId"),
              render: (r) => r.branchName ?? t("operations.points.allBranches"),
            },
            {
              id: "map",
              header: t("operations.stops.coordinates"),
              render: (r) => {
                const url = pointMapsUrl(r);
                return url ? (
                  <Link
                    href={url}
                    target="_blank"
                    rel="noopener noreferrer"
                    title={
                      r.latitude != null && r.longitude != null
                        ? `${r.latitude}, ${r.longitude}`
                        : undefined
                    }
                    sx={{
                      display: "inline-flex",
                      alignItems: "center",
                      gap: 0.4,
                      whiteSpace: "nowrap",
                    }}
                  >
                    <PlaceOutlinedIcon sx={{ fontSize: 15 }} aria-hidden="true" />
                    {t("operations.stops.openMap")}
                  </Link>
                ) : (
                  "—"
                );
              },
            },
            {
              id: "active",
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={r.active ? "success" : "default"}
                  label={t(r.active ? "operations.points.active" : "operations.points.passive")}
                />
              ),
            },
            {
              id: "updatedAt",
              header: t("operations.points.updatedAt"),
              render: (r) => (
                <Box
                  component="span"
                  sx={{ whiteSpace: "nowrap", fontVariantNumeric: "tabular-nums" }}
                >
                  {formatDateTime(r.updatedAt)}
                </Box>
              ),
            },
            ...(canSendToDriver
              ? [
                  {
                    id: "actions",
                    header: t("common.actions"),
                    align: "right" as const,
                    render: (r: LocationPoint) => (
                      <Button
                        size="small"
                        variant="outlined"
                        startIcon={<SendOutlinedIcon sx={{ fontSize: "14px !important" }} />}
                        sx={{ whiteSpace: "nowrap", minWidth: 0, px: 1, py: 0.25 }}
                        onClick={() => setSendingPoint(r)}
                      >
                        {t("operations.points.sendToDriver")}
                      </Button>
                    ),
                  },
                ]
              : []),
          ]}
        />
      )}
      <PointDrawer onSendToDriver={canSendToDriver ? (p) => setSendingPoint(p) : undefined} />
      <SendLocationDialog
        point={sendingPoint}
        onClose={() => setSendingPoint(null)}
        onSent={({ pointName, driverId, driverName }) => {
          setSendingPoint(null);
          setSentNotice({
            text: t("operations.points.sendToDriverSent", { point: pointName, driver: driverName }),
            driverId,
          });
        }}
      />
    </>
  );
}
