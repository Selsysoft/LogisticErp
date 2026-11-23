import { Button, Chip, Stack } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { PageHeader } from "../../../components/PageHeader";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { DataTable, QueryState, useCan } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { BreakdownDialog } from "./BreakdownDialog";
import { BREAKDOWN_TYPES, type Breakdown, useBreakdownList } from "./maintenanceApi";
import { formatDowntime } from "./maintenanceRules";

const S = "maintenance.breakdowns";
const SEARCH_KEY = "ara";

function useBreakdownFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "state", urlKey: "durum", apiParam: "open", label: t(`${S}.facet.state`) },
      { field: "type", urlKey: "tur", apiParam: "type", label: t(`${S}.facet.type`) },
      { field: "place", urlKey: "yer", apiParam: "locationKind", label: t(`${S}.facet.place`) },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: t(`${S}.facet.plate`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

const stamp = (instant: string | null) =>
  instant
    ? new Date(instant).toLocaleString("tr-TR", { dateStyle: "short", timeStyle: "short" })
    : "—";

/**
 * Arıza / duruş listesi (P7-F4, 7.14): aramalı dinamik süzgeç (durum, tür, yer, plaka), kayıt ve
 * düzenleme formu. Süren duruş (servisten çıkış yok) uyarı etiketiyle gösterilir.
 */
export function BreakdownsPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [editing, setEditing] = useState<Breakdown | "new" | null>(null);
  const rows = useBreakdownList(params.get(SEARCH_KEY) ?? "");
  const config = useBreakdownFilter();
  const accessors: ClientFacetAccessors<Breakdown> = {
    fields: {
      state: {
        value: (r) => (r.open ? "OPEN" : "CLOSED"),
        label: (v) => t(`${S}.state.${v}`),
        options: ["OPEN", "CLOSED"],
      },
      type: { value: (r) => r.type, label: (v) => t(`${S}.type.${v}`), options: BREAKDOWN_TYPES },
      place: {
        value: (r) => r.locationKind,
        label: (v) => t(`${S}.locationKind.${v}`),
        options: ["ON_ROAD", "AT_FACILITY"],
      },
      plate: { value: (r) => r.plate },
    },
  };
  const filter = useClientFacets(rows.data?.content, rows.data?.totalElements, config, accessors);
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (rows.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setEditing("new")}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;
  const downtime = (minutes: number) => {
    const d = formatDowntime(minutes);
    return d.days > 0
      ? t(`${S}.downtimeDays`, { days: d.days, hours: d.hours })
      : t(`${S}.downtimeHours`, { hours: d.hours, minutes: d.minutes });
  };

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="ariza-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="ariza-suzgec" config={config} client={filter.state} />
        <FleetBox tone="warning">
          <QueryState isPending={rows.isPending} error={rows.error} />
          {rows.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                {
                  id: "occurredAt",
                  header: t(`${S}.col.occurredAt`),
                  render: (r) => stamp(r.occurredAt),
                },
                { id: "plate", header: t(`${S}.col.plate`), render: (r) => r.plate },
                { id: "type", header: t(`${S}.col.type`), render: (r) => t(`${S}.type.${r.type}`) },
                {
                  id: "place",
                  header: t(`${S}.col.place`),
                  render: (r) =>
                    [t(`${S}.locationKind.${r.locationKind}`), r.location]
                      .filter(Boolean)
                      .join(" · "),
                },
                {
                  id: "serviceIn",
                  header: t(`${S}.col.serviceIn`),
                  render: (r) => stamp(r.serviceInAt),
                },
                {
                  id: "serviceOut",
                  header: t(`${S}.col.serviceOut`),
                  render: (r) => stamp(r.serviceOutAt),
                },
                {
                  id: "downtime",
                  header: t(`${S}.col.downtime`),
                  render: (r) => (
                    <Stack direction="row" spacing={0.5} sx={{ alignItems: "center" }}>
                      <span>{downtime(r.downtimeMinutes)}</span>
                      {r.open && <Chip size="small" color="warning" label={t(`${S}.state.OPEN`)} />}
                    </Stack>
                  ),
                },
                {
                  id: "shipment",
                  header: t(`${S}.col.shipment`),
                  render: (r) => r.shipmentNumber ?? "—",
                },
                {
                  id: "actions",
                  header: "",
                  render: (r) =>
                    canEdit ? (
                      <Button
                        size="small"
                        aria-label={t(`${S}.editFor`, {
                          plate: r.plate,
                          date: stamp(r.occurredAt),
                        })}
                        onClick={() => setEditing(r)}
                      >
                        {t(`${S}.editShort`)}
                      </Button>
                    ) : null,
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {editing && (
        <BreakdownDialog
          breakdown={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={() => setEditing(null)}
        />
      )}
    </>
  );
}
