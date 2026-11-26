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
import { useActiveCompanyId } from "../../../auth/companyStore";
import { DateField } from "../../../components/DateField";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { TableSurface } from "../../../components/TableSurface";
import { branchLabel } from "../../finance/branchOptions";
import {
  formatAmount,
  QueryState,
  today,
  useBranches,
  useCan,
  useMultiCompany,
} from "../../finance/common";
import { reportQuery } from "../common";
import { defaultPeriod, PeriodFilter } from "../components";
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
  const [reportId, setReportId] = useState(allowed[0]?.id ?? "");
  const def = allowed.find((item) => item.id === reportId) ?? allowed[0];
  const [from, setFrom] = useState(() => defaultPeriod().from);
  const [to, setTo] = useState(() => defaultPeriod().to);
  const [branchId, setBranchId] = useState("");
  const [values, setValues] = useState<Record<string, string>>({});
  const [search, setSearch] = useState("");
  const branches = useBranches();
  const multiCompany = useMultiCompany();
  const companyId = useActiveCompanyId();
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

  const key = (param: string) => `${def?.id}:${param}`;
  const read = (filter: ExtFilter & { param?: string }) => {
    if (filter.type === "weeks") {
      return values[key("weeks")] ?? "8";
    }
    if (filter.type === "date") {
      return values[key(filter.param)] ?? today();
    }
    if (filter.type === "select") {
      return values[key(filter.param)] ?? filter.defaultValue ?? "";
    }
    if (filter.type === "vehicle") {
      return values[key("vehicleId")] ?? "";
    }
    if (filter.type === "station") {
      return values[key("stationId")] ?? "";
    }
    return "";
  };
  const write = (param: string, value: string) =>
    setValues((previous) => ({ ...previous, [key(param)]: value }));

  const filters = def?.filters ?? [];
  const hasPeriod = filters.some((f) => f.type === "period");
  const hasBranch = filters.some((f) => f.type === "branch" || (f.type === "period" && f.branch));
  const params = useMemo(() => {
    const result: Record<string, string> = {};
    filters.forEach((filter) => {
      if (filter.type === "period") {
        result.from = from;
        result.to = to;
      } else if (filter.type === "branch") {
        result.branchId = branchId;
      } else if (filter.type === "weeks") {
        result.weeks = values[`${def?.id}:weeks`] ?? "8";
      } else if (filter.type === "date") {
        result[filter.param] = values[`${def?.id}:${filter.param}`] ?? today();
      } else if (filter.type === "select") {
        result[filter.param] = values[`${def?.id}:${filter.param}`] ?? filter.defaultValue ?? "";
      } else if (filter.type === "vehicle") {
        result.vehicleId = values[`${def?.id}:vehicleId`] ?? "";
      } else if (filter.type === "station") {
        result.stationId = values[`${def?.id}:stationId`] ?? "";
      }
    });
    if (hasBranch && hasPeriod) {
      result.branchId = branchId;
    }
    return result;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [def, from, to, branchId, values]);

  const vehicleMissing = filters.some(
    (f) => f.type === "vehicle" && f.required && !params.vehicleId,
  );
  const dateMissing = filters.some((f) => f.type === "date" && !params[f.param]);
  const ready = !!def && !vehicleMissing && !dateMissing && (!hasPeriod || (!!from && !!to));
  const report = useQuery({
    queryKey: ["reports", "ext", def?.id, params],
    queryFn: () => apiGet<unknown>(`${def!.path}${reportQuery(params)}`),
    enabled: ready,
    placeholderData: keepPreviousData,
  });
  const download = useMutation({
    mutationFn: (format: "xlsx" | "csv") =>
      apiDownload(
        `${def!.exportPath}${reportQuery({ ...def!.exportParams, format, ...params })}`,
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

  const columns = def.columns.filter((column) => canFinancial || !column.financial);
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
  const mixedCurrency =
    !!def.currencyField &&
    new Set(rows.map((row) => String(pick(row, def.currencyField!) ?? ""))).size > 1;
  const totals = columns.map((column) => {
    if (!column.total && !column.totalAlways) {
      return null;
    }
    if (mixedCurrency && !column.totalAlways) {
      return null;
    }
    return rows.reduce((sum, row) => sum + Number(pick(row, column.field) ?? 0), 0);
  });
  const exportDisabled = download.isPending || allRows.length === 0;
  const visibleBranches = (branches.data ?? []).filter(
    (branch) => !companyId || branch.companyId === companyId,
  );

  const renderFilter = (filter: ExtFilter, index: number) => {
    switch (filter.type) {
      case "period":
        return (
          <PeriodFilter
            key={`period-${index}`}
            from={from}
            to={to}
            branchId={branchId}
            onFrom={setFrom}
            onTo={setTo}
            onBranch={filter.branch ? setBranchId : undefined}
          />
        );
      case "branch":
        return (
          <TextField
            key="branch"
            size="small"
            select
            label={t("reports.field.branch")}
            value={branchId}
            onChange={(event) => setBranchId(event.target.value)}
            sx={{ minWidth: 160 }}
            slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
          >
            <MenuItem value="">{t("reports.field.allBranches")}</MenuItem>
            {visibleBranches.map((branch) => (
              <MenuItem key={branch.id} value={branch.id}>
                {branchLabel(branch, multiCompany)}
              </MenuItem>
            ))}
          </TextField>
        );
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
          </Stack>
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
                onChange={(event) => {
                  setReportId(event.target.value);
                  setSearch("");
                }}
                sx={{ minWidth: 220 }}
              >
                {allowed.map((item) => (
                  <MenuItem key={item.id} value={item.id}>
                    {t(`reportsExt.fleetExt.report.${item.id}`)}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {filters.map(renderFilter)}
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
              <TableSurface labelledBy={titleId} size="small" stickyHeader maxHeight={560}>
                <TableHead>
                  <TableRow>
                    {columns.map((column) => (
                      <TableCell
                        key={column.id}
                        data-column-id={column.id}
                        align={isNumeric(column) ? "right" : "left"}
                      >
                        {t(`reportsExt.fleetExt.col.${column.id}`)}
                      </TableCell>
                    ))}
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.map((row, rowIndex) => (
                    <TableRow key={`${String(row.id ?? row.vehicleId ?? "")}-${rowIndex}`}>
                      {columns.map((column) => (
                        <TableCell key={column.id} align={isNumeric(column) ? "right" : "left"}>
                          {extCellText(column, pick(row, column.field), enumLabel)}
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
