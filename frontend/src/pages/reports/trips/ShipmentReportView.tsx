import { Button, MenuItem, Stack, TextField } from "@mui/material";
import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet } from "../../../api/client";
import { hasPermission, useAuthStore } from "../../../auth/authStore";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { ReportFilterBar, useReportFilters } from "../../../components/filters/ReportFilterBar";
import { GridColumn, GridTable } from "../../../components/grid/GridTable";
import { formatAmount, QueryState, useAccounts, useCan } from "../../finance/common";
import { formatPercent, reportQuery } from "../common";
import { ReportColumn, ReportDef } from "./reportDefs";

type Row = Record<string, unknown>;
interface ReportData {
  rows: Row[];
}

const STATUSES = [
  "QUOTED",
  "PLANNED",
  "LOADED",
  "IN_TRANSIT",
  "DELIVERED",
  "INVOICED",
  "CLOSED",
  "CANCELLED",
];

function formatDateTime(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  const options: Intl.DateTimeFormatOptions = value.includes("T")
    ? { dateStyle: "short", timeStyle: "short" }
    : {};
  return new Intl.DateTimeFormat("tr-TR", options).format(date);
}

const isNumeric = (column: ReportColumn) =>
  column.kind === "money" || column.kind === "int" || column.kind === "decimal";

/** Sunucudan gelen ham değeri sütun türüne göre yazıya çevirir. */
export function cellText(
  column: ReportColumn,
  value: unknown,
  statusLabel: (status: string) => string,
) {
  if (value === null || value === undefined || value === "") {
    return "—";
  }
  switch (column.kind) {
    case "money":
      return formatAmount(Number(value));
    case "percent":
      return formatPercent(Number(value));
    case "decimal":
      return new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 3 }).format(Number(value));
    case "date":
      return formatDateTime(String(value));
    case "status":
      return statusLabel(String(value));
    default:
      return String(value);
  }
}

