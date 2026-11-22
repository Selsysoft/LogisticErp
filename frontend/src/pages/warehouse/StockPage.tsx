import { Button, Chip } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { orNull } from "../crm/common";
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
import {
  canIssue,
  CUSTOMS_COLORS,
  useBins,
  useListEmpty,
  useStockItems,
  useWarehouseOptions,
  useWarehouses,
} from "./common";
import { OpeningStockDialog } from "./OpeningStockDialog";
import { Balance } from "./types";

function ReceiptDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const { t } = useTranslation();
  const items = useStockItems();
  const bins = useBins();
  const warehouses = useWarehouses();
  const options = useWarehouseOptions();
  if (!items.data || !bins.data || !warehouses.data || !options.data) {
    return null;
  }
  const warehouseName = (id: string) => warehouses.data.find((w) => w.id === id)?.name ?? "";
  return (
    <FormDialog
      title={t("warehouse.action.receipt")}
      fields={[
        {
          name: "itemId",
          label: t("warehouse.field.item"),
          type: "select",
          required: true,
          options: items.data.map((item) => ({
            value: item.id,
            label: `${item.accountName} · ${item.sku} · ${item.name}`,
          })),
        },
        {
          name: "binId",
          label: t("warehouse.field.bin"),
          type: "select",
          required: true,
          options: bins.data.map((bin) => ({
            value: bin.id,
            label: `${warehouseName(bin.warehouseId)} · ${bin.code}`,
          })),
        },
        { name: "lotNo", label: t("warehouse.field.lot") },
        { name: "expiryDate", label: t("warehouse.field.expiry"), type: "date" },
        { name: "quantity", label: t("warehouse.field.quantity"), type: "amount", required: true },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "shipmentId",
          label: t("warehouse.field.shipment"),
          type: "select",
          options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
        },
        { name: "reference", label: t("warehouse.field.reference") },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", "/warehouse/receipts", {
          itemId: values.itemId,
          binId: values.binId,
          lotNo: orNull(values.lotNo),
          expiryDate: orNull(values.expiryDate),
          quantity: values.quantity,
          date: values.date,
          shipmentId: orNull(values.shipmentId),
          reference: orNull(values.reference),
        })
      }
      onSaved={onSaved}
    />
  );
}

function IssueDialog({
  balance,
  onClose,
  onSaved,
}: {
  balance: Balance;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const options = useWarehouseOptions();
  if (!options.data) {
    return null;
  }
  return (
    <FormDialog
      title={`${t("warehouse.action.issue")} · ${balance.sku} (${formatAmount(balance.quantity)})`}
      fields={[
        { name: "quantity", label: t("warehouse.field.quantity"), type: "amount", required: true },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "shipmentId",
          label: t("warehouse.field.shipment"),
          type: "select",
          options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
        },
        { name: "reference", label: t("warehouse.field.reference") },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", "/warehouse/issues", {
          balanceId: balance.id,
          quantity: values.quantity,
          date: values.date,
          shipmentId: orNull(values.shipmentId),
          reference: orNull(values.reference),
        })
      }
      onSaved={onSaved}
    />
  );
}

function ReleaseDialog({
  balance,
  onClose,
  onSaved,
}: {
  balance: Balance;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  return (
    <FormDialog
      title={`${t("warehouse.action.release")} · ${balance.sku}`}
      fields={[
        { name: "quantity", label: t("warehouse.field.quantity"), type: "amount", required: true },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        { name: "reference", label: t("warehouse.field.declaration"), required: true },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", "/warehouse/customs-releases", {
          balanceId: balance.id,
          quantity: values.quantity,
          date: values.date,
          reference: values.reference,
        })
      }
      onSaved={onSaved}
    />
  );
}

const SEARCH_KEY = "ara";
const EXPIRES_KEY = "skt";

