import { Button } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatDate,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  companyIdOf,
  useCan,
  useCompanyField,
} from "../finance/common";
import { Page } from "../finance/types";
import { customerName, customerOptions, orNull, useCustomers, useTariffs } from "./common";
import { Contract } from "./types";
import { singleValueParams } from "./listParams";
import { useListEmpty } from "../operations/listTools";

const SEARCH_KEY = "ara";
const STATUSES = ["ACTIVE", "ENDED", "CANCELLED"];
/** Tarifesiz sözleşmenin süzgeç değeri. */
const NO_TARIFF = "-";

function useContractFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`crm.lists.contracts.${name}`);
  return {
    chips: { field: "status", urlKey: "durum", apiParam: "status", label: label("status") },
    cards: [
      { field: "account", urlKey: "musteri", apiParam: "accountId", label: label("customer") },
      { field: "tariff", urlKey: "tarife", apiParam: "tariffId", label: label("tariff") },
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

export function ContractsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CRM_EDIT");
  const customers = useCustomers();
  const tariffs = useTariffs();
  const [adding, setAdding] = useState(false);
  const companyField = useCompanyField(t("crm.field.company"));

  const config = useContractFilter();
  const listEmpty = useListEmpty(config);
  const tariffCode = (id: string | null) => tariffs.data?.find((x) => x.id === id)?.code ?? "—";
  const accessors: ClientFacetAccessors<Contract> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`crm.contractStatus.${v}`),
        options: STATUSES,
      },
      account: { value: (r) => r.accountId, label: (v) => customerName(customers.data, v) },
      tariff: {
        value: (r) => r.tariffId ?? NO_TARIFF,
        label: (v) => (v === NO_TARIFF ? t("crm.lists.contracts.noTariff") : tariffCode(v)),
      },
    },
    date: (r) => r.startDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.number} ${customerName(customers.data, r.accountId)}`,
    },
  };
  // Sunucu yalnız tek `accountId` süzer; 200 üstü listede diğer süzgeçler yüklü kayıtlarda çalışır.
  const list = useHybridList({
    queryKey: ["crm", "contracts"],
    fetchPage: (query) => apiGet<Page<Contract>>(`/crm/contracts?${query}`),
    sort: "startDate,desc",
    config,
    accessors,
    toApiParams: (params) => singleValueParams(params, ["accountId"]),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["crm"] });
  const changeStatus = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) =>
      apiRequest("POST", `/crm/contracts/${id}/status`, { status }),
    onSuccess: refresh,
  });

  return (
    <>
      <SectionHeader title={t("crm.tabs.contracts")}>
        <UrlSearchField
          id="sozlesme-ara"
          urlKey={SEARCH_KEY}
          label={t("crm.lists.contracts.search")}
          helperText={t("crm.lists.contracts.searchHint")}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("crm.action.newContract")}
          </Button>
        )}
      </SectionHeader>
      {changeStatus.isError && <ErrorState error={changeStatus.error} />}
      <FacetFilterBar id="sozlesme-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          empty={listEmpty({
            title: t("crm.lists.contracts.empty"),
            description: t("crm.lists.contracts.emptyHint"),
            action: canEdit ? (
              <Button variant="contained" onClick={() => setAdding(true)}>
                {t("crm.action.newContract")}
              </Button>
            ) : undefined,
          })}
          columns={[
            { header: t("crm.field.number"), render: (r) => r.number },
            {
              header: t("finance.field.account"),
              render: (r) => customerName(customers.data, r.accountId),
            },
            { header: t("crm.field.tariff"), render: (r) => tariffCode(r.tariffId) },
            { header: t("crm.field.startDate"), render: (r) => formatDate(r.startDate) },
            { header: t("crm.field.endDate"), render: (r) => formatDate(r.endDate) },
            {
              header: t("finance.field.status"),
              render: (r) => t(`crm.contractStatus.${r.status}`),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit &&
                r.status === "ACTIVE" && (
                  <>
                    <Button
                      size="small"
                      onClick={() => changeStatus.mutate({ id: r.id, status: "ENDED" })}
                    >
                      {t("crm.action.endContract")}
                    </Button>
                    <Button
                      size="small"
                      color="error"
                      onClick={() => changeStatus.mutate({ id: r.id, status: "CANCELLED" })}
                    >
                      {t("crm.action.cancelContract")}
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
          title={t("crm.action.newContract")}
          fields={[
            ...companyField,
            {
              name: "accountId",
              label: t("finance.field.account"),
              type: "select",
              required: true,
              options: customerOptions(customers.data),
            },
            {
              name: "tariffId",
              label: t("crm.field.tariff"),
              type: "select",
              options: (tariffs.data ?? []).map((x) => ({
                value: x.id,
                label: `${x.code} · ${x.name}`,
              })),
            },
            {
              name: "startDate",
              label: t("crm.field.startDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "endDate",
              label: t("crm.field.endDate"),
              type: "date",
              required: true,
              defaultValue: shiftDays(today(), 365),
            },
            { name: "paymentTermDays", label: t("crm.field.paymentTerm") },
            { name: "fuelSurchargePercent", label: t("crm.field.fuelPercent"), type: "amount" },
            { name: "waitingHourlyFee", label: t("crm.field.waitingFee"), type: "amount" },
            { name: "specialTerms", label: t("crm.field.specialTerms") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/crm/contracts", {
              ...companyIdOf(values),
              accountId: values.accountId,
              tariffId: orNull(values.tariffId),
              startDate: values.startDate,
              endDate: values.endDate,
              paymentTermDays: orNull(values.paymentTermDays),
              fuelSurchargePercent: orNull(values.fuelSurchargePercent),
              waitingHourlyFee: orNull(values.waitingHourlyFee),
              specialTerms: orNull(values.specialTerms),
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
    </>
  );
}
