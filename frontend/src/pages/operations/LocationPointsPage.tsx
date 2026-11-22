import CloseIcon from "@mui/icons-material/Close";
import {
  Box,
  Button,
  Chip,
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
import { useSearchParams } from "react-router-dom";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { Facet } from "../../components/filters/FacetFilterCard";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  formatDate,
  QueryState,
  SectionHeader,
  useBranchOptions,
  useCan,
  useConfirm,
} from "../finance/common";
import { Page } from "../finance/types";
import { useShipmentOptions } from "./common";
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

/**
 * Formdan `SaveLocationPointRequest` (PUT tüm alanları değiştirir); hata varsa i18n anahtarı.
 * Enlem ve boylam birlikte verilir (400 COORDINATES_INCOMPLETE); iş yeri boşsa tüm iş yerleri.
 */
export function pointBody(values: PointValues): SaveLocationPointRequest | { error: string } {
  const text = (value: string) => (value.trim() === "" ? null : value.trim());
  const coordinate = (value: string) => {
    const normalized = value.trim().replace(",", ".");
    if (normalized === "") return null;
    return /^-?\d+(\.\d+)?$/.test(normalized) ? Number(normalized) : Number.NaN;
  };
  if (!text(values.name)) {
    return { error: "common.required" };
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

/** Nokta kartı formu (çekmece içinde): yeni ya da mevcut nokta; sil (pasif kayıt, geri alınamaz). */
function PointForm({ point, onDone }: { point: LocationPoint | null; onDone: () => void }) {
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
  const url = mapsUrl(point?.latitude ?? null, point?.longitude ?? null);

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
        {url && (
          <Link href={url} target="_blank" rel="noopener noreferrer" variant="body2">
            {t("operations.stops.openMap")}
          </Link>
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
function PointDrawer() {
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
  const config = useLocationPointFilters();
  const [search, setSearch] = useSearchParams();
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
                <Link component="button" type="button" onClick={() => open(r.id)}>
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
                const url = mapsUrl(r.latitude, r.longitude);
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
              render: (r) => formatDate(r.updatedAt),
            },
          ]}
        />
      )}
      <PointDrawer />
    </>
  );
}
