import { Box, Button, Chip, Link } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import {
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { DataTable, QueryState, SectionHeader, shiftDays, today, useCan } from "../finance/common";
import { formatDateTime, STATUS_COLORS, STATUSES } from "./common";
import { DateRangeFields, useListEmpty, useUrlDateRange } from "./listTools";
import { ShipmentDrawer } from "./ShipmentDrawer";
import { useShipmentDrawer } from "./shipmentDrawerParams";
import { BoardRow } from "./types";

const DEFAULT_RANGE_DAYS = 7;
const SEARCH_KEY = "ara";
const ASSIGNMENTS = ["UNASSIGNED", "OWN", "SUBCONTRACTED"] as const;

/** Etabın atama durumu: taşeron etabı atanmış sayılır; araçsız özmal etap "atanmadı". */
function assignmentOf(row: BoardRow): (typeof ASSIGNMENTS)[number] {
  if (row.leg.carrierAccountId) return "SUBCONTRACTED";
  return row.leg.vehicleId ? "OWN" : "UNASSIGNED";
}

function useBoardFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`operations.lists.board.${name}`);
  return {
    chips: { field: "status", urlKey: "durum", apiParam: "status", label: label("status") },
    cards: [
      { field: "assignment", urlKey: "atama", apiParam: "assignment", label: label("assignment") },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: label("plate") },
      { field: "driver", urlKey: "surucu", apiParam: "driverId", label: label("driver") },
      { field: "carrier", urlKey: "taseron", apiParam: "carrierId", label: label("carrier") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Sevkiyat panosu (P4b-F1): tarih aralığındaki etaplar. Tarih, arama ve süzgeç (durum, atama,
 * plaka, sürücü, taşeron) adreste; uç tam dizi döndürdüğü için süzgeç istemcidedir. Atanmamış etap
 * Araç sütununda "Atanmadı" ve "Ata" ile sefer çekmecesini etaplar sekmesinde açar.
 */
export function BoardPage() {
  const { t } = useTranslation();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const drawer = useShipmentDrawer();
  const range = useUrlDateRange("baslangic", "bitis", {
    from: today(),
    to: shiftDays(today(), DEFAULT_RANGE_DAYS),
  });
  const config = useBoardFilter();
  const listEmpty = useListEmpty(config);
  const rows = useQuery({
    queryKey: ["shipment", "board", range.from, range.to],
    queryFn: () => apiGet<BoardRow[]>(`/shipment/board?from=${range.from}&to=${range.to}`),
    enabled: !!range.from && !!range.to,
  });
  const label = (name: string) => t(`operations.lists.board.${name}`);
  const accessors: ClientFacetAccessors<BoardRow> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`operations.status.${v}`),
        options: STATUSES.filter((status) => status !== "CANCELLED"),
      },
      assignment: {
        value: assignmentOf,
        label: (v) =>
          label(v === "UNASSIGNED" ? "unassigned" : v === "OWN" ? "own" : "subcontracted"),
        options: ASSIGNMENTS,
      },
      plate: { value: (r) => r.leg.vehicleId, label: (v) => plateOf(rows.data, v) },
      driver: { value: (r) => r.leg.driverId, label: (v) => driverOf(rows.data, v) },
      carrier: { value: (r) => r.leg.carrierAccountId, label: (v) => carrierOf(rows.data, v) },
    },
    text: {
      urlKey: SEARCH_KEY,
      of: (r) =>
        [
          r.shipmentNumber,
          r.leg.origin,
          r.leg.destination,
          r.leg.vehiclePlate,
          r.leg.trailerPlate,
          r.leg.driverName,
          r.leg.carrierName,
          r.leg.carrierPlate,
        ]
          .filter(Boolean)
          .join(" "),
    },
  };
  const facets = useClientFacets(rows.data, rows.data?.length, config, accessors);
  const paging = useClientPaging(facets.rows, `${facets.filterKey}|${range.from}|${range.to}`);

  return (
    <>
      <SectionHeader title={t("operations.tabs.board")}>
        <UrlSearchField
          id="pano-ara"
          urlKey={SEARCH_KEY}
          label={t("operations.lists.search")}
          helperText={label("searchHint")}
        />
        <DateRangeFields idPrefix="pano" range={range} />
      </SectionHeader>
      <FacetFilterBar id="pano-suzgec" config={config} client={facets.state} />
      <QueryState isPending={rows.isPending} error={rows.error} />
      {rows.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.leg.id}
          pagination={paging.pagination}
          empty={listEmpty({
            title: label("empty"),
            description: label("emptyHint"),
            action: canDispatch ? (
              <Button variant="contained" component={RouterLink} to="/operations?yeni=1">
                {t("operations.action.newShipment")}
              </Button>
            ) : undefined,
          })}
          columns={[
            {
              id: "number",
              header: t("operations.field.number"),
              render: (r) => (
                <Link
                  component={RouterLink}
                  to={`/operations/shipments/${r.shipmentId}`}
                  sx={{ whiteSpace: "nowrap" }}
                >
                  {r.shipmentNumber}
                </Link>
              ),
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={STATUS_COLORS[r.status]}
                  label={t(`operations.status.${r.status}`)}
                />
              ),
            },
            {
              id: "route",
              header: t("operations.field.origin"),
              render: (r) => `${r.leg.origin} → ${r.leg.destination}`,
            },
            {
              id: "start",
              header: t("operations.field.start"),
              render: (r) => (
                <Box component="span" sx={{ whiteSpace: "nowrap" }}>
                  {formatDateTime(r.leg.plannedStart)}
                </Box>
              ),
            },
            {
              id: "end",
              header: t("operations.field.end"),
              render: (r) => (
                <Box component="span" sx={{ whiteSpace: "nowrap" }}>
                  {formatDateTime(r.leg.plannedEnd)}
                </Box>
              ),
            },
            {
              id: "vehicle",
              header: t("operations.field.vehicle"),
              render: (r) =>
                r.leg.vehiclePlate ? (
                  `${r.leg.vehiclePlate}${r.leg.trailerPlate ? ` / ${r.leg.trailerPlate}` : ""}`
                ) : r.leg.carrierAccountId ? (
                  [r.leg.carrierPlate, r.leg.carrierTrailerPlate].filter(Boolean).join(" / ") || "—"
                ) : (
                  <Box sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
                    <Chip size="small" color="warning" label={label("unassigned")} />
                    {canDispatch && (
                      <Button
                        size="small"
                        variant="outlined"
                        aria-label={t("operations.lists.board.assignLabel", {
                          number: r.shipmentNumber,
                        })}
                        onClick={() => drawer.open(r.shipmentId, "etaplar")}
                      >
                        {label("assign")}
                      </Button>
                    )}
                  </Box>
                ),
            },
            {
              id: "driver",
              header: t("operations.field.driver"),
              render: (r) =>
                (r.leg.carrierAccountId ? r.leg.carrierDriverName : r.leg.driverName) ?? "—",
            },
            {
              id: "carrier",
              header: t("operations.field.carrier"),
              render: (r) => r.leg.carrierName ?? "—",
            },
          ]}
        />
      )}
      <ShipmentDrawer />
    </>
  );
}

const plateOf = (rows: BoardRow[] | undefined, id: string) =>
  rows?.find((r) => r.leg.vehicleId === id)?.leg.vehiclePlate ?? id;
const driverOf = (rows: BoardRow[] | undefined, id: string) =>
  rows?.find((r) => r.leg.driverId === id)?.leg.driverName ?? id;
const carrierOf = (rows: BoardRow[] | undefined, id: string) =>
  rows?.find((r) => r.leg.carrierAccountId === id)?.leg.carrierName ?? id;
