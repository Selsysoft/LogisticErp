import { Button } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatDate,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useCan,
} from "../finance/common";
import { permitState, useCustomsOptions, useListEmpty } from "./common";
import { Permit } from "./types";

const KINDS = ["BILATERAL", "MULTILATERAL", "TRANSIT"];
const STATES = ["AVAILABLE", "EXHAUSTED", "EXPIRED"];
const DEFAULT_PERMIT_DAYS = 365;
const SEARCH_KEY = "ara";

export function usePermitFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "state",
      urlKey: "durum",
      apiParam: "state",
      label: t("customs.filter.permitState"),
    },
    cards: [
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("customs.field.kind") },
      {
        field: "country",
        urlKey: "ulke",
        apiParam: "country",
        label: t("customs.field.country"),
        searchable: true,
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** İzin belgeleri (P4b-F6): istemci süzgeci (kullanılabilirlik, tür, ülke, arama). */
export function PermitsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CUSTOMS_EDIT");
  const options = useCustomsOptions();
  const [adding, setAdding] = useState(false);
  const [using, setUsing] = useState<Permit | null>(null);
  const permits = useQuery({
    queryKey: ["customs", "permits"],
    queryFn: () => apiGet<Permit[]>("/customs/permits"),
  });
  const refresh = () => {
    setAdding(false);
    setUsing(null);
    void client.invalidateQueries({ queryKey: ["customs"] });
  };
  const config = usePermitFilter();
  const on = today();
  const filter = useClientFacets(permits.data, permits.data?.length, config, {
    fields: {
      state: {
        value: (r) => permitState(r, on),
        label: (v) => t(`customs.permitState.${v}`),
        options: STATES,
      },
      kind: { value: (r) => r.kind, label: (v) => t(`customs.permitKind.${v}`) },
      country: { value: (r) => r.country },
    },
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.number} ${r.country} ${r.usages.map((u) => u.shipmentNumber).join(" ")}`,
    },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);
  const addButton = canEdit && (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("customs.action.newPermit")}
    </Button>
  );

  return (
    <>
      <SectionHeader title={t("customs.tabs.permits")}>
        <UrlSearchField
          id="izin-ara"
          urlKey={SEARCH_KEY}
          label={t("customs.filter.searchPermits")}
        />
        {addButton}
      </SectionHeader>
      <FacetFilterBar id="izin-suzgec" config={config} client={filter.state} />
      <QueryState isPending={permits.isPending} error={permits.error} />
      {permits.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          pagination={paging.pagination}
          empty={empty({
            title: t("customs.empty.permits"),
            description: t("customs.empty.permitsHint"),
            action: addButton,
          })}
          columns={[
            { header: t("finance.field.number"), render: (r) => r.number },
            { header: t("customs.field.kind"), render: (r) => t(`customs.permitKind.${r.kind}`) },
            { header: t("customs.field.country"), render: (r) => r.country },
            {
              header: t("customs.field.validity"),
              render: (r) => `${formatDate(r.validFrom)} – ${formatDate(r.validTo)}`,
            },
            {
              header: t("customs.field.quota"),
              align: "right",
              render: (r) => `${r.used} / ${r.quota}`,
            },
            {
              header: t("customs.field.usedBy"),
              render: (r) => r.usages.map((usage) => usage.shipmentNumber).join(", "),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit &&
                r.used < r.quota && (
                  <Button size="small" onClick={() => setUsing(r)}>
                    {t("customs.action.usePermit")}
                  </Button>
                ),
            },
          ]}
        />
      )}
      {adding && (
        <FormDialog
          title={t("customs.action.newPermit")}
          fields={[
            { name: "number", label: t("finance.field.number"), required: true },
            {
              name: "kind",
              label: t("customs.field.kind"),
              type: "select",
              required: true,
              defaultValue: "BILATERAL",
              options: KINDS.map((value) => ({
                value,
                label: t(`customs.permitKind.${value}`),
              })),
            },
            { name: "country", label: t("customs.field.country"), required: true },
            {
              name: "validFrom",
              label: t("finance.field.from"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "validTo",
              label: t("finance.field.to"),
              type: "date",
              required: true,
              defaultValue: shiftDays(today(), DEFAULT_PERMIT_DAYS),
            },
            { name: "quota", label: t("customs.field.quota"), required: true, defaultValue: "1" },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/customs/permits", { ...values, quota: Number(values.quota) })
          }
          onSaved={refresh}
        />
      )}
      {using && options.data && (
        <FormDialog
          title={`${t("customs.action.usePermit")} · ${using.number}`}
          fields={[
            {
              name: "shipmentId",
              label: t("customs.field.shipment"),
              type: "select",
              required: true,
              options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
            },
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          onClose={() => setUsing(null)}
          onSubmit={(values) => apiRequest("POST", `/customs/permits/${using.id}/usages`, values)}
          onSaved={refresh}
        />
      )}
    </>
  );
}