export function useStockFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "customs",
      urlKey: "gumruk",
      apiParam: "customsStatus",
      label: t("warehouse.field.customs"),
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
        apiParam: "accountId",
        label: t("warehouse.field.owner"),
        searchable: true,
      },
      { field: "item", urlKey: "urun", apiParam: "itemId", label: t("warehouse.field.item") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Sunucunun süzebildiği parametreler (depo, mal sahibi); kalanlar istemcide süzülür. */
const SERVER_PARAMS = ["warehouseId", "accountId"];
function stockApiParams(params: URLSearchParams) {
  const next = new URLSearchParams();
  for (const key of SERVER_PARAMS) params.getAll(key).forEach((v) => next.append(key, v));
  return next;
}

/**
 * Stok (P4b-F6): karma liste (≤200 istemci, üstü sunucu sayfalı) + aramalı dinamik süzgeç;
 * süzgeç ve "bu tarihe kadar bitenler" adreste. Depo yoksa boş durumda "Depo ekle".
 */
export function StockPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("WAREHOUSE_EDIT");
  const warehouses = useWarehouses();
  const config = useStockFilter();
  const [search, setSearch] = useSearchParams();
  const expiresBy = search.get(EXPIRES_KEY) ?? "";
  const [receipt, setReceipt] = useState(false);
  const [importing, setImporting] = useState(false);
  const [issue, setIssue] = useState<Balance | null>(null);
  const [release, setRelease] = useState<Balance | null>(null);
  const baseParams = new URLSearchParams(expiresBy ? { expiresBy } : {});
  const list = useHybridList<Balance>({
    queryKey: ["warehouse", "balances"],
    fetchPage: (query) => apiGet<Page<Balance>>(`/warehouse/balances?${query}`),
    baseParams,
    config,
    toApiParams: stockApiParams,
    accessors: (rows) => ({
      fields: {
        customs: {
          value: (r) => r.customsStatus,
          label: (v) => t(`warehouse.customs.${v}`),
        },
        warehouse: {
          value: (r) => r.warehouseId,
          label: (v) => warehouses.data?.find((w) => w.id === v)?.name ?? v,
        },
        owner: {
          value: (r) => r.accountId,
          label: (v) => rows?.find((r) => r.accountId === v)?.accountName ?? v,
        },
        item: {
          value: (r) => r.itemId,
          label: (v) => {
            const row = rows?.find((r) => r.itemId === v);
            return row ? `${row.sku} · ${row.itemName}` : v;
          },
        },
      },
      text: {
        urlKey: SEARCH_KEY,
        of: (r) => `${r.sku} ${r.itemName} ${r.lotNo} ${r.accountName} ${r.binCode}`,
      },
    }),
  });
  const empty = useListEmpty(config, [EXPIRES_KEY]);
  const refresh = () => {
    setReceipt(false);
    setIssue(null);
    setRelease(null);
    void client.invalidateQueries({ queryKey: ["warehouse"] });
  };
  const noWarehouse = warehouses.data?.length === 0;

  return (
    <>
      <SectionHeader title={t("warehouse.tabs.stock")}>
        <UrlSearchField id="stok-ara" urlKey={SEARCH_KEY} label={t("warehouse.filter.search")} />
        <DateField
          id="stok-skt"
          size="small"
          label={t("warehouse.field.expiresBy")}
          value={expiresBy}
          onChange={(value) =>
            setSearch(
              (previous) => {
                const next = new URLSearchParams(previous);
                if (value) next.set(EXPIRES_KEY, value);
                else next.delete(EXPIRES_KEY);
                return next;
              },
              { replace: true },
            )
          }
        />
        {canEdit && !noWarehouse && (
          <Button variant="outlined" onClick={() => setImporting(true)}>
            {t("warehouse.opening.open")}
          </Button>
        )}
        {canEdit && !noWarehouse && (
          <Button variant="contained" onClick={() => setReceipt(true)}>
            {t("warehouse.action.receipt")}
          </Button>
        )}
      </SectionHeader>
      {importing && (
        <OpeningStockDialog
          onClose={() => setImporting(false)}
          onImported={() => void client.invalidateQueries({ queryKey: ["warehouse"] })}
        />
      )}
      <FacetFilterBar id="stok-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          empty={
            noWarehouse
              ? {
                  title: t("warehouse.empty.noWarehouse"),
                  description: t("warehouse.empty.noWarehouseHint"),
                  action: canEdit && (
                    <Button
                      variant="contained"
                      component={RouterLink}
                      to="/warehouse/definitions?ekle=depo"
                    >
                      {t("warehouse.action.newWarehouse")}
                    </Button>
                  ),
                }
              : empty({
                  title: t("warehouse.empty.stock"),
                  description: t("warehouse.empty.stockHint"),
                  action: canEdit && (
                    <Button variant="contained" onClick={() => setReceipt(true)}>
                      {t("warehouse.action.receipt")}
                    </Button>
                  ),
                })
          }
          columns={[
            { header: t("warehouse.field.owner"), render: (r) => r.accountName },
            { header: t("warehouse.field.sku"), render: (r) => `${r.sku} · ${r.itemName}` },
            {
              header: t("warehouse.field.bin"),
              render: (r) => `${r.warehouseName} · ${r.binCode}`,
            },
            { header: t("warehouse.field.lot"), render: (r) => r.lotNo },
            {
              header: t("warehouse.field.expiry"),
              render: (r) => (r.expiryDate ? formatDate(r.expiryDate) : ""),
            },
            {
              header: t("warehouse.field.customs"),
              render: (r) =>
                r.customsStatus !== "NONE" && (
                  <Chip
                    size="small"
                    color={CUSTOMS_COLORS[r.customsStatus]}
                    label={t(`warehouse.customs.${r.customsStatus}`)}
                  />
                ),
            },
            {
              header: t("warehouse.field.quantity"),
              align: "right",
              render: (r) => `${formatAmount(r.quantity)} ${r.unit}`,
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit &&
                (canIssue(r.customsStatus) ? (
                  <Button size="small" onClick={() => setIssue(r)}>
                    {t("warehouse.action.issue")}
                  </Button>
                ) : (
                  <Button size="small" onClick={() => setRelease(r)}>
                    {t("warehouse.action.release")}
                  </Button>
                )),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {receipt && <ReceiptDialog onClose={() => setReceipt(false)} onSaved={refresh} />}
      {issue && <IssueDialog balance={issue} onClose={() => setIssue(null)} onSaved={refresh} />}
      {release && (
        <ReleaseDialog balance={release} onClose={() => setRelease(null)} onSaved={refresh} />
      )}
    </>
  );
}
