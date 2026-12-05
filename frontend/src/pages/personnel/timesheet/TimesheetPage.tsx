import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiDownload, apiGet, apiRequest } from "../../../api/client";
import { EmptyState } from "../../../components/EmptyState";
import { ErrorState } from "../../../components/ErrorState";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { PageHeader } from "../../../components/PageHeader";
import { formatDate, QueryState, useBranches, useCan } from "../../finance/common";
import { periodLabel, periodOptions } from "../payroll/payrollModel";
import { FieldGrid } from "../../../components/FieldGrid";

export const TIMESHEET_CODES = [
  "WORKED",
  "ON_TRIP",
  "PAID_LEAVE",
  "UNPAID_LEAVE",
  "SICK",
  "ABSENT",
  "OFF",
] as const;
export type TimesheetCode = (typeof TIMESHEET_CODES)[number];

/** `TimesheetDayResponse`. */
export interface TimesheetDay {
  date: string;
  code: TimesheetCode | null;
  autoCode: TimesheetCode | null;
  manual: boolean;
  note: string | null;
  updatedBy: string | null;
  updatedAt: string | null;
}

/** `TimesheetRowResponse`. */
export interface TimesheetRow {
  driverId: string;
  driverCode: string;
  driverName: string;
  branchId: string;
  branchName: string;
  days: TimesheetDay[];
  totals: Partial<Record<TimesheetCode, number>>;
}

/** `TimesheetResponse`. */
export interface Timesheet {
  month: string;
  dayCount: number;
  rows: TimesheetRow[];
}

const K = "payroll.timesheet";
const MONTH_KEY = "ay";
const BRANCH_KEY = "isyeri";
const SEARCH_KEY = "q";

/** Kod → tema rengi (etiket her zaman kısa kod metni taşır; renk yalnız destek). */
const TONE: Record<TimesheetCode, string> = {
  WORKED: "success.main",
  ON_TRIP: "primary.main",
  PAID_LEAVE: "info.main",
  UNPAID_LEAVE: "warning.main",
  SICK: "warning.main",
  ABSENT: "error.main",
  OFF: "text.secondary",
};

function DayDialog({
  row,
  day,
  onClose,
}: {
  row: TimesheetRow;
  day: TimesheetDay;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const codeId = useId();
  const noteId = useId();
  const [code, setCode] = useState<TimesheetCode>(day.code ?? day.autoCode ?? "WORKED");
  const [note, setNote] = useState(day.note ?? "");
  const path = `/personnel/timesheet/${row.driverId}/${day.date}`;
  const done = () => {
    void client.invalidateQueries({ queryKey: ["personnel", "timesheet"] });
    onClose();
  };
  const save = useMutation({
    mutationFn: () => apiRequest("PUT", path, { code, note: note.trim() || null }),
    onSuccess: done,
  });
  const revert = useMutation({ mutationFn: () => apiRequest("DELETE", path), onSuccess: done });
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby={titleId}>
      <Box
        component="form"
        noValidate
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          save.mutate();
        }}
      >
        <DialogTitle id={titleId}>
          {t(`${K}.editTitle`, { name: row.driverName, date: formatDate(day.date) })}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {(save.isError || revert.isError) && <ErrorState error={save.error ?? revert.error} />}
            <Typography variant="body2" color="text.secondary">
              {day.autoCode
                ? t(`${K}.autoValue`, { code: t(`${K}.code.${day.autoCode}`) })
                : t(`${K}.autoNone`)}
            </Typography>
            <TextField
              select
              id={codeId}
              label={t(`${K}.dayCode`)}
              value={code}
              onChange={(event) => setCode(event.target.value as TimesheetCode)}
            >
              {TIMESHEET_CODES.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`${K}.short.${value}`)} · {t(`${K}.code.${value}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id={noteId}
              label={t(`${K}.note`)}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          {day.manual && (
            <Button type="button" loading={revert.isPending} onClick={() => revert.mutate()}>
              {t(`${K}.revert`)}
            </Button>
          )}
          <Button type="button" onClick={onClose}>
            {t(`${K}.cancel`)}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${K}.save`)}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/**
 * Aylık puantaj (K9, 9.10): satır sürücü, sütun gün. Seferde ve izinli günler kayıtlardan otomatik
 * gelir; PERSONNEL_EDIT ile hücre elle değiştirilir (iz sürücü kartı günlüğünde). Süzgeç: ay, iş
 * yeri, arama (adreste). Excel dökümü sunucudan (formül kaçışlı).
 */