/** Sefer/müşteri rapor sekmesi: rapor seçici, ortak süzgeç çubuğu, tablo, toplam satırı, Excel/CSV. */
export function ShipmentReportView({
  tab,
  defs,
}: {
  tab: "trips" | "customers";
  defs: ReportDef[];
}) {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);
  const canFinancial = useCan("FINANCIAL_VIEW");
  const titleId = useId();
  const allowed = defs.filter(
    (def) => hasPermission(me, "REPORT_VIEW") && def.permissions.every((p) => hasPermission(me, p)),
  );
  // P11-F1 (R.2): rapor seçimi ve süzgeçler URL'de; serbest arama sayfada kalır.
  const filters = useReportFilters();
  const { from, to, branchId } = filters;
  const reportId = filters.get("report");
  const accountId = filters.get("accountId");
  const status = filters.get("status");
  const group = filters.get("group");
  const def = allowed.find((item) => item.id === reportId) ?? allowed[0];
  const [search, setSearch] = useState("");
  const accounts = useAccounts();

  const groupValue = def?.groups ? (def.groups.includes(group) ? group : def.groups[0]) : "";
  const params = useMemo(
    () => ({
      ...(def?.period ? { from, to } : {}),
      branchId: def?.branch ? branchId : "",
      accountId: def?.account ? accountId : "",
      status: def?.status ? status : "",
      group: groupValue,
    }),
    [def, from, to, branchId, accountId, status, groupValue],
  );
  const report = useQuery({
    queryKey: ["reports", "shipment-ext", def?.id, params],
    queryFn: () => apiGet<ReportData>(`${def!.path}${reportQuery(params)}`),
    enabled: !!def && (!def.period || (!!from && !!to)),
    placeholderData: keepPreviousData,
  });
  const download = useMutation({
    mutationFn: (format: "XLSX" | "CSV") => {
      // Dışa aktarım ucu kırılımı rapora özgü adla bekler (tonnageGroup / orgGroup).
      const { group: chosen, ...rest } = params;
      const groupParam = def!.exportGroupParam;
      const exportParams = groupParam && chosen ? { ...rest, [groupParam]: chosen } : rest;
      return apiDownload(
        `/reports/trip-reports/export${reportQuery({ report: def!.exportKind, format, ...exportParams })}`,
        `rapor.${format.toLowerCase()}`,
      );
    },
  });

  if (!def) {
    return (
      <>
        <PageHeader
          title={t(`reportsExt.${tab}.title`)}
          subtitle={t(`reportsExt.${tab}.subtitle`)}
          module={t("nav.reports")}
        />
        <EmptyState title={t("reports.noAccess")} />
      </>
    );
  }

  const columns = def.columns.filter((column) => canFinancial || !column.financial);
  const statusLabel = (value: string) => t(`operations.status.${value}`, { defaultValue: value });
  const needle = search.trim().toLocaleLowerCase("tr");
  const rows = (report.data?.rows ?? []).filter(
    (row) =>
      !needle ||
      columns.some(
        (column) =>
          !isNumeric(column) &&
          cellText(column, row[column.field], statusLabel).toLocaleLowerCase("tr").includes(needle),
      ),
  );
  const header = (column: ReportColumn, index: number) =>
    index === 0 && def.groups
      ? t(`reportsExt.group.${groupValue}`)
      : t(`reportsExt.col.${column.field}`);
  const exportDisabled = download.isPending || rows.length === 0;
  const gridColumns: GridColumn<Row>[] = columns.map((column, index) => ({
    id: column.id,
    header: header(column, index),
    align: isNumeric(column) ? "right" : "left",
    text: (row) => cellText(column, row[column.field], statusLabel),
    exportValue: isNumeric(column)
      ? (row) => (row[column.field] == null ? null : Number(row[column.field]))
      : undefined,
    total: column.total
      ? (visibleRows) => {
          const sum = visibleRows.reduce((acc, row) => acc + Number(row[column.field] ?? 0), 0);
          return column.kind === "int" ? String(sum) : formatAmount(sum);
        }
      : undefined,
  }));

  return (
    <>
      <PageHeader
        title={t(`reportsExt.${tab}.title`)}
        subtitle={t(`reportsExt.${tab}.subtitle`)}
        module={t("nav.reports")}
        actions={
          <Stack direction="row" spacing={1}>
            <Button
              variant="outlined"
              disabled={exportDisabled}
              onClick={() => download.mutate("XLSX")}
            >
              {t("reports.action.excel")}
            </Button>
            <Button
              variant="outlined"
              disabled={exportDisabled}
              onClick={() => download.mutate("CSV")}
            >
              {t("reportsExt.csv")}
            </Button>
          </Stack>
        }
      />
      <Stack spacing={2}>
        <SectionBox title={t("reports.filterTitle")}>
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <TextField
              size="small"
              select
              label={t("reportsExt.field.report")}
              value={def.id}
              onChange={(event) => filters.set({ report: event.target.value, group: null })}
              sx={{ minWidth: 220 }}
            >
              {allowed.map((item) => (
                <MenuItem key={item.id} value={item.id}>
                  {t(`reportsExt.report.${item.id}`)}
                </MenuItem>
              ))}
            </TextField>
            {def.groups && (
              <TextField
                size="small"
                select
                label={t("reports.field.group")}
                value={groupValue}
                onChange={(event) => filters.set({ group: event.target.value })}
                sx={{ minWidth: 150 }}
              >
                {def.groups.map((value) => (
                  <MenuItem key={value} value={value}>
                    {t(`reportsExt.group.${value}`)}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {def.period && (
              <ReportFilterBar filters={filters} scope={def.branch ? "branch" : "none"} />
            )}
            {def.account && (
              <TextField
                size="small"
                select
                label={t("reportsExt.field.account")}
                value={accountId}
                onChange={(event) => filters.set({ accountId: event.target.value || null })}
                sx={{ minWidth: 180 }}
                slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
              >
                <MenuItem value="">{t("reportsExt.field.allAccounts")}</MenuItem>
                {(accounts.data ?? []).map((account) => (
                  <MenuItem key={account.id} value={account.id}>
                    {account.name}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {def.status && (
              <TextField
                size="small"
                select
                label={t("reportsExt.field.status")}
                value={status}
                onChange={(event) => filters.set({ status: event.target.value || null })}
                sx={{ minWidth: 150 }}
                slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
              >
                <MenuItem value="">{t("reportsExt.field.allStatuses")}</MenuItem>
                {STATUSES.map((value) => (
                  <MenuItem key={value} value={value}>
                    {statusLabel(value)}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField
              size="small"
              type="search"
              label={t("reportsExt.field.search")}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              sx={{ minWidth: 180 }}
            />
          </Stack>
        </SectionBox>
        {download.isError && <ErrorState error={download.error} />}
        <QueryState isPending={report.isPending} error={report.error} />
        {report.data && (
          <SectionBox title={t(`reportsExt.report.${def.id}`)} titleId={titleId} disablePadding>
            {rows.length === 0 ? (
              <EmptyState title={t("reportsExt.noRows")} description={t("reportsExt.noRowsHint")} />
            ) : (
              <GridTable
                labelledBy={titleId}
                columns={gridColumns}
                rows={rows}
                rowKey={(row, rowIndex) =>
                  `${String(row.shipmentId ?? row.key ?? row.number ?? "")}-${rowIndex}`
                }
                storageKey={`reports:${tab}:${def.id}`}
                totalsLabel={(count) => t("reportsExt.total", { count })}
                exportTitle={t(`reportsExt.report.${def.id}`)}
              />
            )}
          </SectionBox>
        )}
      </Stack>
    </>
  );
}
