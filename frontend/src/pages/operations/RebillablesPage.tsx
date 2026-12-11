import { Button, Chip, Link, MenuItem, TextField, Typography } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { useCanEditShares } from "../../components/costs/costsApi";
import { ShareInvoiceDialog } from "../../components/costs/ShareInvoiceDialog";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { Facet } from "../../components/filters/FacetFilterCard";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
} from "../finance/common";
import { Page } from "../finance/types";
import { rebillSummaryText, useRebillSummary } from "./rebill";
import { useListEmpty } from "./listTools";
import { RebillCost } from "./types";

const PAGE_KEY = "sayfa";
const SIZE_KEY = "boyut";
const SORT_KEY = "sirala";
const SEARCH_KEY = "ara";
/** Sunucunun izin verdiği sıralamalar; varsayılan en eski ödeme önce. */
export const REBILL_SORTS = [
  "paidOn,asc",
  "pendingDays,desc",
  "amount,desc",
  "account,asc",
  "shipment,asc",
] as const;

export function useRebillFilters(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "account",
        urlKey: "musteri",
        apiParam: "accountId",
        label: t("operations.rebill.field.account"),
        searchable: true,
      },
      {
        field: "vehicle",
        urlKey: "plaka",
        apiParam: "vehicleId",
        label: t("operations.rebill.field.plate"),
        searchable: true,
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchId",
        label: t("operations.rebill.field.branch"),
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
    resetKeys: [PAGE_KEY],
  };
}

/** Liste ucu parametreleri: süzgeç + sayfa + sıralama (adresteki geçersiz sıralama varsayılana döner). */
export function rebillListParams(search: URLSearchParams, config: FacetFilterConfig) {
  const params = filterApiParams(search, config);
  const sort = search.get(SORT_KEY);
  params.set("page", String(Math.max(0, Number(search.get(PAGE_KEY) ?? 0) || 0)));
  params.set("size", String(Number(search.get(SIZE_KEY) ?? 20) || 20));
  params.set(
    "sort",
    REBILL_SORTS.includes(sort as (typeof REBILL_SORTS)[number])
      ? (sort as string)
      : REBILL_SORTS[0],
  );
  return params;
}

const fetchFacets = (params: URLSearchParams) =>
  apiGet<Facet[]>(`/shipment/rebill-costs/facets?${params}`);

/** Bekleyen gün rengi: 30+ gün kırmızı, 7+ gün turuncu. */
export function pendingColor(days: number): "error" | "warning" | "default" {
  return days >= 30 ? "error" : days >= 7 ? "warning" : "default";
}

/**
 * Müşteriden tahsil edilecekler (P4-UI2b, 1.40): faturalanmamış "müşteriye yansıtılacak" sefer
 * giderleri ve sefere bağlanmamış araç masrafları. Süzgeç (müşteri, plaka, iş yeri) ve arama adreste;
 * bekleyen gün belirgin. Teslim edilmiş seferin gideri navlun faturasına ek kalem olarak eklenir.
 */
