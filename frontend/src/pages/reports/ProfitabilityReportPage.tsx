import { Alert, Box, MenuItem, Stack, TextField } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { PageHeader } from "../../components/PageHeader";
import { SectionBox } from "../../components/SectionBox";
import { DataTable, formatAmount, QueryState, usePaging } from "../finance/common";
import { formatPercent, reportQuery } from "./common";
import { ReportFilterBar, useReportFilters } from "../../components/filters/ReportFilterBar";
import { ExportButtons, StatGrid, StatTile } from "./components";
import { ProfitGroup, ProfitReport } from "./types";

/** FINANCIAL_VIEW yoksa sunucu tutarı boş gönderir (P5-B1): "0,00" değil "—". */
const amountOrDash = (value: number | string | null) =>
  value === null || value === undefined ? "—" : formatAmount(value);

const GROUPS: ProfitGroup[] = ["SHIPMENT", "CUSTOMER", "ROUTE", "VEHICLE", "OWNERSHIP"];

export function ProfitabilityReportPage() {
  const { t } = useTranslation();
  // P11-F1 (R.2): dönem, kapsam ve kırılım URL'de.
  const urlFilters = useReportFilters();
  const { from, to, branchId, companyId } = urlFilters;
  const groupParam = urlFilters.get("group") as ProfitGroup;
  const group: ProfitGroup = GROUPS.includes(groupParam) ? groupParam : "CUSTOMER";
  const paging = usePaging(50);
  const filters = { group, from, to, branchId, companyId };
  const report = useQuery({
    queryKey: ["reports", "profitability", filters, paging.page, paging.size],
    queryFn: () =>
      apiGet<ProfitReport>(
        `/reports/profitability${reportQuery({ ...filters, page: paging.page, size: paging.size })}`,
      ),
    enabled: !!from && !!to,
    placeholderData: keepPreviousData,
  });
  const splitAcrossLegs = group === "VEHICLE" || group === "OWNERSHIP";

  return (
    <>
      {/* P5-F2b (T3): sayfa başlığı + kırıntı → süzgeç kutusu → göstergeler → tablo kutusu. */}
      <PageHeader
        title={t("reports.tabs.profitability")}
        module={t("nav.reports")}
        trail={[{ label: t("reports.tabs.profitability") }]}
        actions={<ExportButtons report="PROFITABILITY" params={filters} companyId={companyId} />}
      />
      <Stack spacing={2}>
        <SectionBox title={t("reports.filterTitle")}>
          <ReportFilterBar filters={urlFilters} scope="company" onChange={() => paging.setPage(0)}>
            <TextField
              size="small"
              select
              label={t("reports.field.group")}
              value={group}
              onChange={(event) => {
                paging.setPage(0);
                urlFilters.set({ group: event.target.value });
              }}
              sx={{ minWidth: 150 }}
            >
              {GROUPS.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`reports.group.${value}`)}
                </MenuItem>
              ))}
            </TextField>
          </ReportFilterBar>
        </SectionBox>
        <Alert severity="info">
          {t("reports.profitNote")}
          {splitAcrossLegs && ` ${t("reports.legSplitNote")}`}
        </Alert>
        <QueryState isPending={report.isPending} error={report.error} />
        {report.data && (
          <>
            <StatGrid>
              <StatTile
                label={t("reports.field.revenue")}
                value={`${formatAmount(report.data.revenueTl)} TL`}
              />
              <StatTile
                label={t("reports.field.cost")}
                value={`${formatAmount(report.data.costTl)} TL`}
              />
              <StatTile
                label={t("reports.field.margin")}
                value={`${formatAmount(report.data.marginTl)} TL`}
              />
              <StatTile
                label={t("reports.field.marginPercent")}
                value={formatPercent(report.data.marginPercent)}
              />
            </StatGrid>
            <SectionBox
              title={t("reports.profitTable", { group: t(`reports.group.${group}`) })}
              disablePadding
            >
              <Box
                sx={{
                  "& .MuiTableCell-head": { fontSize: 11.5 },
                  "& .MuiTableCell-body, & .MuiTableCell-footer": {
                    fontSize: 12.5,
                    fontVariantNumeric: "tabular-nums",
                  },
                }}
              >
                <DataTable
                  rows={report.data.rows}
                  rowKey={(row) => row.key}
                  totals={[
                    t("reports.field.total"),
                    "",
                    amountOrDash(report.data.revenueTl),
                    amountOrDash(report.data.costTl),
                    amountOrDash(report.data.marginTl),
                    formatPercent(report.data.marginPercent),
                  ]}
                  pagination={{
                    count: report.data.totalElements,
                    page: paging.page,
                    size: paging.size,
                    onPage: paging.setPage,
                    onSize: paging.setSize,
                  }}
                  columns={[
                    { header: t(`reports.group.${group}`), render: (row) => row.label },
                    {
                      header: t("reports.field.shipments"),
                      align: "right",
                      render: (row) => row.shipments,
                    },
                    {
                      header: t("reports.field.revenue"),
                      align: "right",
                      render: (row) => formatAmount(row.revenueTl),
                    },
                    {
                      header: t("reports.field.cost"),
                      align: "right",
                      render: (row) => formatAmount(row.costTl),
                    },
                    {
                      header: t("reports.field.margin"),
                      align: "right",
                      render: (row) => formatAmount(row.marginTl),
                    },
                    {
                      header: t("reports.field.marginPercent"),
                      align: "right",
                      render: (row) => formatPercent(row.marginPercent),
                    },
                  ]}
                />
              </Box>
            </SectionBox>
          </>
        )}
      </Stack>
    </>
  );
}
