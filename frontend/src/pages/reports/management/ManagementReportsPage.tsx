import { Button, Checkbox, FormControlLabel, MenuItem, Stack, TextField } from "@mui/material";
import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { useId, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet } from "../../../api/client";
import { hasPermission, useAuthStore } from "../../../auth/authStore";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { ReportFilterBar, useReportFilters } from "../../../components/filters/ReportFilterBar";
import { GridColumn, GridTable } from "../../../components/grid/GridTable";
import { formatAmount, QueryState, useAccounts } from "../../finance/common";
import { reportQuery } from "../common";
import { ManagementFilterKey, ManagementReportDef, MANAGEMENT_REPORTS } from "./managementDefs";
import { ReportGrid } from "./types";

type Cell = string | number | null;
type Row = Cell[];
type Page<T> = { content: T[] };

/** Süzgeç seçim listelerinin sunucudan istenen en çok kaydı; dolarsa uyarı gösterilir. */
const OPTION_LIMIT = 200;

function formatDate(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : new Intl.DateTimeFormat("tr-TR").format(date);
}

/** Sunucudan gelen hücreyi sütun türüne göre yazıya çevirir. */
export function managementCellText(type: string, value: Cell): string {
  if (value === null || value === undefined || value === "") {
    return "—";
  }
  switch (type) {
    case "money":
    case "percent":
      return formatAmount(Number(value));
    case "number":
      return new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 2 }).format(Number(value));
    case "date":
      return formatDate(String(value));
    default:
      return String(value);
  }
}

const isNumeric = (type: string) => type === "money" || type === "percent" || type === "number";

/**
 * P11-B56 yönetim raporları: rapor seçici, ortak süzgeç çubuğu, rapora özel süzgeçler, sunucu
 * ızgarası (tablo, arama, toplam) ve dışa aktarım (Excel/CSV/PDF). Mali sütunlar FINANCIAL_VIEW
 * yoksa sunucudan hiç gelmez.
 */
