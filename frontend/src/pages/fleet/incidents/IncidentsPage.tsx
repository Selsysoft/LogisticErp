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
import { DataTable, formatDate, formatMoney, QueryState, useCan } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { type FleetIncident, INCIDENT_TYPES, useIncidentList } from "./incidentApi";
import { IncidentDetailDialog } from "./IncidentDetailDialog";
import { IncidentDialog } from "./IncidentDialog";

const S = "incidents";
const SEARCH_KEY = "ara";
const NO_DRIVER = "__yok__";

function useIncidentFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "type", urlKey: "tur", apiParam: "type", label: t(`${S}.facet.type`) },
      { field: "paid", urlKey: "odeme", apiParam: "paid", label: t(`${S}.facet.paid`) },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: t(`${S}.facet.plate`) },
      { field: "driver", urlKey: "surucu", apiParam: "driverId", label: t(`${S}.facet.driver`) },
      { field: "status", urlKey: "durum", apiParam: "status", label: t(`${S}.facet.status`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Ceza / hasar listesi (P7-F4, 7.20): aramalı dinamik süzgeç (tür, ödeme, plaka, sürücü, durum),
 * kayıt formu ve satırdan açılan işlem penceresi (ödendi, sürücüye yaz, belge, iptal). İndirimli
 * ödeme gününe 3 gün kalan ödenmemiş olaylar uyarı etiketi taşır.
 */
export function IncidentsPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const [openId, setOpenId] = useState<string | null>(null);
  const incidents = useIncidentList(params.get(SEARCH_KEY) ?? "");
  const config = useIncidentFilter();
  const accessors: ClientFacetAccessors<FleetIncident> = {
    fields: {
      type: { value: (r) => r.type, label: (v) => t(`${S}.type.${v}`), options: INCIDENT_TYPES },
      paid: {
        value: (r) => (r.paid ? "PAID" : "UNPAID"),
        label: (v) => t(`${S}.${v === "PAID" ? "paid" : "unpaid"}`),
        options: ["UNPAID", "PAID"],
      },
      plate: { value: (r) => r.plate },
      driver: {
        value: (r) => r.driverId ?? NO_DRIVER,
        label: (v) =>
          v === NO_DRIVER
            ? t(`${S}.noDriver`)
            : (incidents.data?.content.find((r) => r.driverId === v)?.driverName ?? "—"),
      },
      status: {
        value: (r) => r.status,
        label: (v) => t(`${S}.status.${v}`),
        options: ["ACTIVE", "REVERSED"],
      },
    },
  };
  const filter = useClientFacets(
    incidents.data?.content,
    incidents.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (incidents.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;
  const opened = openId ? (incidents.data?.content.find((r) => r.id === openId) ?? null) : null;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="olay-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="olay-suzgec" config={config} client={filter.state} />
        <FleetBox tone="error">
          <QueryState isPending={incidents.isPending} error={incidents.error} />
          {incidents.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              onRowClick={(row) => setOpenId(row.id)}
              selectedKey={openId}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                { id: "date", header: t(`${S}.col.date`), render: (r) => formatDate(r.date) },
                { id: "plate", header: t(`${S}.col.plate`), render: (r) => r.plate },
                { id: "type", header: t(`${S}.col.type`), render: (r) => t(`${S}.type.${r.type}`) },
                { id: "driver", header: t(`${S}.col.driver`), render: (r) => r.driverName ?? "—" },
                {
                  id: "amount",
                  header: t(`${S}.col.amount`),
                  align: "right",
                  render: (r) => (r.money ? formatMoney(r.money) : "—"),
                },
                {
                  id: "discount",
                  header: t(`${S}.col.discount`),
                  render: (r) => (
                    <Stack direction="row" spacing={0.5} sx={{ alignItems: "center" }}>
                      <span>{r.discountDeadline ? formatDate(r.discountDeadline) : "—"}</span>
                      {r.discountDueSoon && (
                        <Chip size="small" color="warning" label={t(`${S}.discountDueSoon`)} />
                      )}
                    </Stack>
                  ),
                },
                {
                  id: "paid",
                  header: t(`${S}.col.paid`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={r.paid ? "success" : "default"}
                      label={r.paid ? t(`${S}.paid`) : t(`${S}.unpaid`)}
                    />
                  ),
                },
                {
                  id: "share",
                  header: t(`${S}.col.share`),
                  align: "right",
                  render: (r) => (r.driverShare ? formatMoney(r.driverShare) : "—"),
                },
                {
                  id: "status",
                  header: t(`${S}.col.status`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={r.status === "ACTIVE" ? "success" : "default"}
                      label={t(`${S}.status.${r.status}`)}
                    />
                  ),
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {adding && (
        <IncidentDialog onClose={() => setAdding(false)} onSaved={() => setAdding(false)} />
      )}
      {opened && <IncidentDetailDialog incident={opened} onClose={() => setOpenId(null)} />}
    </>
  );
}
