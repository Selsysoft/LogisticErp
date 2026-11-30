import {
  Button,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet } from "../../../api/client";
import { hasPermission, useAuthStore } from "../../../auth/authStore";
import { DateField } from "../../../components/DateField";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { ReportFilterBar, useReportFilters } from "../../../components/filters/ReportFilterBar";
import { GridColumn, GridTable } from "../../../components/grid/GridTable";
import { formatAmount, QueryState, useCan } from "../../finance/common";
import { reportQuery } from "../common";
import { ExtColumn, ExtFilter, ExtReportDef } from "./extTypes";

type Row = Record<string, unknown>;
type Page<T> = { content: T[] };
const WEEKS = ["4", "8", "12", "26"];

function pick(row: Row, path: string): unknown {
  return path.split(".").reduce<unknown>((value, key) => (value as Row | null)?.[key], row);
}

function formatDate(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : new Intl.DateTimeFormat("tr-TR").format(date);
}

const isNumeric = (column: ExtColumn) =>
  column.kind === "money" || column.kind === "int" || column.kind === "decimal";

/** Sunucudan gelen ham değeri sütun türüne göre yazıya çevirir. */
export function extCellText(
  column: ExtColumn,
  value: unknown,
  enumLabel: (prefix: string, value: string) => string,
) {
  if (value === null || value === undefined || value === "") {
    return "—";
  }
  switch (column.kind) {
    case "money":
    case "decimal":
      return formatAmount(Number(value));
    case "date":
      return formatDate(String(value));
    case "enum":
      return enumLabel(column.enumPrefix ?? "", String(value));
    default:
      return String(value);
  }
}

function rowsOf<T>(data: unknown, rowsPath: string): T[] {
  const list = rowsPath ? (data as Row | undefined)?.[rowsPath] : data;
  return Array.isArray(list) ? (list as T[]) : [];
}

/** Açılır satırın başlığı: ilk iki metin sütunu ("KOD · Başlık"). */
function extRowTitle(
  columns: ExtColumn[],
  row: Row,
  enumLabel: (prefix: string, value: string) => string,
) {
  return columns
    .filter((column) => !isNumeric(column))
    .slice(0, 2)
    .map((column) => extCellText(column, pick(row, column.field), enumLabel))
    .join(" · ");
}

