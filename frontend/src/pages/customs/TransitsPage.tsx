import { Button, Chip, Link } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  useConfirm,
  FormDialog,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useCan,
  useCurrencies,
} from "../finance/common";
import { useCustomsOptions, useListEmpty } from "./common";
import { Transit } from "./types";

const KINDS = ["T1", "T2", "TIR"];
const DEFAULT_TRANSIT_DAYS = 8;
const SEARCH_KEY = "ara";
/** Durum çipi: açık belgenin süresi geçtiyse "Süresi geçti" ayrı sayılır. */
const STATES = ["OPEN", "OVERDUE", "DISCHARGED", "CANCELLED"];
const stateOf = (r: Transit) => (r.overdue ? "OVERDUE" : r.status);

export function useTransitFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("customs.filter.status"),
    },
    cards: [
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("customs.field.kind") },
      {
        field: "departure",
        urlKey: "cikis",
        apiParam: "departure",
        label: t("customs.field.departure"),
        searchable: true,
      },
      {
        field: "destination",
        urlKey: "varis",
        apiParam: "destination",
        label: t("customs.field.destination"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("customs.filter.deadline"),
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Transit ve TIR (P4b-F6): istemci süzgeci; iptal onay ister. */
export function TransitsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CUSTOMS_EDIT");
  const options = useCustomsOptions();
  const currencies = useCurrencies();
  const [adding, setAdding] = useState(false);
  const [discharging, setDischarging] = useState<Transit | null>(null);
  const transits = useQuery({
    queryKey: ["customs", "transits"],
    queryFn: () => apiGet<Transit[]>("/customs/transits"),
  });
  const refresh = () => {
    setAdding(false);
    setDischarging(null);
    void client.invalidateQueries({ queryKey: ["customs"] });
  };
  const cancel = useMutation({
    mutationFn: (id: string) => apiRequest("POST", `/customs/transits/${id}/cancel`),
    onSuccess: refresh,
  });
  const confirm = useConfirm({
    title: t("customs.confirm.title"),
    confirm: t("customs.confirm.cancelTransit"),
    cancel: t("customs.confirm.cancel"),
  });
  const askCancel = async (row: Transit) => {
    if (await confirm.ask(t("customs.confirm.cancelTransitText", { documentNo: row.documentNo }))) {
      cancel.mutate(row.id);
    }
  };
  const config = useTransitFilter();
  const filter = useClientFacets(transits.data, transits.data?.length, config, {
    fields: {
      status: {
        value: stateOf,
        label: (v) =>
          v === "OVERDUE" ? t("customs.field.overdue") : t(`customs.transitStatus.${v}`),
        options: STATES,
      },
      kind: { value: (r) => r.kind },
      departure: { value: (r) => r.departureOffice },
      destination: { value: (r) => r.destinationOffice },
    },
    date: (r) => r.deadline,
    text: { urlKey: SEARCH_KEY, of: (r) => `${r.documentNo} ${r.shipmentNumber}` },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);
  const addButton = canEdit && (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("customs.action.newTransit")}
    </Button>
  );

  return (
    <>
      <SectionHeader title={t("customs.tabs.transits")}>
        <UrlSearchField
          id="transit-ara"
          urlKey={SEARCH_KEY}
          label={t("customs.filter.searchTransits")}
        />
        {addButton}
      </SectionHeader>
      {confirm.dialog}
      {cancel.isError && <ErrorState error={cancel.error} />}
      <FacetFilterBar id="transit-suzgec" config={config} client={filter.state} />
      <QueryState isPending={transits.isPending} error={transits.error} />
      {transits.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          pagination={paging.pagination}
          empty={empty({
            title: t("customs.empty.transits"),
            description: t("customs.empty.transitsHint"),
            action: addButton,
          })}
          columns={[
            { header: t("customs.field.kind"), render: (r) => r.kind },
            { header: t("customs.field.documentNo"), render: (r) => r.documentNo },
            {
              header: t("customs.field.shipment"),
              render: (r) => (
                <Link component={RouterLink} to={`/operations/shipments/${r.shipmentId}`}>
                  {r.shipmentNumber}
                </Link>
              ),
            },
            {
              header: t("customs.field.route"),
              render: (r) => `${r.departureOffice} → ${r.destinationOffice}`,
            },
            {
              header: t("customs.field.guarantee"),
              align: "right",
              render: (r) => formatMoney(r.guarantee),
            },
            { header: t("customs.field.deadline"), render: (r) => formatDate(r.deadline) },
            {
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={r.overdue ? "error" : r.status === "OPEN" ? "warning" : "default"}
                  label={
                    r.overdue ? t("customs.field.overdue") : t(`customs.transitStatus.${r.status}`)
                  }
                />
              ),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit &&
                r.status === "OPEN" && (
                  <>
                    <Button size="small" onClick={() => setDischarging(r)}>
                      {t("customs.action.discharge")}
                    </Button>
                    <Button size="small" color="error" onClick={() => void askCancel(r)}>
                      {t("customs.action.cancelTransit")}
                    </Button>
                  </>
                ),
            },
          ]}
        />
      )}
      {adding && options.data && currencies.data && (
        <FormDialog
          title={t("customs.action.newTransit")}
          fields={[
            {
              name: "shipmentId",
              label: t("customs.field.shipment"),
              type: "select",
              required: true,
              options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
            },
            {
              name: "kind",
              label: t("customs.field.kind"),
              type: "select",
              required: true,
              defaultValue: "T1",
              options: KINDS.map((value) => ({ value, label: value })),
            },
            { name: "documentNo", label: t("customs.field.documentNo"), required: true },
            { name: "departureOffice", label: t("customs.field.departure"), required: true },
            { name: "destinationOffice", label: t("customs.field.destination"), required: true },
            { name: "amount", label: t("customs.field.guarantee"), type: "amount", required: true },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "EUR",
              options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
            },
            {
              name: "issuedOn",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "deadline",
              label: t("customs.field.deadline"),
              type: "date",
              required: true,
              defaultValue: shiftDays(today(), DEFAULT_TRANSIT_DAYS),
            },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/customs/transits", {
              shipmentId: values.shipmentId,
              kind: values.kind,
              documentNo: values.documentNo,
              departureOffice: values.departureOffice,
              destinationOffice: values.destinationOffice,
              guarantee: { amount: values.amount, currency: values.currency },
              issuedOn: values.issuedOn,
              deadline: values.deadline,
            })
          }
          onSaved={refresh}
        />
      )}
      {discharging && (
        <FormDialog
          title={`${t("customs.action.discharge")} · ${discharging.documentNo}`}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          onClose={() => setDischarging(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/customs/transits/${discharging.id}/discharge`, values)
          }
          onSaved={refresh}
        />
      )}
    </>
  );
}
