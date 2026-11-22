import { Button } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  today,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { useListEmpty, useWarehouses } from "./common";
import { Movement } from "./types";

const SEARCH_KEY = "ara";
const MOVEMENT_TYPES = ["RECEIPT", "ISSUE", "ADJUSTMENT", "CUSTOMS_RELEASE", "REVERSAL"];

export function useMovementFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "type",
      urlKey: "tur",
      apiParam: "type",
      label: t("warehouse.field.movementType"),
    },
    cards: [
      {
        field: "warehouse",
        urlKey: "depo",
        apiParam: "warehouseId",
        label: t("warehouse.field.warehouse"),
      },
      {
        field: "owner",
        urlKey: "sahip",
        apiParam: "owner",
        label: t("warehouse.field.owner"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("warehouse.filter.date"),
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

/** Hareket ucunun süzebildiği tek parametre depo kimliğidir; kalanlar istemcide süzülür. */
function movementApiParams(params: URLSearchParams) {
  const next = new URLSearchParams();
  params.getAll("warehouseId").forEach((v) => next.append("warehouseId", v));
  return next;
}

/**
 * Stok hareketleri (P4b-F6): karma liste + süzgeç (hareket türü, depo, mal sahibi, tarih, arama).
 * Ters kayıt tarih soran diyalogla onaylanır.
 */
export function MovementsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("WAREHOUSE_EDIT");
  const warehouses = useWarehouses();
  const config = useMovementFilter();
  const [reversing, setReversing] = useState<Movement | null>(null);
  // Hareket yanıtında depo kimliği yok; depo adı tanımlardan kimliğe çevrilir (sunucu süzgeci için).
  const warehouseIdOf = (name: string) => warehouses.data?.find((w) => w.name === name)?.id ?? name;
  const list = useHybridList<Movement>({
    queryKey: ["warehouse", "movements"],
    fetchPage: (query) => apiGet<Page<Movement>>(`/warehouse/movements?${query}`),
    sort: "movedOn,desc&sort=createdAt,desc",
    config,
    toApiParams: movementApiParams,
    accessors: {
      fields: {
        type: {
          value: (r) => r.type,
          label: (v) => t(`warehouse.movementType.${v}`),
          options: MOVEMENT_TYPES,
        },
        warehouse: {
          value: (r) => warehouseIdOf(r.warehouseName),
          label: (v) => warehouses.data?.find((w) => w.id === v)?.name ?? v,
        },
        owner: { value: (r) => r.accountName },
      },
      date: (r) => r.movedOn,
      text: {
        urlKey: SEARCH_KEY,
        of: (r) => `${r.sku} ${r.itemName} ${r.lotNo} ${r.reference ?? ""} ${r.binCode}`,
      },
    },
  });
  const empty = useListEmpty(config);

  return (
    <>
      <SectionHeader title={t("warehouse.tabs.movements")}>
        <UrlSearchField id="hareket-ara" urlKey={SEARCH_KEY} label={t("warehouse.filter.search")} />
      </SectionHeader>
      <FacetFilterBar id="hareket-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          empty={empty({
            title: t("warehouse.empty.movements"),
            description: t("warehouse.empty.movementsHint"),
            action: (
              <Button variant="contained" component={RouterLink} to="/warehouse">
                {t("warehouse.empty.goToStock")}
              </Button>
            ),
          })}
          columns={[
            { header: t("finance.field.date"), render: (r) => formatDate(r.movedOn) },
            {
              header: t("warehouse.field.movementType"),
              render: (r) => t(`warehouse.movementType.${r.type}`),
            },
            { header: t("warehouse.field.owner"), render: (r) => r.accountName },
            { header: t("warehouse.field.sku"), render: (r) => `${r.sku} · ${r.itemName}` },
            {
              header: t("warehouse.field.bin"),
              render: (r) => `${r.warehouseName} · ${r.binCode}`,
            },
            { header: t("warehouse.field.lot"), render: (r) => r.lotNo },
            {
              header: t("warehouse.field.quantity"),
              align: "right",
              render: (r) => formatAmount(r.quantity),
            },
            { header: t("warehouse.field.reference"), render: (r) => r.reference },
            { header: t("operations.field.createdBy"), render: (r) => r.createdBy },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit &&
                r.reversible && (
                  <Button size="small" color="error" onClick={() => setReversing(r)}>
                    {t("warehouse.action.reverse")}
                  </Button>
                ),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {reversing && (
        <FormDialog
          title={`${t("warehouse.action.reverse")} · ${reversing.sku}`}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          onClose={() => setReversing(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/warehouse/movements/${reversing.id}/reverse`, {
              date: values.date,
            })
          }
          onSaved={() => {
            setReversing(null);
            void client.invalidateQueries({ queryKey: ["warehouse"] });
          }}
        />
      )}
    </>
  );
}