/** Açılır satır ayrıntısı: örnek kayıtların küçük tablosu (R.88). */
function DetailTable({
  title,
  columns,
  rows,
  enumLabel,
  header,
}: {
  title: string;
  columns: ExtColumn[];
  rows: Row[];
  enumLabel: (prefix: string, value: string) => string;
  header: (id: string) => string;
}) {
  return (
    <Table size="small" aria-label={title}>
      <TableHead>
        <TableRow>
          {columns.map((column) => (
            <TableCell key={column.id} align={isNumeric(column) ? "right" : "left"}>
              {header(column.id)}
            </TableCell>
          ))}
        </TableRow>
      </TableHead>
      <TableBody>
        {rows.map((row, index) => (
          <TableRow key={`${String(row.id ?? "")}-${index}`}>
            {columns.map((column) => (
              <TableCell key={column.id} align={isNumeric(column) ? "right" : "left"}>
                {extCellText(column, pick(row, column.field), enumLabel)}
              </TableCell>
            ))}
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

/** Rapor tanımındaki süzgecin URL anahtarı (dönem ve kapsam ortak çubukta). */
function paramOf(filter: ExtFilter): string | null {
  switch (filter.type) {
    case "date":
    case "select":
      return filter.param;
    case "vehicle":
      return "vehicleId";
    case "station":
      return "stationId";
    case "weeks":
      return "weeks";
    case "dateBasis":
      return "basis";
    default:
      return null;
  }
}

/**
 * Araç, yakıt, bakım ve finans (ek) rapor sekmesi: rapor seçici, ortak süzgeç çubuğu, tablo, toplam
 * satırı ve sunucu dışa aktarımı (Excel/CSV). Mali sütunlar FINANCIAL_VIEW yoksa hiç çizilmez.
 */
export function ExtReportView({ tab, defs }: { tab: string; defs: ExtReportDef[] }) {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);
  const canFinancial = useCan("FINANCIAL_VIEW");
  const titleId = useId();
  const allowed = defs.filter(
    (def) =>
      (def.reportView === false || hasPermission(me, "REPORT_VIEW")) &&
      def.permissions.every((p) => hasPermission(me, p)),
  );
  // P11-F1 (R.2): rapor seçimi, dönem, kapsam ve rapora özel süzgeçler URL'de; arama sayfada.
  const filters = useReportFilters();
  const { from, to, branchId } = filters;
  const def = allowed.find((item) => item.id === filters.get("report")) ?? allowed[0];
  const [search, setSearch] = useState("");
  const needsVehicle = !!def?.filters.some((f) => f.type === "vehicle");
  const needsStation = !!def?.filters.some((f) => f.type === "station");
  const vehicles = useQuery({
    queryKey: ["reports", "ext", "vehicles"],
    queryFn: () =>
      apiGet<Page<{ id: string; plate: string }>>("/fleet/vehicles?size=200&sort=plate"),
    select: (page) => page.content,
    enabled: needsVehicle,
  });
  const stations = useQuery({
    queryKey: ["reports", "ext", "stations"],
    queryFn: () => apiGet<Page<{ id: string; name: string }>>("/fleet/fuel-stations?size=200"),
    select: (page) => page.content,
    enabled: needsStation,
  });

  const read = (filter: ExtFilter): string => {
    switch (filter.type) {
      case "weeks":
        return filters.get("weeks", "8");
      case "date":
        return filters.get(filter.param, filters.today);
      case "select": {
        const value = filters.get(filter.param, filter.defaultValue ?? "");
        return value === "" || filter.options.includes(value) ? value : (filter.defaultValue ?? "");
      }
      case "dateBasis":
        return filter.options.includes(filters.basis) ? filters.basis : filter.options[0];
      case "vehicle":
        return filters.get("vehicleId");
      case "station":
        return filters.get("stationId");
      default:
        return "";
    }
  };
  const write = (param: string, value: string) => filters.set({ [param]: value || null });

  const defFilters = def?.filters ?? [];
  const hasPeriod = defFilters.some((f) => f.type === "period");
  const hasBranch =
    !!def?.company ||
    defFilters.some((f) => f.type === "branch" || (f.type === "period" && f.branch));
  const basisFilter = defFilters.find((f) => f.type === "dateBasis");
  const params = useMemo(() => {
    const result: Record<string, string> = {};
    defFilters.forEach((filter) => {
      if (filter.type === "period") {
        result.from = from;
        result.to = to;
      } else if (filter.type === "branch") {
        result.branchId = branchId;
      } else {
        result[paramOf(filter)!] = read(filter);
      }
    });
    if (def?.company) {
      // D27-D: uç çoklu iş yeri (branchIds) ve şirket (companyId) kabul eder.
      result.branchIds = branchId;
      result.companyId = filters.companyId;
    } else if (hasBranch) {
      result.branchId = branchId;
    }
    return result;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [def, from, to, branchId, filters.companyId, filters.get]);

  const vehicleMissing = defFilters.some(
    (f) => f.type === "vehicle" && f.required && !params.vehicleId,
  );
  const dateMissing = defFilters.some((f) => f.type === "date" && !params[f.param]);
  const ready = !!def && !vehicleMissing && !dateMissing && (!hasPeriod || (!!from && !!to));
  const report = useQuery({
    queryKey: ["reports", "ext", def?.id, params],
    queryFn: () => apiGet<unknown>(`${def!.path}${reportQuery(params)}`),
    enabled: ready,
    placeholderData: keepPreviousData,
  });
  const download = useMutation({
    mutationFn: (format: "xlsx" | "csv" | "pdf") =>
      apiDownload(
        `${def!.exportPath!}${reportQuery({ ...def!.exportParams, format, ...params })}`,
        `rapor.${format}`,
      ),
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

  const columns = def.columns.filter(
    (column) =>
      (canFinancial || !column.financial) &&
      (!column.permission || hasPermission(me, column.permission)),
  );
  const enumLabel = (prefix: string, value: string) =>
    t(`reportsExt.fleetExt.enum.${prefix}.${value}`, { defaultValue: value });
  const needle = search.trim().toLocaleLowerCase("tr");
  const allRows = report.data && ready ? rowsOf<Row>(report.data, def.rowsPath) : [];
  const rows = allRows.filter(
    (row) =>
      !needle ||
      columns.some(
        (column) =>
          !isNumeric(column) &&
          extCellText(column, pick(row, column.field), enumLabel)
            .toLocaleLowerCase("tr")
            .includes(needle),
      ),
  );
  const detailColumns = (def.detail?.columns ?? []).filter(
    (column) =>
      (canFinancial || !column.financial) &&
      (!column.permission || hasPermission(me, column.permission)),
  );
  const mixedCurrency =
    !!def.currencyField &&
    new Set(rows.map((row) => String(pick(row, def.currencyField!) ?? ""))).size > 1;
  const exportDisabled = download.isPending || allRows.length === 0;
  const serverExport = !!def.exportPath;
  const gridColumns: GridColumn<Row>[] = columns.map((column) => ({
    id: column.id,
    header: t(`reportsExt.fleetExt.col.${column.id}`),
    align: isNumeric(column) ? "right" : "left",
    text: (row) => extCellText(column, pick(row, column.field), enumLabel),
    exportValue: isNumeric(column)
      ? (row) => {
          const value = pick(row, column.field);
          return value === null || value === undefined ? null : Number(value);
        }
      : undefined,
    total:
      (column.total && !mixedCurrency) || column.totalAlways
        ? (visibleRows) => {
            const sum = visibleRows.reduce(
              (acc, row) => acc + Number(pick(row, column.field) ?? 0),
              0,
            );
            return column.kind === "int" ? String(sum) : formatAmount(sum);
          }
        : undefined,
  }));
  /** Rapor değişince önceki raporun özel süzgeçleri URL'den silinir. */
  const switchReport = (id: string) => {
    const patch: Record<string, string | null> = { report: id };
    defFilters.forEach((filter) => {
      const param = paramOf(filter);
      if (param) patch[param] = null;
    });
    filters.set(patch);
    setSearch("");
  };

  const renderFilter = (filter: ExtFilter) => {
    switch (filter.type) {
      case "period":
      case "branch":
      case "dateBasis":
        return null;
      case "date":
        return (
          <DateField
            key={filter.param}
            size="small"
            label={t(`reportsExt.fleetExt.field.${filter.param}`)}
            value={read(filter)}
            onChange={(value) => write(filter.param, value)}
          />
        );
      case "vehicle":
        return (
          <TextField
            key="vehicle"
            size="small"
            select
            label={t("reportsExt.fleetExt.field.vehicle")}
            value={read(filter)}
            onChange={(event) => write("vehicleId", event.target.value)}
            sx={{ minWidth: 160 }}
            slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
          >
            <MenuItem value="">
              {filter.required
                ? t("reportsExt.fleetExt.field.pickVehicle")
                : t("reportsExt.fleetExt.field.allVehicles")}
            </MenuItem>
            {(vehicles.data ?? []).map((vehicle) => (
              <MenuItem key={vehicle.id} value={vehicle.id}>
                {vehicle.plate}
              </MenuItem>
            ))}
          </TextField>
        );
      case "station":
        return (
          <TextField
            key="station"
            size="small"
            select
            label={t("reportsExt.fleetExt.field.station")}
            value={read(filter)}
            onChange={(event) => write("stationId", event.target.value)}
            sx={{ minWidth: 160 }}
            slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
          >
            <MenuItem value="">{t("reportsExt.fleetExt.field.allStations")}</MenuItem>
            {(stations.data ?? []).map((station) => (
              <MenuItem key={station.id} value={station.id}>
                {station.name}
              </MenuItem>
            ))}
          </TextField>
        );
      case "weeks":
        return (
          <TextField
            key="weeks"
            size="small"
            select
            label={t("reportsExt.fleetExt.field.weeks")}
            value={read(filter)}
            onChange={(event) => write("weeks", event.target.value)}
            sx={{ minWidth: 130 }}
          >
            {WEEKS.map((value) => (
              <MenuItem key={value} value={value}>
                {t("reportsExt.fleetExt.opt.weeks", { count: Number(value) })}
              </MenuItem>
            ))}
          </TextField>
        );
      case "select":
        return (
          <TextField
            key={filter.param}
            size="small"
            select
            label={t(`reportsExt.fleetExt.field.${filter.param}`)}
            value={read(filter)}
            onChange={(event) => write(filter.param, event.target.value)}
            sx={{ minWidth: 150 }}
            slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
          >
            {filter.defaultValue === undefined && (
              <MenuItem value="">{t("reportsExt.fleetExt.field.all")}</MenuItem>
            )}
            {filter.options.map((value) => (
              <MenuItem key={value} value={value}>
                {t(`reportsExt.fleetExt.opt.${filter.param}.${value}`, { defaultValue: value })}
              </MenuItem>
            ))}
          </TextField>
        );
    }
  };

  return (
    <>
      <PageHeader
        title={t(`reportsExt.${tab}.title`)}
        subtitle={t(`reportsExt.${tab}.subtitle`)}
        module={t("nav.reports")}
        actions={
          serverExport ? (
            <Stack direction="row" spacing={1}>
              <Button
                variant="outlined"
                disabled={exportDisabled}
                onClick={() => download.mutate("xlsx")}
              >
                {t("reports.action.excel")}
              </Button>
              <Button
                variant="outlined"
                disabled={exportDisabled}
                onClick={() => download.mutate("csv")}
              >
                {t("reportsExt.csv")}
              </Button>
              {def.exportPdf && (
                <Button
                  variant="outlined"
                  disabled={exportDisabled}
                  onClick={() => download.mutate("pdf")}
                >
                  {t("reports.action.pdf")}
                </Button>
              )}
            </Stack>
          ) : undefined
        }
      />
      <Stack spacing={2}>
        <SectionBox title={t("reports.filterTitle")}>
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            {allowed.length > 1 && (
              <TextField
                size="small"
                select
                label={t("reportsExt.field.report")}
                value={def.id}
                onChange={(event) => switchReport(event.target.value)}
                sx={{ minWidth: 220 }}
              >
                {allowed.map((item) => (
                  <MenuItem key={item.id} value={item.id}>
                    {t(`reportsExt.fleetExt.report.${item.id}`)}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {(hasPeriod || hasBranch || basisFilter) && (
              <ReportFilterBar
                filters={filters}
                period={hasPeriod}
                scope={def.company ? "company" : hasBranch ? "branch" : "none"}
                dateBases={basisFilter?.type === "dateBasis" ? basisFilter.options : undefined}
              />
            )}
            {defFilters.map(renderFilter)}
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
        {vehicleMissing && (
          <EmptyState
            title={t("reportsExt.fleetExt.pickVehicle")}
            description={t("reportsExt.fleetExt.pickVehicleHint")}
          />
        )}
        {ready && <QueryState isPending={report.isPending} error={report.error} />}
        {ready && report.data !== undefined && (
          <SectionBox
            title={t(`reportsExt.fleetExt.report.${def.id}`)}
            titleId={titleId}
            disablePadding
          >
            {rows.length === 0 ? (
              <EmptyState title={t("reportsExt.noRows")} description={t("reportsExt.noRowsHint")} />
            ) : (
              <GridTable
                labelledBy={titleId}
                columns={gridColumns}
                rows={rows}
                rowKey={(row, rowIndex) => `${String(row.id ?? row.vehicleId ?? "")}-${rowIndex}`}
                storageKey={`reports:${tab}:${def.id}`}
                totalsLabel={(count) => t("reportsExt.total", { count })}
                exportTitle={t(`reportsExt.fleetExt.report.${def.id}`)}
                expand={
                  def.detail
                    ? {
                        label: (row) =>
                          t("reportsExt.expandRow", { row: extRowTitle(columns, row, enumLabel) }),
                        render: (row) => {
                          const samples = rowsOf<Row>(row, def.detail!.field);
                          return samples.length === 0 ? null : (
                            <DetailTable
                              title={t("reportsExt.detailTitle", {
                                row: extRowTitle(columns, row, enumLabel),
                              })}
                              columns={detailColumns}
                              rows={samples}
                              enumLabel={enumLabel}
                              header={(id) => t(`reportsExt.fleetExt.col.${id}`)}
                            />
                          );
                        },
                      }
                    : undefined
                }
              />
            )}
          </SectionBox>
        )}
      </Stack>
    </>
  );
}
