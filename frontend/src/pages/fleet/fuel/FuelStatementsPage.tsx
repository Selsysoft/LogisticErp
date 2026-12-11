import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  IconButton,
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
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ClipboardEvent, useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { EmptyState } from "../../../components/EmptyState";
import { PageHeader } from "../../../components/PageHeader";
import { TOKENS } from "../../../theme";
import {
  formatAmount,
  formatDate,
  QueryState,
  today,
  useBranchOptions,
  useCan,
  useConfirm,
} from "../../finance/common";
import { useVehicleList } from "../vehicleApi";
import {
  FuelStation,
  FuelStatementLinePreview,
  FuelStatementPreview,
  FuelStatementSaved,
  FuelStatementSummary,
  useFuelStatements,
} from "./fuelApi";
import { StationAutocomplete } from "./StationAutocomplete";
import {
  emptyRow,
  isBlankRow,
  parseDecimal,
  parsePastedRows,
  rowsTotals,
  splitErrorDetails,
  StatementRow,
  toRequestLines,
} from "./statementRows";

const S = "fuel.statements";

/** Bir satırın sunucudan/istemciden gelen durumu (önizleme ya da kayıt hatası). */
interface RowState {
  error?: string;
  duplicate?: boolean;
  warnings?: string[];
  ok?: boolean;
}

function monthStart(iso: string) {
  return `${iso.slice(0, 8)}01`;
}

/** Plaka alanı: araç listesinden aranır, listede olmayan plaka da yazılabilir (freeSolo). */
function PlateInput({
  value,
  plates,
  label,
  error,
  onChange,
}: {
  value: string;
  plates: string[];
  label: string;
  error: boolean;
  onChange: (plate: string) => void;
}) {
  return (
    <Autocomplete
      freeSolo
      size="small"
      options={plates}
      inputValue={value}
      onInputChange={(_, next) => onChange(next.replace(/\s/g, "").toUpperCase())}
      sx={{ minWidth: 150 }}
      renderInput={(params) => (
        <TextField
          {...params}
          label={label}
          error={error}
          slotProps={{
            htmlInput: { ...params.inputProps, spellCheck: false, autoCapitalize: "characters" },
          }}
        />
      )}
    />
  );
}

function RowStatus({ state }: { state: RowState | undefined }) {
  const { t } = useTranslation();
  if (!state) return null;
  return (
    <Stack spacing={0.5} sx={{ alignItems: "flex-start" }}>
      {state.error && (
        <Typography variant="body2" color="error" role="alert">
          {state.error}
        </Typography>
      )}
      {state.duplicate && !state.error && (
        <Typography variant="body2" color="error" role="alert">
          {t(`${S}.duplicate`)}
        </Typography>
      )}
      {state.warnings?.map((warning) => (
        <Typography key={warning} variant="body2" color="text.secondary">
          {warning}
        </Typography>
      ))}
      {state.ok && <Chip size="small" color="success" variant="outlined" label={t(`${S}.rowOk`)} />}
    </Stack>
  );
}

/**
 * Yakıt ekstresi girişi (P7-F1, 7.22): istasyon + dönem + tablo. Excel'den kopyalanan sekme ayraçlı
 * satırlar tabloya yapıştırılır; önce önizlenir (satır hataları ve mükerrerler satırda görünür),
 * sonra kaydedilir. Kayıt tek ekstre + satır başına yakıt gideri + istasyon carisine alacak yazar.
 */
