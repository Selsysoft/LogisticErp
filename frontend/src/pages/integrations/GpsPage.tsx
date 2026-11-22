import { Alert, Box, Button, Chip, Link, Stack } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
} from "../finance/common";
import { formatDateTime } from "../operations/common";
import { matchesSearch, useListEmpty } from "./common";
import { Geofence, GeofenceEvent, VehiclePosition } from "./types";

const POSITION_SEARCH = "konum-ara";
const ZONE_SEARCH = "bolge-ara";
const EVENT_SEARCH = "olay-ara";

export function useEventFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "type",
      urlKey: "olay",
      apiParam: "type",
      label: t("integrations.field.event"),
    },
    cards: [
      {
        field: "plate",
        urlKey: "plaka",
        apiParam: "plate",
        label: t("fleet.field.plate"),
        searchable: true,
      },
      {
        field: "zone",
        urlKey: "bolge",
        apiParam: "zone",
        label: t("integrations.sections.geofences"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("integrations.filter.date"),
      fromKey: "olay-baslangic",
      toKey: "olay-bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: EVENT_SEARCH, apiParam: "search" }],
  };
}

/**
 * GPS (P4b-F6): son konumlar ve bölgeler adrese bağlı aramayla, bölge olayları dinamik süzgeçle
 * (olay türü, plaka, bölge, tarih). Bölge silme onay ister. Takip sağlayıcısı bağlantısı yok;
 * boş konum listesi bunu açıklar.
 */
export function GpsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [search] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const positions = useQuery({
    queryKey: ["integration", "gps", "positions"],
    queryFn: () => apiGet<VehiclePosition[]>("/integration/gps/positions"),
  });
  const zones = useQuery({
    queryKey: ["integration", "gps", "zones"],
    queryFn: () => apiGet<Geofence[]>("/integration/gps/geofences"),
  });
  const events = useQuery({
    queryKey: ["integration", "gps", "events"],
    queryFn: () => apiGet<GeofenceEvent[]>("/integration/gps/events"),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["integration", "gps"] });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/integration/gps/geofences/${id}`),
    onSuccess: refresh,
  });
  const confirm = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.delete"),
    cancel: t("integrations.confirm.cancel"),
  });
  const askRemove = async (zone: Geofence) => {
    if (await confirm.ask(t("integrations.confirm.deleteGeofence", { name: zone.name }))) {
      remove.mutate(zone.id);
    }
  };

  const positionRows = (positions.data ?? []).filter((r) =>
    matchesSearch(`${r.plate} ${r.shipmentNumber ?? ""}`, search.get(POSITION_SEARCH)),
  );
  const zoneRows = (zones.data ?? []).filter((r) => matchesSearch(r.name, search.get(ZONE_SEARCH)));
  const positionsEmpty = useListEmpty(null, [POSITION_SEARCH]);
  const zonesEmpty = useListEmpty(null, [ZONE_SEARCH]);
  const eventConfig = useEventFilter();
  const eventFilter = useClientFacets(events.data, events.data?.length, eventConfig, {
    fields: {
      type: {
        value: (r) => r.type,
        label: (v) => t(`integrations.geofenceEvent.${v}`),
        options: ["ENTER", "EXIT"],
      },
      plate: { value: (r) => r.plate },
      zone: { value: (r) => r.geofenceName },
    },
    date: (r) => r.occurredAt,
    text: {
      urlKey: EVENT_SEARCH,
      of: (r) => `${r.plate} ${r.geofenceName} ${r.shipmentNumber ?? ""}`,
    },
  });
  const eventPaging = useClientPaging(eventFilter.rows, eventFilter.filterKey);
  const eventsEmpty = useListEmpty(eventConfig);
  const addZone = canEdit && (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("integrations.action.addGeofence")}
    </Button>
  );

  return (
    <Stack spacing={3}>
      <Alert severity="info">{t("integrations.notice.gps")}</Alert>
      {confirm.dialog}
      <Box>
        <SectionHeader title={t("integrations.sections.positions")}>
          <UrlSearchField
            id="konum-ara"
            urlKey={POSITION_SEARCH}
            label={t("integrations.filter.searchPositions")}
          />
        </SectionHeader>
        <QueryState isPending={positions.isPending} error={positions.error} />
        {positions.data && (
          <DataTable
            rows={positionRows}
            rowKey={(row) => row.vehicleId}
            empty={positionsEmpty({
              title: t("integrations.empty.positions"),
              description: t("integrations.empty.positionsHint"),
            })}
            columns={[
              { header: t("fleet.field.plate"), render: (r) => r.plate },
              { header: t("integrations.field.when"), render: (r) => formatDateTime(r.recordedAt) },
              {
                header: t("integrations.field.location"),
                render: (r) => `${r.latitude}, ${r.longitude}`,
              },
              { header: t("integrations.field.speed"), align: "right", render: (r) => r.speedKmh },
              {
                header: t("customs.field.shipment"),
                render: (r) =>
                  r.shipmentId && (
                    <Link component={RouterLink} to={`/operations/shipments/${r.shipmentId}`}>
                      {r.shipmentNumber}
                    </Link>
                  ),
              },
            ]}
          />
        )}
      </Box>
      <Box>
        <SectionHeader title={t("integrations.sections.geofences")}>
          <UrlSearchField
            id="bolge-ara"
            urlKey={ZONE_SEARCH}
            label={t("integrations.filter.searchGeofences")}
          />
          {addZone}
        </SectionHeader>
        {remove.isError && <ErrorState error={remove.error} />}
        <QueryState isPending={zones.isPending} error={zones.error} />
        {zones.data && (
          <DataTable
            rows={zoneRows}
            rowKey={(row) => row.id}
            empty={zonesEmpty({
              title: t("integrations.empty.geofences"),
              description: t("integrations.empty.geofencesHint"),
              action: addZone,
            })}
            columns={[
              { header: t("finance.field.name"), render: (r) => r.name },
              {
                header: t("integrations.field.location"),
                render: (r) => `${r.latitude}, ${r.longitude}`,
              },
              {
                header: t("integrations.field.radius"),
                align: "right",
                render: (r) => r.radiusM,
              },
              {
                header: t("common.actions"),
                align: "right",
                render: (r) =>
                  canEdit && (
                    <Button size="small" color="error" onClick={() => void askRemove(r)}>
                      {t("common.delete")}
                    </Button>
                  ),
              },
            ]}
          />
        )}
      </Box>
      <Box>
        <SectionHeader title={t("integrations.sections.events")}>
          <UrlSearchField
            id="olay-ara"
            urlKey={EVENT_SEARCH}
            label={t("integrations.filter.searchEvents")}
          />
        </SectionHeader>
        <FacetFilterBar id="olay-suzgec" config={eventConfig} client={eventFilter.state} />
        <QueryState isPending={events.isPending} error={events.error} />
        {events.data && (
          <DataTable
            rows={eventPaging.pageRows}
            rowKey={(row) => row.id}
            pagination={eventPaging.pagination}
            empty={eventsEmpty({
              title: t("integrations.empty.events"),
              description: t("integrations.empty.eventsHint"),
            })}
            columns={[
              { header: t("integrations.field.when"), render: (r) => formatDateTime(r.occurredAt) },
              { header: t("fleet.field.plate"), render: (r) => r.plate },
              { header: t("finance.field.name"), render: (r) => r.geofenceName },
              {
                header: t("integrations.field.event"),
                render: (r) => (
                  <Chip size="small" label={t(`integrations.geofenceEvent.${r.type}`)} />
                ),
              },
              { header: t("customs.field.shipment"), render: (r) => r.shipmentNumber },
            ]}
          />
        )}
      </Box>
      {adding && (
        <FormDialog
          title={t("integrations.action.addGeofence")}
          fields={[
            { name: "name", label: t("finance.field.name"), required: true },
            { name: "latitude", label: t("integrations.field.latitude"), required: true },
            { name: "longitude", label: t("integrations.field.longitude"), required: true },
            {
              name: "radiusM",
              label: t("integrations.field.radius"),
              required: true,
              defaultValue: "500",
            },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/integration/gps/geofences", {
              name: values.name,
              latitude: values.latitude.replace(",", "."),
              longitude: values.longitude.replace(",", "."),
              radiusM: Number(values.radiusM),
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