export function ManagementReportsPage() {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);
  const titleId = useId();
  const filters = useReportFilters();
  const { from, to, branchId, companyId } = filters;
  const allowed = MANAGEMENT_REPORTS.filter(
    (def) =>
      hasPermission(me, "REPORT_VIEW") &&
      def.permissions.every((p) => hasPermission(me, p)) &&
      (!def.anyOf || def.anyOf.some((p) => hasPermission(me, p))),
  );
  const def: ManagementReportDef | undefined =
    allowed.find((item) => item.id === filters.get("report")) ?? allowed[0];
  // Arama kutusu adreste (`ara`): bağlantı paylaşılabilir, rapor değişince temizlenir.
  const search = filters.get("ara");
  const has = (key: ManagementFilterKey) => !!def?.filters.includes(key);
  const accounts = useAccounts();
  const vehicles = useQuery({
    queryKey: ["reports", "management", "vehicles"],
    queryFn: () =>
      apiGet<Page<{ id: string; plate: string }>>(
        `/fleet/vehicles?size=${OPTION_LIMIT}&sort=plate`,
      ),
    select: (page) => page.content,
    enabled: has("vehicle"),
  });
  const stations = useQuery({
    queryKey: ["reports", "management", "stations"],
    queryFn: () =>
      apiGet<Page<{ id: string; name: string }>>(`/fleet/fuel-stations?size=${OPTION_LIMIT}`),
    select: (page) => page.content,
    enabled: has("station"),
  });
  const drivers = useQuery({
    queryKey: ["reports", "management", "drivers"],
    queryFn: () =>
      apiGet<Page<{ id: string; fullName: string }>>(
        `/fleet/drivers?size=${OPTION_LIMIT}&sort=fullName`,
      ),
    select: (page) => page.content,
    enabled: has("driver"),
  });

  const params = useMemo(() => {
    const result: Record<string, string> = { to, companyId, branchId };
    if (!def?.toOnly) {
      result.from = from;
    }
    (["accountId", "vehicleId", "stationId", "driverId"] as const).forEach((key) => {
      const value = filters.get(key);
      if (value) {
        result[key] = value;
      }
    });
    (["lossOnly", "onlyInactive"] as const).forEach((key) => {
      if (filters.get(key) === "true") {
        result[key] = "true";
      }
    });
    const days = filters.get("inactiveDays");
    if (days) {
      result.inactiveDays = days;
    }
    return result;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [def, from, to, branchId, companyId, filters.get]);

  const ready = !!def && !!to && (def.toOnly || !!from);
  const report = useQuery({
    queryKey: ["reports", "management", def?.id, params],
    queryFn: () => apiGet<ReportGrid>(`${def!.path}${reportQuery(params)}`),
    enabled: ready,
    placeholderData: keepPreviousData,
  });
  const download = useMutation({
    mutationFn: (format: "xlsx" | "csv" | "pdf") =>
      apiDownload(
        `/reports/management/export${reportQuery({ report: def!.kind, format, ...params })}`,
        `rapor.${format}`,
      ),
  });

  if (!def) {
    return (
      <>
        <PageHeader
          title={t("managementReports.title")}
          subtitle={t("managementReports.subtitle")}
          module={t("nav.reports")}
        />
        <EmptyState title={t("managementReports.noAccess")} />
      </>
    );
  }

  const grid = report.data && ready ? report.data : undefined;
  const needle = search.trim().toLocaleLowerCase("tr");
  const allRows: Row[] = grid?.rows ?? [];
  const rows = allRows.filter(
    (row) =>
      !needle ||
      grid!.columns.some(
        (column, index) =>
          !isNumeric(column.type) &&
          managementCellText(column.type, row[index]).toLocaleLowerCase("tr").includes(needle),
      ),
  );
  const gridColumns: GridColumn<Row>[] = (grid?.columns ?? []).map((column, index) => ({
    id: column.id,
    header: column.label,
    align: isNumeric(column.type) ? "right" : "left",
    text: (row) => managementCellText(column.type, row[index]),
    exportValue: isNumeric(column.type)
      ? (row) => (row[index] === null ? null : Number(row[index]))
      : undefined,
  }));
  const totals = grid?.totals;
  const switchReport = (id: string) => {
    filters.set({
      report: id,
      accountId: null,
      vehicleId: null,
      stationId: null,
      driverId: null,
      lossOnly: null,
      onlyInactive: null,
      inactiveDays: null,
      ara: null,
    });
  };
  const exportDisabled = download.isPending || allRows.length === 0;
  const select = (
    key: string,
    label: string,
    allLabel: string,
    options: { id: string; name: string }[],
  ) => (
    <TextField
      key={key}
      size="small"
      select
      label={label}
      value={filters.get(key)}
      onChange={(event) => filters.set({ [key]: event.target.value || null })}
      helperText={
        options.length >= OPTION_LIMIT
          ? t("managementReports.field.truncated", { count: OPTION_LIMIT })
          : undefined
      }
      sx={{ minWidth: 170 }}
      slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
    >
      <MenuItem value="">{allLabel}</MenuItem>
      {options.map((option) => (
        <MenuItem key={option.id} value={option.id}>
          {option.name}
        </MenuItem>
      ))}
    </TextField>
  );
  const toggle = (key: string, label: string) => (
    <FormControlLabel
      key={key}
      control={
        <Checkbox
          checked={filters.get(key) === "true"}
          onChange={(event) => filters.set({ [key]: event.target.checked ? "true" : null })}
        />
      }
      label={label}
    />
  );

  return (
    <>
      <PageHeader
        title={t("managementReports.title")}
        subtitle={t("managementReports.subtitle")}
        module={t("nav.reports")}
        actions={
          <Stack direction="row" spacing={1}>
            {(["xlsx", "csv", "pdf"] as const).map((format) => (
              <Button
                key={format}
                variant="outlined"
                disabled={exportDisabled}
                onClick={() => download.mutate(format)}
              >
                {format === "xlsx" ? t("reports.action.excel") : t(`managementReports.${format}`)}
              </Button>
            ))}
          </Stack>
        }
      />
      <Stack spacing={2}>
        <SectionBox title={t("reports.filterTitle")}>
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <TextField
              size="small"
              select
              label={t("managementReports.field.report")}
              value={def.id}
              onChange={(event) => switchReport(event.target.value)}
              sx={{ minWidth: 240 }}
            >
              {allowed.map((item) => (
                <MenuItem key={item.id} value={item.id}>
                  {t(`managementReports.report.${item.id}`)}
                </MenuItem>
              ))}
            </TextField>
            <ReportFilterBar filters={filters} period scope="company" />
            {has("account") &&
              select(
                "accountId",
                t("managementReports.field.account"),
                t("managementReports.field.allAccounts"),
                (accounts.data ?? []).map((a) => ({ id: a.id, name: a.name })),
              )}
            {has("vehicle") &&
              select(
                "vehicleId",
                t("managementReports.field.vehicle"),
                t("managementReports.field.allVehicles"),
                (vehicles.data ?? []).map((v) => ({ id: v.id, name: v.plate })),
              )}
            {has("station") &&
              select(
                "stationId",
                t("managementReports.field.station"),
                t("managementReports.field.allStations"),
                stations.data ?? [],
              )}
            {has("driver") &&
              select(
                "driverId",
                t("managementReports.field.driver"),
                t("managementReports.field.allDrivers"),
                (drivers.data ?? []).map((d) => ({ id: d.id, name: d.fullName })),
              )}
            {has("inactiveDays") && (
              <TextField
                size="small"
                label={t("managementReports.field.inactiveDays")}
                value={filters.get("inactiveDays")}
                onChange={(event) =>
                  filters.set({ inactiveDays: event.target.value.replace(/\D/g, "") || null })
                }
                slotProps={{ htmlInput: { inputMode: "numeric", pattern: "[0-9]*" } }}
                sx={{ width: 210 }}
              />
            )}
            {has("lossOnly") && toggle("lossOnly", t("managementReports.field.lossOnly"))}
            {has("onlyInactive") &&
              toggle("onlyInactive", t("managementReports.field.onlyInactive"))}
            <UrlSearchField
              id="yonetim-rapor-ara"
              urlKey="ara"
              label={t("managementReports.field.search")}
            />
          </Stack>
        </SectionBox>
        {download.isError && <ErrorState error={download.error} />}
        {ready && <QueryState isPending={report.isPending} error={report.error} />}
        {grid && (
          <SectionBox
            title={t(`managementReports.report.${def.id}`)}
            titleId={titleId}
            disablePadding
          >
            {rows.length === 0 ? (
              <EmptyState
                title={t("managementReports.noRows")}
                description={t("managementReports.noRowsHint")}
              />
            ) : (
              <GridTable
                labelledBy={titleId}
                columns={gridColumns.map((column, index) => ({
                  ...column,
                  total:
                    totals && totals[index] !== null && totals[index] !== undefined && index > 0
                      ? () => managementCellText(grid.columns[index].type, totals[index])
                      : undefined,
                }))}
                rows={rows}
                rowKey={(_, rowIndex) => String(rowIndex)}
                storageKey={`reports:management:${def.id}`}
                totalsLabel={(count) => t("managementReports.total", { count })}
                exportTitle={t(`managementReports.report.${def.id}`)}
              />
            )}
            {grid.notes.length > 0 && (
              <Stack component="ul" spacing={0.5} sx={{ m: 0, px: 4, py: 1.5, fontSize: 13 }}>
                {grid.notes.map((note) => (
                  <li key={note}>{note}</li>
                ))}
              </Stack>
            )}
          </SectionBox>
        )}
      </Stack>
    </>
  );
}

export default ManagementReportsPage;
