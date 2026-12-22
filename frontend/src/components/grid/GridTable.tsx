import ArrowDownwardIcon from "@mui/icons-material/ArrowDownward";
import ArrowUpwardIcon from "@mui/icons-material/ArrowUpward";
import FilterListIcon from "@mui/icons-material/FilterList";
import KeyboardArrowDownIcon from "@mui/icons-material/KeyboardArrowDown";
import KeyboardArrowUpIcon from "@mui/icons-material/KeyboardArrowUp";
import ViewColumnIcon from "@mui/icons-material/ViewColumn";
import {
  Box,
  Button,
  Checkbox,
  FormControlLabel,
  IconButton,
  Popover,
  Stack,
  TableBody,
  TableCell,
  TableFooter,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { Fragment, ReactNode, useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import type { ExportCell } from "../../zto/export/cells";
import { EmptyState } from "../EmptyState";
import { ErrorState } from "../ErrorState";
import { TableSurface } from "../TableSurface";
import { GridPrefs, loadGridPrefs, resolveColumnOrder, saveGridPrefs } from "./gridPrefs";

/** Ortak ızgara sütunu (P11-F1, R.1). `id` kararlıdır (05 §5); tercih bu kimlikle saklanır. */
export interface GridColumn<T> {
  id: string;
  header: string;
  align?: "left" | "right";
  /** Hücre metni: gösterim (render yoksa), başlık süzgeci ve Excel (exportValue yoksa). */
  text: (row: T) => string;
  render?: (row: T) => ReactNode;
  /** Excel'e yazılan ham değer (sayı/tarih); verilmezse `text`. */
  exportValue?: (row: T) => ExportCell;
  /** Toplam satırı hücresi; süzülmüş satırlarla çağrılır. */
  total?: (rows: T[]) => string;
  /** Başlık süzgeci (varsayılan açık). */
  filterable?: boolean;
}

const needleOf = (value: string) => value.trim().toLocaleLowerCase("tr");

/** Sütun başlığı süzgecinden geçen satırlar (Türkçe küçük harf, "içerir"). */
export function applyColumnFilters<T>(
  rows: T[],
  columns: GridColumn<T>[],
  filters: Record<string, string>,
): T[] {
  const active = columns
    .map((column) => ({ column, needle: needleOf(filters[column.id] ?? "") }))
    .filter((item) => item.needle);
  if (active.length === 0) return rows;
  return rows.filter((row) =>
    active.every(({ column, needle }) => column.text(row).toLocaleLowerCase("tr").includes(needle)),
  );
}

async function exportVisible<T>(title: string, columns: GridColumn<T>[], rows: T[]) {
  const { exportExcel } = await import("../../zto/export/excel");
  await exportExcel({
    title,
    fileName: title,
    sheetName: title,
    headers: columns.map((column) => column.header),
    rows: rows.map((row) =>
      columns.map((column) => (column.exportValue ? column.exportValue(row) : column.text(row))),
    ),
  });
}

/**
 * Ortak ızgara (P11-F1, R.1): `TableSurface` üstüne sütun gizle/sırala (localStorage'da kalıcı),
 * sütun başlığı süzgeci, toplam satırı ve "görünenleri Excel'e aktar". Tüm yetenekler isteğe
 * bağlıdır: `storageKey` yoksa tercih yalnız oturumda, `totalsLabel` yoksa toplam satırı yok,
 * `exportTitle` yoksa Excel düğmesi yok. ZTO finans ekranlarında kullanılmaz.
 */
export function GridTable<T>({
  labelledBy,
  columns,
  rows,
  rowKey,
  storageKey,
  totalsLabel,
  exportTitle,
  stickyHeader = true,
  maxHeight = 560,
  size = "small",
  expand,
}: {
  labelledBy: string;
  columns: GridColumn<T>[];
  rows: T[];
  rowKey: (row: T, index: number) => string;
  storageKey?: string;
  totalsLabel?: (count: number) => string;
  exportTitle?: string;
  stickyHeader?: boolean;
  maxHeight?: number | string;
  size?: "small" | "medium";
  /** Açılır satır (D27-D): satır başına aç/kapa düğmesi; `render` null ise düğme çizilmez. */
  expand?: { label: (row: T) => string; render: (row: T) => ReactNode | null };
}) {
  const { t } = useTranslation();
  const baseId = useId();
  const [open, setOpen] = useState<Set<string>>(() => new Set());
  const [prefs, setPrefsState] = useState<GridPrefs | null>(() =>
    storageKey ? loadGridPrefs(storageKey) : null,
  );
  const [filters, setFilters] = useState<Record<string, string>>({});
  const [columnsAnchor, setColumnsAnchor] = useState<HTMLElement | null>(null);
  const [filterAnchor, setFilterAnchor] = useState<{ el: HTMLElement; id: string } | null>(null);
  const [exportError, setExportError] = useState<unknown>(null);
  const [exporting, setExporting] = useState(false);

  const ids = columns.map((column) => column.id);
  const order = resolveColumnOrder(ids, prefs?.order);
  const hidden = new Set((prefs?.hidden ?? []).filter((id) => ids.includes(id)));
  const byId = new Map(columns.map((column) => [column.id, column]));
  const ordered = order.map((id) => byId.get(id)!);
  const visible = ordered.filter((column) => !hidden.has(column.id));

  const setPrefs = (next: GridPrefs | null) => {
    setPrefsState(next);
    if (storageKey) saveGridPrefs(storageKey, next);
  };
  const toggle = (id: string) => {
    const nextHidden = hidden.has(id) ? [...hidden].filter((item) => item !== id) : [...hidden, id];
    setPrefs({ order, hidden: nextHidden });
  };
  const move = (id: string, delta: -1 | 1) => {
    const index = order.indexOf(id);
    const target = index + delta;
    if (target < 0 || target >= order.length) return;
    const next = [...order];
    [next[index], next[target]] = [next[target], next[index]];
    setPrefs({ order: next, hidden: [...hidden] });
  };

  const filtered = useMemo(
    () => applyColumnFilters(rows, columns, filters),
    [rows, columns, filters],
  );
  const filterActive = Object.values(filters).some((value) => needleOf(value));
  const filterColumn = filterAnchor ? byId.get(filterAnchor.id) : undefined;
  const columnsTitleId = `${baseId}-columns`;

  const runExport = async () => {
    setExportError(null);
    setExporting(true);
    try {
      await exportVisible(exportTitle ?? "rapor", visible, filtered);
    } catch (error) {
      setExportError(error);
    } finally {
      setExporting(false);
    }
  };

  const toolbar = (
    <>
      <Button
        variant="outlined"
        startIcon={<ViewColumnIcon />}
        aria-haspopup="dialog"
        aria-expanded={columnsAnchor ? "true" : "false"}
        onClick={(event) => setColumnsAnchor(event.currentTarget)}
      >
        {t("reports.grid.columns")}
      </Button>
      {exportTitle && (
        <Button
          variant="outlined"
          disabled={exporting || filtered.length === 0}
          onClick={() => void runExport()}
        >
          {t("reports.grid.exportVisible")}
        </Button>
      )}
    </>
  );

  return (
    <>
      {exportError !== null && <ErrorState error={exportError} />}
      <Popover
        open={!!columnsAnchor}
        anchorEl={columnsAnchor}
        onClose={() => setColumnsAnchor(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
        slotProps={{
          paper: { role: "dialog", "aria-labelledby": columnsTitleId, sx: { p: 1.5 } },
        }}
      >
        <Typography id={columnsTitleId} variant="subtitle2" component="h3" sx={{ mb: 1 }}>
          {t("reports.grid.columns")}
        </Typography>
        <Stack component="ul" sx={{ listStyle: "none", m: 0, p: 0 }}>
          {ordered.map((column, index) => {
            const checked = !hidden.has(column.id);
            return (
              <Stack
                component="li"
                key={column.id}
                direction="row"
                sx={{ alignItems: "center", justifyContent: "space-between", gap: 1 }}
              >
                <FormControlLabel
                  control={
                    <Checkbox
                      size="small"
                      checked={checked}
                      disabled={checked && visible.length === 1}
                      onChange={() => toggle(column.id)}
                    />
                  }
                  label={column.header}
                />
                <Box sx={{ whiteSpace: "nowrap" }}>
                  <IconButton
                    size="small"
                    aria-label={t("reports.grid.moveUp", { column: column.header })}
                    disabled={index === 0}
                    onClick={() => move(column.id, -1)}
                  >
                    <ArrowUpwardIcon fontSize="small" aria-hidden />
                  </IconButton>
                  <IconButton
                    size="small"
                    aria-label={t("reports.grid.moveDown", { column: column.header })}
                    disabled={index === ordered.length - 1}
                    onClick={() => move(column.id, 1)}
                  >
                    <ArrowDownwardIcon fontSize="small" aria-hidden />
                  </IconButton>
                </Box>
              </Stack>
            );
          })}
        </Stack>
        <Button size="small" onClick={() => setPrefs(null)} sx={{ mt: 1 }}>
          {t("reports.grid.reset")}
        </Button>
      </Popover>
      <Popover
        open={!!filterAnchor}
        anchorEl={filterAnchor?.el}
        onClose={() => setFilterAnchor(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "left" }}
        slotProps={{ paper: { sx: { p: 1.5 } } }}
      >
        {filterColumn && (
          <TextField
            size="small"
            autoFocus
            label={t("reports.grid.contains", { column: filterColumn.header })}
            value={filters[filterColumn.id] ?? ""}
            onChange={(event) =>
              setFilters((previous) => ({ ...previous, [filterColumn.id]: event.target.value }))
            }
          />
        )}
      </Popover>
      <Box
        sx={{
          "& .MuiTableCell-head": { fontSize: 11.5, px: 1.25 },
          "& .MuiTableCell-body, & .MuiTableCell-footer": {
            fontSize: 12.5,
            px: 1.25,
            fontVariantNumeric: "tabular-nums",
          },
        }}
      >
        {filtered.length === 0 ? (
          <>
            <TableSurface labelledBy={labelledBy} size={size} toolbar={toolbar}>
              <TableHead>
                <TableRow>{visible.map((column) => headerCell(column))}</TableRow>
              </TableHead>
            </TableSurface>
            <EmptyState
              title={t("reports.grid.noMatch")}
              action={
                filterActive ? (
                  <Button variant="outlined" onClick={() => setFilters({})}>
                    {t("reports.grid.clearFilters")}
                  </Button>
                ) : undefined
              }
            />
          </>
        ) : (
          <TableSurface
            labelledBy={labelledBy}
            size={size}
            stickyHeader={stickyHeader}
            maxHeight={maxHeight}
            toolbar={toolbar}
          >
            <TableHead>
              <TableRow>
                {expand && <TableCell padding="checkbox" aria-label={t("reports.grid.detail")} />}
                {visible.map((column) => headerCell(column))}
              </TableRow>
            </TableHead>
            <TableBody>
              {filtered.map((row, rowIndex) => {
                const key = rowKey(row, rowIndex);
                const detail = expand ? expand.render(row) : null;
                const expanded = open.has(key);
                return (
                  <Fragment key={key}>
                    <TableRow>
                      {expand && (
                        <TableCell padding="checkbox">
                          {detail !== null && (
                            <IconButton
                              size="small"
                              aria-expanded={expanded}
                              aria-label={expand.label(row)}
                              onClick={() =>
                                setOpen((previous) => {
                                  const next = new Set(previous);
                                  if (next.has(key)) next.delete(key);
                                  else next.add(key);
                                  return next;
                                })
                              }
                            >
                              {expanded ? (
                                <KeyboardArrowUpIcon fontSize="small" aria-hidden />
                              ) : (
                                <KeyboardArrowDownIcon fontSize="small" aria-hidden />
                              )}
                            </IconButton>
                          )}
                        </TableCell>
                      )}
                      {visible.map((column) => (
                        <TableCell key={column.id} align={column.align ?? "left"}>
                          {column.render ? column.render(row) : column.text(row)}
                        </TableCell>
                      ))}
                    </TableRow>
                    {expand && detail !== null && expanded && (
                      <TableRow data-testid="grid-detail">
                        <TableCell colSpan={visible.length + 1}>{detail}</TableCell>
                      </TableRow>
                    )}
                  </Fragment>
                );
              })}
            </TableBody>
            {totalsLabel && (
              <TableFooter>
                <TableRow data-testid="report-totals">
                  {expand && <TableCell padding="checkbox" />}
                  {visible.map((column, index) => (
                    <TableCell
                      key={column.id}
                      align={column.align ?? "left"}
                      sx={{ fontWeight: 700 }}
                    >
                      {index === 0
                        ? totalsLabel(filtered.length)
                        : column.total
                          ? column.total(filtered)
                          : ""}
                    </TableCell>
                  ))}
                </TableRow>
              </TableFooter>
            )}
          </TableSurface>
        )}
      </Box>
    </>
  );

  function headerCell(column: GridColumn<T>) {
    const active = !!needleOf(filters[column.id] ?? "");
    return (
      <TableCell
        key={column.id}
        data-column-id={column.id}
        align={column.align ?? "left"}
        aria-label={column.header}
      >
        <Stack
          direction="row"
          sx={{
            alignItems: "center",
            gap: 0.5,
            justifyContent: column.align === "right" ? "flex-end" : "flex-start",
          }}
        >
          <span>{column.header}</span>
          {column.filterable !== false && (
            <IconButton
              size="small"
              color={active ? "primary" : "default"}
              aria-label={t("reports.grid.filterColumn", { column: column.header })}
              aria-pressed={active}
              onClick={(event) => setFilterAnchor({ el: event.currentTarget, id: column.id })}
            >
              <FilterListIcon fontSize="small" aria-hidden />
            </IconButton>
          )}
        </Stack>
      </TableCell>
    );
  }
}