export function TimesheetPage() {
  const { t } = useTranslation();
  const canEdit = useCan("PERSONNEL_EDIT");
  const [search, setSearch] = useSearchParams();
  const months = periodOptions();
  const month = search.get(MONTH_KEY) ?? months[0];
  const branchId = search.get(BRANCH_KEY) ?? "";
  const text = search.get(SEARCH_KEY) ?? "";
  const branches = useBranches();
  const [editing, setEditing] = useState<{ row: TimesheetRow; day: TimesheetDay } | null>(null);
  const [downloadError, setDownloadError] = useState<unknown>(null);
  const tableTitleId = useId();

  const setParam = (key: string, value: string | null) => {
    const next = new URLSearchParams(search);
    if (value) next.set(key, value);
    else next.delete(key);
    setSearch(next, { replace: true });
  };
  const query = new URLSearchParams({ month });
  if (branchId) query.set("branchId", branchId);
  if (text.trim()) query.set("search", text.trim());
  const sheet = useQuery({
    queryKey: ["personnel", "timesheet", month, branchId, text.trim()],
    queryFn: () => apiGet<Timesheet>(`/personnel/timesheet?${query}`),
    placeholderData: keepPreviousData,
  });
  const download = async () => {
    setDownloadError(null);
    try {
      const params = new URLSearchParams(query);
      params.set("format", "xlsx");
      await apiDownload(`/personnel/timesheet/export?${params}`, `puantaj-${month}.xlsx`);
    } catch (error) {
      setDownloadError(error);
    }
  };
  const data = sheet.data;
  const days = data ? Array.from({ length: data.dayCount }, (_, i) => i + 1) : [];

  return (
    <>
      <PageHeader
        title={t(`${K}.title`)}
        subtitle={t(`${K}.subtitle`)}
        module={t("nav.personnel")}
        actions={
          <Button variant="outlined" onClick={() => void download()}>
            {t(`${K}.exportExcel`)}
          </Button>
        }
      />
      <Stack spacing={2}>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          <TextField
            id="puantaj-ay"
            select
            size="small"
            label={t(`${K}.month`)}
            value={month}
            onChange={(event) => setParam(MONTH_KEY, event.target.value)}
            sx={{ minWidth: { sm: 200 } }}
          >
            {months.map((value) => (
              <MenuItem key={value} value={value}>
                {periodLabel(value)}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            id="puantaj-isyeri"
            select
            size="small"
            label={t(`${K}.branch`)}
            value={branchId}
            onChange={(event) => setParam(BRANCH_KEY, event.target.value || null)}
            sx={{ minWidth: { sm: 220 } }}
          >
            <MenuItem value="">{t(`${K}.allBranches`)}</MenuItem>
            {(branches.data ?? []).map((branch) => (
              <MenuItem key={branch.id} value={branch.id}>
                {branch.name}
              </MenuItem>
            ))}
          </TextField>
          <UrlSearchField
            id="puantaj-ara"
            urlKey={SEARCH_KEY}
            label={t(`${K}.search`)}
            helperText={t(`${K}.searchHint`)}
          />
        </Stack>
        <Typography variant="body2" color="text.secondary">
          {t(`${K}.legend`)}:{" "}
          {TIMESHEET_CODES.map(
            (code) => `${t(`${K}.short.${code}`)} ${t(`${K}.code.${code}`)}`,
          ).join(" · ")}
        </Typography>
        {!canEdit && <Alert severity="info">{t(`${K}.readOnly`)}</Alert>}
        {downloadError != null && <ErrorState error={downloadError} />}
        <Paper sx={{ p: 0 }}>
          <Typography id={tableTitleId} sx={{ px: 2, pt: 1.5 }} fontWeight={600}>
            {t(`${K}.tableLabel`)} · {periodLabel(month)}
          </Typography>
          <QueryState isPending={sheet.isPending} error={sheet.error} />
          {data && data.rows.length === 0 && (
            <EmptyState
              title={t(`${K}.empty`)}
              description={t(`${K}.emptyHint`)}
              action={
                <Button component={RouterLink} to="/fleet/drivers" variant="contained">
                  {t(`${K}.addDriver`)}
                </Button>
              }
            />
          )}
          {data && data.rows.length > 0 && (
            <TableContainer
              role="region"
              aria-labelledby={tableTitleId}
              tabIndex={0}
              sx={{ maxHeight: "70vh" }}
            >
              <Table size="small" stickyHeader aria-labelledby={tableTitleId}>
                <TableHead>
                  <TableRow>
                    <TableCell sx={{ minWidth: 160 }}>{t(`${K}.driver`)}</TableCell>
                    {days.map((day) => (
                      <TableCell key={day} align="center" sx={{ px: 0.5 }}>
                        {day}
                      </TableCell>
                    ))}
                    {TIMESHEET_CODES.map((code) => (
                      <TableCell key={code} align="center" sx={{ px: 0.5 }}>
                        <abbr title={t(`${K}.code.${code}`)}>{t(`${K}.short.${code}`)}</abbr>
                      </TableCell>
                    ))}
                  </TableRow>
                </TableHead>
                <TableBody>
                  {data.rows.map((row) => (
                    <TableRow key={row.driverId} hover>
                      <TableCell>
                        <Typography variant="body2" noWrap>
                          {row.driverName}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" noWrap>
                          {row.driverCode} · {row.branchName}
                        </Typography>
                      </TableCell>
                      {row.days.map((day) => {
                        const label = t(`${K}.cellLabel`, {
                          name: row.driverName,
                          date: formatDate(day.date),
                          code: day.code ? t(`${K}.code.${day.code}`) : t(`${K}.emptyCell`),
                        });
                        const content = day.code ? t(`${K}.short.${day.code}`) : "·";
                        return (
                          <TableCell
                            key={day.date}
                            align="center"
                            sx={{
                              px: 0.25,
                              color: day.code ? TONE[day.code] : "text.disabled",
                              fontWeight: day.manual ? 700 : 400,
                              textDecoration: day.manual ? "underline" : "none",
                            }}
                          >
                            {canEdit ? (
                              <Button
                                size="small"
                                aria-label={day.manual ? `${label} (${t(`${K}.manual`)})` : label}
                                onClick={() => setEditing({ row, day })}
                                sx={{
                                  minWidth: 28,
                                  px: 0.25,
                                  color: "inherit",
                                  fontWeight: "inherit",
                                }}
                              >
                                {content}
                              </Button>
                            ) : (
                              <span title={label}>{content}</span>
                            )}
                          </TableCell>
                        );
                      })}
                      {TIMESHEET_CODES.map((code) => (
                        <TableCell
                          key={code}
                          align="center"
                          sx={{ px: 0.5, fontVariantNumeric: "tabular-nums" }}
                        >
                          {row.totals[code] ?? 0}
                        </TableCell>
                      ))}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </Paper>
      </Stack>
      {editing && (
        <DayDialog row={editing.row} day={editing.day} onClose={() => setEditing(null)} />
      )}
    </>
  );
}
