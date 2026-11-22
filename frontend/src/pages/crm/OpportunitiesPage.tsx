import { Button, Dialog, DialogActions, DialogContent, DialogTitle } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  useCan,
  useCurrencies,
} from "../finance/common";
import { Page } from "../finance/types";
import { customerName, customerOptions, orNull, useCustomers } from "./common";
import { Activity, Opportunity } from "./types";
import { singleValueParams } from "./listParams";
import { useListEmpty } from "../operations/listTools";

const STAGES = ["LEAD", "QUALIFIED", "QUOTE", "WON", "LOST"];
const SEARCH_KEY = "ara";

function useOpportunityFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`crm.lists.opportunities.${name}`);
  return {
    chips: { field: "stage", urlKey: "asama", apiParam: "stage", label: t("crm.field.stage") },
    cards: [
      { field: "account", urlKey: "musteri", apiParam: "accountId", label: label("customer") },
      { field: "owner", urlKey: "sorumlu", apiParam: "owner", label: label("owner") },
    ],
    dateRange: {
      label: label("dateRange"),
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

/** Backend'deki aşama tablosunun ekrandaki karşılığı. */
const NEXT: Record<string, string[]> = {
  LEAD: ["QUALIFIED", "LOST"],
  QUALIFIED: ["QUOTE", "LOST"],
  QUOTE: ["WON", "LOST", "QUALIFIED"],
};

export function OpportunitiesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CRM_EDIT");
  const customers = useCustomers();
  const currencies = useCurrencies();
  const [adding, setAdding] = useState(false);
  const [moving, setMoving] = useState<Opportunity | null>(null);
  const [viewing, setViewing] = useState<Opportunity | null>(null);

  const config = useOpportunityFilter();
  const listEmpty = useListEmpty(config);
  const accessors: ClientFacetAccessors<Opportunity> = {
    fields: {
      stage: { value: (r) => r.stage, label: (v) => t(`crm.stage.${v}`), options: STAGES },
      account: { value: (r) => r.accountId, label: (v) => customerName(customers.data, v) },
      owner: { value: (r) => r.ownerEmail },
    },
    date: (r) => r.expectedCloseDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.title} ${customerName(customers.data, r.accountId)}`,
    },
  };
  // Sunucu yalnız tek `stage` süzer; 200 üstü listede diğer süzgeçler yüklü kayıtlarda çalışır.
  const list = useHybridList({
    queryKey: ["crm", "opportunities"],
    fetchPage: (query) => apiGet<Page<Opportunity>>(`/crm/opportunities?${query}`),
    sort: "createdAt,desc",
    config,
    accessors,
    toApiParams: (params) => singleValueParams(params, ["stage"]),
  });
  const history = useQuery({
    queryKey: ["crm", "opportunity-history", viewing?.id],
    queryFn: () => apiGet<Activity[]>(`/crm/opportunities/${viewing?.id}/history`),
    enabled: !!viewing,
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["crm"] });

  return (
    <>
      <SectionHeader title={t("crm.tabs.opportunities")}>
        <UrlSearchField
          id="firsat-ara"
          urlKey={SEARCH_KEY}
          label={t("crm.lists.opportunities.search")}
          helperText={t("crm.lists.opportunities.searchHint")}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("crm.action.newOpportunity")}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar id="firsat-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          empty={listEmpty({
            title: t("crm.lists.opportunities.empty"),
            description: t("crm.lists.opportunities.emptyHint"),
            action: canEdit ? (
              <Button variant="contained" onClick={() => setAdding(true)}>
                {t("crm.action.newOpportunity")}
              </Button>
            ) : undefined,
          })}
          columns={[
            { header: t("crm.field.subject"), render: (r) => r.title },
            {
              header: t("finance.field.account"),
              render: (r) => customerName(customers.data, r.accountId),
            },
            { header: t("crm.field.stage"), render: (r) => t(`crm.stage.${r.stage}`) },
            { header: t("crm.field.owner"), render: (r) => r.ownerEmail },
            {
              header: t("crm.field.expectedClose"),
              render: (r) => (r.expectedCloseDate ? formatDate(r.expectedCloseDate) : ""),
            },
            { header: t("crm.field.value"), align: "right", render: (r) => formatMoney(r.money) },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) => (
                <>
                  {canEdit && NEXT[r.stage] && (
                    <Button size="small" onClick={() => setMoving(r)}>
                      {t("crm.action.moveStage")}
                    </Button>
                  )}
                  <Button size="small" onClick={() => setViewing(r)}>
                    {t("crm.action.history")}
                  </Button>
                </>
              ),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {adding && (
        <FormDialog
          title={t("crm.action.newOpportunity")}
          fields={[
            {
              name: "accountId",
              label: t("finance.field.account"),
              type: "select",
              required: true,
              options: customerOptions(customers.data),
            },
            { name: "title", label: t("crm.field.subject"), required: true },
            { name: "amount", label: t("crm.field.value"), type: "amount", required: true },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "TRY",
              options: (currencies.data ?? []).map((c) => ({ value: c.code, label: c.code })),
            },
            { name: "expectedCloseDate", label: t("crm.field.expectedClose"), type: "date" },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/crm/opportunities", {
              accountId: values.accountId,
              title: values.title,
              money: { amount: values.amount, currency: values.currency },
              expectedCloseDate: orNull(values.expectedCloseDate),
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
      {moving && (
        <FormDialog
          title={`${t("crm.action.moveStage")} · ${moving.title}`}
          fields={[
            {
              name: "stage",
              label: t("crm.field.stage"),
              type: "select",
              required: true,
              options: (NEXT[moving.stage] ?? []).map((value) => ({
                value,
                label: t(`crm.stage.${value}`),
              })),
            },
            { name: "note", label: t("crm.field.note") },
          ]}
          onClose={() => setMoving(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/crm/opportunities/${moving.id}/stage`, {
              stage: values.stage,
              note: orNull(values.note),
            })
          }
          onSaved={() => {
            setMoving(null);
            void refresh();
          }}
        />
      )}
      <Dialog open={!!viewing} fullWidth maxWidth="sm" onClose={() => setViewing(null)}>
        <DialogTitle>
          {t("crm.action.history")} · {viewing?.title}
        </DialogTitle>
        <DialogContent>
          <QueryState isPending={history.isPending} error={history.error} />
          {history.data && (
            <DataTable
              rows={history.data}
              rowKey={(row) => row.id}
              columns={[
                {
                  header: t("crm.field.activityType"),
                  render: (r) => t(`crm.activityType.${r.type}`),
                },
                { header: t("crm.field.subject"), render: (r) => r.subject },
                { header: t("audit.actor"), render: (r) => r.createdBy },
              ]}
            />
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setViewing(null)}>{t("crm.action.close")}</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
