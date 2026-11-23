import { Button, Chip, Stack, Tooltip, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import {
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  useCan,
  useConfirm,
} from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { SERVICE_TYPES, type ServiceRecord, useServiceList } from "./maintenanceApi";
import { ServiceDialog } from "./ServiceDialog";

const S = "maintenance.service";
const SEARCH_KEY = "ara";

function useServiceFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "type", urlKey: "tur", apiParam: "type", label: t(`${S}.facet.type`) },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: t(`${S}.facet.plate`) },
      { field: "status", urlKey: "durum", apiParam: "status", label: t(`${S}.facet.status`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Garantisi süren parça var mı (listede küçük etiket). */
const underWarranty = (row: ServiceRecord) => row.parts.some((part) => part.underWarranty);

/**
 * Bakım / servis listesi (P7-F4, 7.8): aramalı dinamik süzgeç (tür, plaka, durum) + "Servis ekle"
 * formu + iptal (bağlı masraf ters kayıtla kapanır). Mali alanlar FINANCIAL_VIEW yoksa "—".
 */
export function MaintenancePage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const services = useServiceList(params.get(SEARCH_KEY) ?? "");
  const config = useServiceFilter();
  const confirm = useConfirm({
    title: t(`${S}.reverseTitle`),
    confirm: t(`${S}.reverse`),
    cancel: t("common.cancel"),
  });
  const reverse = useMutation({
    mutationFn: (id: string) => apiRequest("POST", `/fleet/maintenance/services/${id}/reverse`, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: ["fleet"] }),
  });

  const accessors: ClientFacetAccessors<ServiceRecord> = {
    fields: {
      type: {
        value: (r) => r.type,
        label: (v) => t(`${S}.type.${v}`),
        options: SERVICE_TYPES,
      },
      plate: { value: (r) => r.plate },
      status: {
        value: (r) => r.status,
        label: (v) => t(`${S}.status.${v}`),
        options: ["ACTIVE", "REVERSED"],
      },
    },
  };
  const filter = useClientFacets(
    services.data?.content,
    services.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (services.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;

  const askReverse = async (row: ServiceRecord) => {
    const ok = await confirm.ask(
      t(`${S}.reverseBody`, { plate: row.plate, date: formatDate(row.date) }),
    );
    if (ok) reverse.mutate(row.id);
  };

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="servis-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="servis-suzgec" config={config} client={filter.state} />
        {reverse.isError && <ErrorState error={reverse.error} />}
        <FleetBox tone="primary">
          <QueryState isPending={services.isPending} error={services.error} />
          {services.data && (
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
                { id: "date", header: t(`${S}.col.date`), render: (r) => formatDate(r.date) },
                { id: "plate", header: t(`${S}.col.plate`), render: (r) => r.plate },
                {
                  id: "type",
                  header: t(`${S}.col.type`),
                  render: (r) => (
                    <Stack spacing={0.5}>
                      <span>{t(`${S}.type.${r.type}`)}</span>
                      {r.serviceName && (
                        <Typography variant="caption" color="text.secondary" noWrap>
                          {r.serviceName}
                        </Typography>
                      )}
                    </Stack>
                  ),
                },
                {
                  id: "km",
                  header: t(`${S}.col.km`),
                  align: "right",
                  render: (r) => formatAmount(r.odometerKm),
                },
                {
                  id: "nextDue",
                  header: t(`${S}.col.nextDue`),
                  align: "right",
                  render: (r) => (
                    <Tooltip title={r.nextDueKmSuggested ? t(`${S}.nextDueSuggested`) : ""}>
                      <span>
                        {r.nextDueKm != null ? formatAmount(r.nextDueKm) : "—"}
                        {r.nextDueDate ? ` · ${formatDate(r.nextDueDate)}` : ""}
                      </span>
                    </Tooltip>
                  ),
                },
                {
                  id: "parts",
                  header: t(`${S}.col.parts`),
                  render: (r) => (
                    <Stack direction="row" spacing={0.5} sx={{ alignItems: "center" }}>
                      <span>{r.parts.length}</span>
                      {underWarranty(r) && (
                        <Chip size="small" color="info" label={t(`${S}.underWarranty`)} />
                      )}
                    </Stack>
                  ),
                },
                {
                  id: "amount",
                  header: t(`${S}.col.amount`),
                  align: "right",
                  render: (r) => (r.money ? formatMoney(r.money) : "—"),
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
                {
                  id: "actions",
                  header: "",
                  render: (r) =>
                    canEdit && r.status === "ACTIVE" ? (
                      <Button
                        size="small"
                        color="error"
                        aria-label={t(`${S}.reverseFor`, {
                          plate: r.plate,
                          date: formatDate(r.date),
                        })}
                        onClick={() => void askReverse(r)}
                      >
                        {t(`${S}.reverse`)}
                      </Button>
                    ) : null,
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {adding && (
        <ServiceDialog onClose={() => setAdding(false)} onSaved={() => setAdding(false)} />
      )}
      {confirm.dialog}
    </>
  );
}
