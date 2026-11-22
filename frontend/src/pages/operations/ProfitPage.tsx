import { Box, Chip, Link, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import {
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  formatAmount,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
} from "../finance/common";
import { STATUSES } from "./common";
import { DateRangeFields, useListEmpty, useUrlDateRange } from "./listTools";
import { Profit } from "./types";

const DEFAULT_RANGE_DAYS = 30;
const SEARCH_KEY = "ara";
const RESULTS = ["LOSS", "GAIN", "UNPRICED"] as const;

/** Sefer sonucu: geliri (kuru) belli değilse "belirsiz", marj < 0 ise zarar. */
export function profitResultOf(row: Profit): (typeof RESULTS)[number] {
  if (row.marginTl === null) return "UNPRICED";
  return row.marginTl < 0 ? "LOSS" : "GAIN";
}

/** Süzülmüş satırların alt toplamı (geliri belirsiz seferler gelir ve kâra katılmaz). */
export function profitTotals(rows: readonly Profit[]) {
  let revenue = 0;
  let cost = 0;
  let margin = 0;
  let unpriced = 0;
  for (const row of rows) {
    cost += Number(row.costTl);
    if (row.revenueTl === null || row.marginTl === null) {
      unpriced += 1;
    } else {
      revenue += Number(row.revenueTl);
      margin += Number(row.marginTl);
    }
  }
  return { revenue, cost, margin, unpriced };
}

function useProfitFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`operations.lists.profit.${name}`);
  return {
    chips: { field: "result", urlKey: "sonuc", apiParam: "result", label: label("result") },
    cards: [
      { field: "customer", urlKey: "musteri", apiParam: "customer", label: label("customer") },
      { field: "status", urlKey: "durum", apiParam: "status", label: label("status") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Sefer kârlılığı (P4b-F1): tarih aralığı, arama ve süzgeç (sonuç: zarar/kâr/belirsiz, müşteri,
 * durum) adreste; uç tam dizi döndürür, süzgeç ve sayfalama istemcidedir. Alt toplam süzgecin
 * tamamına aittir (yalnız görünen sayfa değil).
 */
export function ProfitPage() {
  const { t } = useTranslation();
  const range = useUrlDateRange("baslangic", "bitis", {
    from: shiftDays(today(), -DEFAULT_RANGE_DAYS),
    to: shiftDays(today(), DEFAULT_RANGE_DAYS),
  });
  const config = useProfitFilter();
  const listEmpty = useListEmpty(config);
  const rows = useQuery({
    queryKey: ["shipment", "profit-report", range.from, range.to],
    queryFn: () => apiGet<Profit[]>(`/shipment/reports/profit?from=${range.from}&to=${range.to}`),
    enabled: !!range.from && !!range.to,
  });
  const label = (name: string) => t(`operations.lists.profit.${name}`);
  const accessors: ClientFacetAccessors<Profit> = {
    fields: {
      result: {
        value: profitResultOf,
        label: (v) => label(v === "LOSS" ? "loss" : v === "GAIN" ? "gain" : "unpriced"),
        options: RESULTS,
      },
      customer: { value: (r) => r.accountName },
      status: {
        value: (r) => r.status,
        label: (v) => t(`operations.status.${v}`),
        options: STATUSES,
      },
    },
    text: { urlKey: SEARCH_KEY, of: (r) => `${r.number} ${r.accountName}` },
  };
  const facets = useClientFacets(rows.data, rows.data?.length, config, accessors);
  const paging = useClientPaging(facets.rows, `${facets.filterKey}|${range.from}|${range.to}`);
  const totals = profitTotals(facets.rows);
  const amount = (value: number | null) => (value === null ? "—" : formatAmount(value));

  return (
    <>
      <SectionHeader title={t("operations.tabs.profit")}>
        <UrlSearchField
          id="karlilik-ara"
          urlKey={SEARCH_KEY}
          label={t("operations.lists.search")}
          helperText={label("searchHint")}
        />
        <DateRangeFields idPrefix="karlilik" range={range} />
      </SectionHeader>
      <FacetFilterBar id="karlilik-suzgec" config={config} client={facets.state} />
      <QueryState isPending={rows.isPending} error={rows.error} />
      {rows.data && facets.rows.length > 0 && (
        <Box
          role="group"
          aria-label={label("totals")}
          sx={{ display: "flex", flexWrap: "wrap", gap: 2, alignItems: "baseline", mb: 1 }}
        >
          <Typography component="span" variant="body2" sx={{ fontWeight: 600 }}>
            {label("totals")}
          </Typography>
          <Typography component="span" variant="body2">
            {t("operations.lists.profit.totalsLine", {
              revenue: formatAmount(totals.revenue),
              cost: formatAmount(totals.cost),
              margin: formatAmount(totals.margin),
            })}
          </Typography>
          {totals.unpriced > 0 && (
            <Typography component="span" variant="caption" color="text.secondary">
              {t("operations.lists.profit.unpricedCount", { count: totals.unpriced })}
            </Typography>
          )}
        </Box>
      )}
      {rows.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.shipmentId}
          pagination={paging.pagination}
          empty={listEmpty({ title: label("empty"), description: label("emptyHint") })}
          columns={[
            {
              id: "number",
              header: t("operations.field.number"),
              render: (r) => (
                <Link
                  component={RouterLink}
                  to={`/operations/shipments/${r.shipmentId}`}
                  sx={{ whiteSpace: "nowrap" }}
                >
                  {r.number}
                </Link>
              ),
            },
            {
              id: "customer",
              header: t("operations.field.customer"),
              render: (r) => r.accountName,
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => (
                <>
                  {t(`operations.status.${r.status}`)}
                  {r.cancellationLoss && (
                    <Chip
                      size="small"
                      color="error"
                      variant="outlined"
                      sx={{ ml: 1 }}
                      label={label("cancellationLoss")}
                    />
                  )}
                </>
              ),
            },
            {
              id: "revenue",
              header: t("operations.field.revenue"),
              align: "right",
              render: (r) =>
                `${amount(r.revenueTl)}${r.invoiced ? "" : ` (${t("operations.field.estimated")})`}`,
            },
            {
              id: "cost",
              header: t("operations.field.cost"),
              align: "right",
              render: (r) => amount(r.costTl),
            },
            {
              id: "margin",
              header: t("operations.field.margin"),
              align: "right",
              render: (r) => (
                <Box
                  component="span"
                  sx={{ color: r.marginTl !== null && r.marginTl < 0 ? "error.main" : undefined }}
                >
                  {amount(r.marginTl)}
                </Box>
              ),
            },
            {
              id: "marginPercent",
              header: t("operations.field.marginPercent"),
              align: "right",
              render: (r) => amount(r.marginPercent),
            },
          ]}
        />
      )}
    </>
  );
}
