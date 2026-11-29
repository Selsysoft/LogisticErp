import {
  Button,
  MenuItem,
  Stack,
  TableBody,
  TableCell,
  TableFooter,
  TableHead,
  TableRow,
  TextField,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet } from "../../../api/client";
import { hasPermission, useAuthStore } from "../../../auth/authStore";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { TableSurface } from "../../../components/TableSurface";
import { formatAmount, QueryState, useAccounts, useCan } from "../../finance/common";
import { formatPercent, reportQuery } from "../common";
import { defaultPeriod, PeriodFilter } from "../components";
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
  const [reportId, setReportId] = useState(allowed[0]?.id ?? "");
  const def = allowed.find((item) => item.id === reportId) ?? allowed[0];
  const [from, setFrom] = useState(() => defaultPeriod().from);
  const [to, setTo] = useState(() => defaultPeriod().to);
  const [branchId, setBranchId] = useState("");
  const [accountId, setAccountId] = useState("");
  const [status, setStatus] = useState("");
  const [group, setGroup] = useState("");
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
  const totals = columns.map((column) =>
    column.total ? rows.reduce((sum, row) => sum + Number(row[column.field] ?? 0), 0) : null,
  );
  const header = (column: ReportColumn, index: number) =>
    index === 0 && def.groups
      ? t(`reportsExt.group.${groupValue}`)
      : t(`reportsExt.col.${column.field}`);
  const exportDisabled = download.isPending || rows.length === 0;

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
              onChange={(event) => setReportId(event.target.value)}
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
                onChange={(event) => setGroup(event.target.value)}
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
              <PeriodFilter
                from={from}
                to={to}
                branchId={branchId}
                onFrom={setFrom}
                onTo={setTo}
                onBranch={def.branch ? setBranchId : undefined}
              />
            )}
            {def.account && (
              <TextField
                size="small"
                select
                label={t("reportsExt.field.account")}
                value={accountId}
                onChange={(event) => setAccountId(event.target.value)}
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
                onChange={(event) => setStatus(event.target.value)}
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
              <TableSurface labelledBy={titleId} size="small" stickyHeader maxHeight={560}>
                <TableHead>
                  <TableRow>
                    {columns.map((column, index) => (
                      <TableCell
                        key={column.id}
                        data-column-id={column.id}
                        align={isNumeric(column) ? "right" : "left"}
                      >
                        {header(column, index)}
                      </TableCell>
                    ))}
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.map((row, rowIndex) => (
                    <TableRow
                      key={`${String(row.shipmentId ?? row.key ?? row.number ?? "")}-${rowIndex}`}
                    >
                      {columns.map((column) => (
                        <TableCell key={column.id} align={isNumeric(column) ? "right" : "left"}>
                          {cellText(column, row[column.field], statusLabel)}
                        </TableCell>
                      ))}
                    </TableRow>
                  ))}
                </TableBody>
                <TableFooter>
                  <TableRow data-testid="report-totals">
                    {columns.map((column, index) => (
                      <TableCell
                        key={column.id}
                        align={isNumeric(column) ? "right" : "left"}
                        sx={{ fontWeight: 700 }}
                      >
                        {index === 0
                          ? t("reportsExt.total", { count: rows.length })
                          : totals[index] === null
                            ? ""
                            : column.kind === "int"
                              ? String(totals[index])
                              : formatAmount(totals[index] as number)}
                      </TableCell>
                    ))}
                  </TableRow>
                </TableFooter>
              </TableSurface>
            )}
          </SectionBox>
        )}
      </Stack>
    </>
  );
}