export function FuelStatementsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const tableId = useId();
  const { optionsFor } = useBranchOptions();
  const branchOptions = optionsFor();
  const vehicles = useVehicleList("");
  const plates = useMemo(() => (vehicles.data?.content ?? []).map((v) => v.plate), [vehicles.data]);

  const [station, setStation] = useState<FuelStation | null>(null);
  const [branchId, setBranchId] = useState("");
  const [from, setFrom] = useState(monthStart(today()));
  const [to, setTo] = useState(today());
  const [description, setDescription] = useState("");
  const [rows, setRows] = useState<StatementRow[]>(() => [emptyRow()]);
  const [states, setStates] = useState<Map<number, RowState>>(new Map());
  const [previewKey, setPreviewKey] = useState<string | null>(null);
  const [pastedCount, setPastedCount] = useState(0);
  const [formError, setFormError] = useState<string | null>(null);
  const [listError, setListError] = useState<string | null>(null);
  const [reversingId, setReversingId] = useState<string | null>(null);
  const [saved, setSaved] = useState<FuelStatementSaved | null>(null);
  const statements = useFuelStatements(station?.id);
  const confirm = useConfirm({
    title: t(`${S}.reverseTitle`),
    confirm: t(`${S}.reverseConfirm`),
    cancel: t("common.cancel"),
  });

  const effectiveBranch = branchId || (branchOptions.length === 1 ? branchOptions[0].value : "");
  const totals = rowsTotals(rows);
  const currency = "TRY";

  const body = () => ({
    stationId: station?.id,
    branchId: effectiveBranch,
    periodFrom: from,
    periodTo: to,
    description: description.trim() || null,
    currency,
    lines: toRequestLines(rows),
  });
  const signature = JSON.stringify(body());

  /** Alan değişince önizleme, yapıştırma bilgisi ve satır durumları geçersizleşir. */
  const touch = () => {
    setPreviewKey(null);
    setStates(new Map());
    setSaved(null);
    setPastedCount(0);
  };
  const updateRow = (key: string, patch: Partial<StatementRow>) => {
    touch();
    setRows((current) => current.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  };
  const removeRow = (key: string) => {
    touch();
    setRows((current) => current.filter((row) => row.key !== key));
  };

  const onPaste = (event: ClipboardEvent<HTMLElement>) => {
    const text = event.clipboardData.getData("text");
    if (!/[\t\r\n]/.test(text.trim())) return; // tek hücre: varsayılan yapıştırma
    const parsed = parsePastedRows(text);
    if (parsed.length === 0) return;
    event.preventDefault();
    touch();
    setRows((current) => [...current.filter((row) => !isBlankRow(row)), ...parsed]);
    setPastedCount(parsed.length);
  };

  const rowProblem = (row: StatementRow): boolean =>
    !row.plate.trim() ||
    !row.date ||
    !(parseDecimal(row.liters) > 0) ||
    Number.isNaN(parseDecimal(row.amount));

  const validateForm = (): string | null => {
    if (!station) return t(`${S}.stationRequired`);
    if (!effectiveBranch) return t(`${S}.branchRequired`);
    if (!from || !to) return t(`${S}.periodRequired`);
    if (rows.length === 0) return t(`${S}.rowsRequired`);
    return null;
  };

  const applyServerError = (error: unknown) => {
    if (error instanceof ApiError) {
      const byLine = splitErrorDetails(error.body.details ?? []);
      if (byLine.size > 0) {
        const next = new Map<number, RowState>();
        byLine.forEach((message, line) => {
          next.set(
            line,
            error.body.code === "FUEL_STATEMENT_DUPLICATE_LINE"
              ? { duplicate: true, warnings: [message] }
              : { error: message },
          );
        });
        setStates(next);
      }
    }
    setFormError(error instanceof Error ? error.message : String(error));
  };

  const preview = useMutation({
    mutationFn: () =>
      apiRequest<FuelStatementPreview>("POST", "/fleet/fuel-statements/preview", body()),
    onSuccess: (result) => {
      const next = new Map<number, RowState>();
      result.lines.forEach((line: FuelStatementLinePreview) => {
        next.set(line.lineNo, {
          error: line.error ?? undefined,
          duplicate: line.duplicate,
          warnings: line.warnings ?? [],
          ok: !line.error && !line.duplicate,
        });
      });
      setStates(next);
      setPreviewKey(result.valid ? signature : null);
      setFormError(result.valid ? null : t(`${S}.previewBad`));
    },
    onError: applyServerError,
  });
  const save = useMutation({
    mutationFn: () => apiRequest<FuelStatementSaved>("POST", "/fleet/fuel-statements", body()),
    onSuccess: (result) => {
      setSaved(result);
      setRows([emptyRow()]);
      setStates(new Map());
      setPreviewKey(null);
      setFormError(null);
      void client.invalidateQueries({ queryKey: ["fleet"] });
    },
    onError: applyServerError,
  });
  const reverse = useMutation({
    mutationFn: (id: string) => {
      setReversingId(id);
      setListError(null);
      return apiRequest<void>("POST", `/fleet/fuel-statements/${id}/reverse`, { date: today() });
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
    },
    onError: (error) => {
      setListError(error instanceof Error ? error.message : String(error));
    },
    onSettled: () => setReversingId(null),
  });

  const onPreview = () => {
    setSaved(null);
    const problem = validateForm();
    if (problem) {
      setFormError(problem);
      return;
    }
    const local = new Map<number, RowState>();
    rows.forEach((row, index) => {
      if (rowProblem(row)) local.set(index + 1, { error: t(`${S}.rowInvalid`) });
    });
    if (local.size > 0) {
      setStates(local);
      setFormError(t(`${S}.previewBad`));
      return;
    }
    setFormError(null);
    preview.mutate();
  };
  const onSave = () => {
    if (previewKey !== signature) {
      setFormError(t(`${S}.needPreview`));
      return;
    }
    save.mutate();
  };

  const canSave = previewKey === signature;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Paper
        sx={{
          p: 2,
          borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
        }}
      >
        <Stack spacing={2}>
          <Box
            sx={{
              display: "grid",
              gap: 2,
              gridTemplateColumns: { xs: "1fr", md: "2fr 1fr 1fr 1fr" },
            }}
          >
            <StationAutocomplete
              id="ekstre-istasyon"
              label={t(`${S}.station`)}
              required
              value={station}
              onChange={(next) => {
                touch();
                setStation(next);
              }}
            />
            <TextField
              select
              label={t(`${S}.branch`)}
              required
              value={effectiveBranch}
              onChange={(event) => {
                touch();
                setBranchId(event.target.value);
              }}
            >
              {branchOptions.map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </TextField>
            <DateField
              label={t(`${S}.periodFrom`)}
              required
              value={from}
              onChange={(iso) => {
                touch();
                setFrom(iso);
              }}
            />
            <DateField
              label={t(`${S}.periodTo`)}
              required
              value={to}
              onChange={(iso) => {
                touch();
                setTo(iso);
              }}
            />
          </Box>
          <TextField
            label={t(`${S}.description`)}
            value={description}
            onChange={(event) => {
              touch();
              setDescription(event.target.value);
            }}
            slotProps={{ htmlInput: { maxLength: 500 } }}
          />
          <Typography variant="body2" color="text.secondary">
            {t(`${S}.pasteHint`)}
          </Typography>

          <Typography variant="h6" component="h2" id={`${tableId}-title`}>
            {t(`${S}.tableLabel`)}
          </Typography>
          {rows.length === 0 ? (
            <EmptyState
              title={t(`${S}.empty`)}
              description={t(`${S}.emptyHint`)}
              action={
                <Button variant="contained" onClick={() => setRows([emptyRow()])}>
                  {t(`${S}.addRow`)}
                </Button>
              }
            />
          ) : (
            <TableContainer
              role="region"
              aria-labelledby={`${tableId}-title`}
              tabIndex={0}
              onPaste={onPaste}
            >
              <Table size="small" aria-labelledby={`${tableId}-title`}>
                <TableHead>
                  <TableRow>
                    <TableCell>{t(`${S}.col.no`)}</TableCell>
                    <TableCell>{t(`${S}.col.plate`)}</TableCell>
                    <TableCell>{t(`${S}.col.date`)}</TableCell>
                    <TableCell align="right">{t(`${S}.col.liters`)}</TableCell>
                    <TableCell align="right">{t(`${S}.col.amount`)}</TableCell>
                    <TableCell align="right">{t(`${S}.col.km`)}</TableCell>
                    <TableCell>{t(`${S}.col.receipt`)}</TableCell>
                    <TableCell>{t(`${S}.col.partial`)}</TableCell>
                    <TableCell>{t(`${S}.col.status`)}</TableCell>
                    <TableCell>{t(`${S}.col.actions`)}</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.map((row, index) => {
                    const n = index + 1;
                    const state = states.get(n);
                    const bad = !!state?.error || !!state?.duplicate;
                    return (
                      <TableRow key={row.key} data-testid={`ekstre-satir-${n}`}>
                        <TableCell>{n}</TableCell>
                        <TableCell>
                          <PlateInput
                            value={row.plate}
                            plates={plates}
                            label={`${t(`${S}.col.plate`)} ${n}`}
                            error={bad}
                            onChange={(plate) => updateRow(row.key, { plate })}
                          />
                        </TableCell>
                        <TableCell sx={{ minWidth: 170 }}>
                          <DateField
                            size="small"
                            label={`${t(`${S}.col.date`)} ${n}`}
                            value={row.date}
                            error={bad}
                            onChange={(iso) => updateRow(row.key, { date: iso })}
                          />
                        </TableCell>
                        <TableCell align="right">
                          <TextField
                            size="small"
                            label={`${t(`${S}.col.liters`)} ${n}`}
                            value={row.liters}
                            error={bad}
                            onChange={(event) => updateRow(row.key, { liters: event.target.value })}
                            slotProps={{ htmlInput: { inputMode: "decimal" } }}
                            sx={{ width: 110 }}
                          />
                        </TableCell>
                        <TableCell align="right">
                          <TextField
                            size="small"
                            label={`${t(`${S}.col.amount`)} ${n}`}
                            value={row.amount}
                            error={bad}
                            onChange={(event) => updateRow(row.key, { amount: event.target.value })}
                            slotProps={{ htmlInput: { inputMode: "decimal" } }}
                            sx={{ width: 120 }}
                          />
                        </TableCell>
                        <TableCell align="right">
                          <TextField
                            size="small"
                            label={`${t(`${S}.col.km`)} ${n}`}
                            value={row.odometerKm}
                            onChange={(event) =>
                              updateRow(row.key, { odometerKm: event.target.value })
                            }
                            slotProps={{ htmlInput: { inputMode: "decimal" } }}
                            sx={{ width: 110 }}
                          />
                        </TableCell>
                        <TableCell>
                          <TextField
                            size="small"
                            label={`${t(`${S}.col.receipt`)} ${n}`}
                            value={row.receiptNo}
                            onChange={(event) =>
                              updateRow(row.key, { receiptNo: event.target.value })
                            }
                            slotProps={{ htmlInput: { maxLength: 50 } }}
                            sx={{ width: 120 }}
                          />
                        </TableCell>
                        <TableCell>
                          <Checkbox
                            checked={row.partialFill}
                            onChange={(event) =>
                              updateRow(row.key, { partialFill: event.target.checked })
                            }
                            slotProps={{
                              input: { "aria-label": `${t(`${S}.col.partial`)} ${n}` },
                            }}
                          />
                        </TableCell>
                        <TableCell sx={{ minWidth: 180 }}>
                          <RowStatus state={state} />
                        </TableCell>
                        <TableCell>
                          <IconButton
                            aria-label={t(`${S}.removeRow`, { n })}
                            onClick={() => removeRow(row.key)}
                          >
                            <DeleteOutlineIcon />
                          </IconButton>
                        </TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
            </TableContainer>
          )}

          <Stack
            direction="row"
            useFlexGap
            spacing={1}
            sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}
          >
            <Button
              variant="outlined"
              onClick={() => {
                touch();
                setRows((current) => [...current, emptyRow()]);
              }}
            >
              {t(`${S}.addRow`)}
            </Button>
            <Typography
              variant="subtitle1"
              component="p"
              data-testid="ekstre-toplam"
              sx={{ fontVariantNumeric: "tabular-nums", fontWeight: 600 }}
            >
              {t(`${S}.totals`)}:{" "}
              {t(`${S}.totalLine`, {
                lines: rows.length,
                liters: formatAmount(totals.liters),
                amount: formatAmount(totals.amount),
                currency,
              })}
            </Typography>
          </Stack>

          <Box role="status">
            {pastedCount > 0 && !saved && (
              <Typography variant="body2" color="text.secondary">
                {t(`${S}.pasted`, { count: pastedCount })}
              </Typography>
            )}
            {canSave && !formError && (
              <Alert severity="success" icon={false}>
                {t(`${S}.previewOk`)}
              </Alert>
            )}
            {saved && (
              <Alert severity="success">
                {t(`${S}.saved`, {
                  count: saved.lineCount,
                  amount: formatAmount(saved.totalAmount),
                  currency: saved.currency,
                })}
                {saved.warnings.length > 0 && (
                  <Box component="ul" sx={{ m: 0, pl: 2 }}>
                    {saved.warnings.map((warning) => (
                      <li key={warning}>{warning}</li>
                    ))}
                  </Box>
                )}
              </Alert>
            )}
          </Box>
          {formError && <Alert severity="error">{formError}</Alert>}

          {canEdit && (
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
              <Button
                variant="outlined"
                onClick={onPreview}
                disabled={preview.isPending || save.isPending}
              >
                {t(`${S}.preview`)}
              </Button>
              <Button
                variant="contained"
                onClick={onSave}
                disabled={save.isPending || preview.isPending}
              >
                {t(`${S}.save`)}
              </Button>
            </Stack>
          )}
        </Stack>
      </Paper>

      <Paper variant="outlined" sx={{ p: 3, mt: 3 }}>
        <Typography variant="h6" component="h2" sx={{ mb: 2 }}>
          {t(`${S}.listTitle`)}
        </Typography>
        <QueryState isPending={statements.isPending} error={statements.error ?? vehicles.error} />
        {listError && (
          <Alert severity="error" sx={{ mb: 2 }}>
            {listError}
          </Alert>
        )}
        {statements.data && statements.data.content.length === 0 ? (
          <Typography variant="body2" color="text.secondary">
            {t(`${S}.listEmpty`)}
          </Typography>
        ) : (
          <TableContainer>
            <Table size="small" aria-label={t(`${S}.listTitle`)}>
              <TableHead>
                <TableRow>
                  <TableCell>{t(`${S}.station`)}</TableCell>
                  <TableCell>{t(`${S}.period`)}</TableCell>
                  <TableCell align="right">{t(`${S}.lineCount`)}</TableCell>
                  <TableCell align="right">{t(`${S}.col.liters`)}</TableCell>
                  <TableCell align="right">{t(`${S}.col.amount`)}</TableCell>
                  <TableCell>{t(`${S}.description`)}</TableCell>
                  {canEdit && <TableCell>{t(`${S}.col.actions`)}</TableCell>}
                </TableRow>
              </TableHead>
              <TableBody>
                {(statements.data?.content ?? []).map((item: FuelStatementSummary) => (
                  <TableRow key={item.id}>
                    <TableCell>{item.stationName ?? "—"}</TableCell>
                    <TableCell>
                      {formatDate(item.periodFrom)} – {formatDate(item.periodTo)}
                    </TableCell>
                    <TableCell align="right">{item.lineCount}</TableCell>
                    <TableCell align="right">{formatAmount(item.totalLiters)} L</TableCell>
                    <TableCell align="right">
                      {item.totalAmount === null
                        ? "—"
                        : `${formatAmount(item.totalAmount)} ${item.currency}`}
                    </TableCell>
                    <TableCell>{item.description ?? "—"}</TableCell>
                    {canEdit && (
                      <TableCell>
                        <Button
                          size="small"
                          color="error"
                          disabled={reverse.isPending}
                          onClick={async () => {
                            if (await confirm.ask(t(`${S}.reverseBody`))) {
                              reverse.mutate(item.id);
                            }
                          }}
                        >
                          {reversingId === item.id ? t("common.loading") : t(`${S}.reverse`)}
                        </Button>
                      </TableCell>
                    )}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        )}
      </Paper>
      {confirm.dialog}
    </>
  );
}