export function RebillablesPage() {
  const { t } = useTranslation();
  const config = useRebillFilters();
  const [search, setSearch] = useSearchParams();
  const params = rebillListParams(search, config);
  const page = Number(params.get("page"));
  const size = Number(params.get("size"));
  const rows = useQuery({
    queryKey: ["shipment", "rebill", "list", params.toString()],
    queryFn: () => apiGet<Page<RebillCost>>(`/shipment/rebill-costs?${params}`),
    placeholderData: keepPreviousData,
  });
  const summary = useRebillSummary({});
  const canEditShares = useCanEditShares();
  const [issuing, setIssuing] = useState<RebillCost | null>(null);
  const listEmpty = useListEmpty(config);
  const setParam = (key: string, value: string | null) =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      if (value === null) next.delete(key);
      else next.set(key, value);
      return next;
    });
  const kindLabel = (row: RebillCost) =>
    row.source === "VEHICLE_EXPENSE"
      ? t(`fleet.expenseKind.${row.kind}`, { defaultValue: row.kind })
      : t(`operations.costKind.${row.kind}`, { defaultValue: row.kind });
  const stateLabel = (row: RebillCost) =>
    !row.shipmentId
      ? t("operations.rebill.state.unlinked")
      : row.invoiceable
        ? t("operations.rebill.state.invoiceable")
        : row.shipmentStatus === "DELIVERED"
          ? t("operations.rebill.state.mismatch")
          : t("operations.rebill.state.waiting");

  return (
    <>
      <SectionHeader title={t("operations.rebill.title")}>
        <UrlSearchField
          id="tahsil-ara"
          urlKey={SEARCH_KEY}
          label={t("operations.lists.search")}
          helperText={t("operations.rebill.search")}
        />
        <TextField
          id="tahsil-sirala"
          select
          size="small"
          label={t("operations.rebill.sort")}
          value={params.get("sort")}
          onChange={(event) =>
            setSearch((previous) => {
              const next = new URLSearchParams(previous);
              next.set(SORT_KEY, event.target.value);
              next.delete(PAGE_KEY);
              return next;
            })
          }
          sx={{ minWidth: 200 }}
        >
          {REBILL_SORTS.map((sort) => (
            <MenuItem key={sort} value={sort}>
              {t(`operations.rebill.sortBy.${sort.split(",")[0]}`)}
            </MenuItem>
          ))}
        </TextField>
      </SectionHeader>
      {summary.data && summary.data.count > 0 && (
        <Typography variant="body2" sx={{ mb: 1 }} data-testid="tahsil-ozet">
          {t("operations.rebill.totalPending", { summary: rebillSummaryText(t, summary.data) })}
        </Typography>
      )}
      <FacetFilterBar
        id="tahsil-suzgec"
        config={config}
        queryKey={["shipment", "rebill"]}
        fetchFacets={fetchFacets}
      />
      <QueryState isPending={rows.isPending} error={rows.error ?? summary.error} />
      {rows.data && (
        <DataTable
          rows={rows.data.content}
          rowKey={(row) => `${row.source}-${row.id}`}
          empty={listEmpty({
            title: t("operations.lists.rebill.empty"),
            description: t("operations.lists.rebill.emptyHint"),
          })}
          pagination={{
            count: rows.data.totalElements,
            page,
            size,
            onPage: (next) => setParam(PAGE_KEY, next > 0 ? String(next) : null),
            onSize: (next) => setParam(SIZE_KEY, String(next)),
          }}
          columns={[
            {
              id: "pendingDays",
              header: t("operations.rebill.field.pendingDays"),
              align: "right",
              render: (r) => (
                <Chip
                  size="small"
                  color={pendingColor(r.pendingDays)}
                  label={t("operations.rebill.days", { count: r.pendingDays })}
                />
              ),
            },
            {
              id: "paidOn",
              header: t("operations.rebill.field.paidOn"),
              render: (r) => (r.paidOn ? formatDate(r.paidOn) : "—"),
            },
            {
              id: "account",
              header: t("operations.rebill.field.account"),
              render: (r) => r.accountName ?? "—",
            },
            {
              id: "shipment",
              header: t("operations.rebill.field.shipment"),
              render: (r) =>
                r.shipmentId ? (
                  <Link component={RouterLink} to={`/operations/shipments/${r.shipmentId}`}>
                    {r.shipmentNumber}
                  </Link>
                ) : (
                  "—"
                ),
            },
            {
              id: "plate",
              header: t("operations.rebill.field.plate"),
              render: (r) => r.plate ?? "—",
            },
            { id: "kind", header: t("operations.field.costKind"), render: kindLabel },
            {
              id: "description",
              header: t("finance.field.description"),
              render: (r) => r.description || "—",
            },
            {
              id: "money",
              header: t("finance.field.amount"),
              align: "right",
              render: (r) => formatMoney(r.money),
            },
            {
              id: "tlAmount",
              header: t("operations.field.tlAmount"),
              align: "right",
              render: (r) => (r.tlAmount == null ? "—" : formatAmount(r.tlAmount)),
            },
            {
              id: "state",
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  variant="outlined"
                  color={r.invoiceable ? "success" : "default"}
                  label={stateLabel(r)}
                />
              ),
            },
            {
              id: "actions",
              header: "",
              render: (r) =>
                canEditShares && r.invoiceMode === "REFLECTION_INVOICE" && r.shareId ? (
                  <Button
                    size="small"
                    variant="outlined"
                    aria-label={t("costs.shareInvoice.issue.action", {
                      name: r.description ?? r.accountName ?? "",
                    })}
                    onClick={() => setIssuing(r)}
                  >
                    {t("costs.shareInvoice.issue.title")}
                  </Button>
                ) : null,
            },
          ]}
        />
      )}
      {issuing?.shareId && (
        <ShareInvoiceDialog
          shareId={issuing.shareId}
          mode="issue"
          summary={`${issuing.accountName ?? ""} · ${formatMoney(issuing.money)}`}
          onClose={() => setIssuing(null)}
        />
      )}
    </>
  );
}
