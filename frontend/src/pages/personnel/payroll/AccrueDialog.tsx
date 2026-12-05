import {
  Alert,
  Box,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery } from "@tanstack/react-query";
import { FormEvent, useId, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { formatAmount, QueryState } from "../../finance/common";
import { Page } from "../../finance/types";
import { needsAccrual, PayrollRow, periodLabel, periodOptions } from "./payrollModel";
import { FieldGrid } from "../../../components/FieldGrid";

/** Tahakkuk önizlemesi için maaş tanımı satırının kullanılan alt kümesi. */
interface DefinitionAmounts {
  personnelId: string;
  officialNet: number | null;
  cashNet: number | null;
}

/** Tanım listesi tek sayfada (önizleme toplamı için; sunucu tahakkukta dönem tanımını kullanır). */
const DEFINITIONS_SIZE = 500;

export function payrollListQuery(period: string, search = "") {
  const params = new URLSearchParams({ period });
  if (search) params.set("search", search);
  return {
    queryKey: ["personnel", "payroll", period, search],
    queryFn: () => apiGet<PayrollRow[]>(`/personnel/payroll?${params}`),
  };
}

/**
 * "Maaş hesapla" (ZTO PersonnelSalary/CreateBulk akışı, görünüm MUI): dönem seçimi → hesaplanmamış
 * personel satırlarında seçim kutuları + "Tümünü seç" → seçim sayısı ve Ana/Ek ödeme toplamı anında
 * → "Gönder" (`POST /personnel/payroll/accruals`). Brüt/SGK/vergi hesabı yoktur; tutarlar maaş
 * tanımındaki iki net tutardır. Gönderim sürerken düğme kilitlidir (çift gönderim tek istek).
 */
export function AccrueDialog({
  open,
  initialPeriod,
  onClose,
  onDone,
}: {
  open: boolean;
  initialPeriod: string;
  onClose: () => void;
  onDone: (period: string, count: number) => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const periodId = useId();
  const [period, setPeriod] = useState(initialPeriod);
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [noneSelected, setNoneSelected] = useState(false);
  const sending = useRef(false);

  const list = useQuery({ ...payrollListQuery(period), enabled: open });
  const definitions = useQuery({
    queryKey: ["personnel", "salary-definitions", "accrue-preview"],
    queryFn: () =>
      apiGet<Page<DefinitionAmounts>>(
        `/personnel/salary-definitions?page=0&size=${DEFINITIONS_SIZE}&sort=fullName,asc`,
      ),
    enabled: open,
  });
  const amounts = useMemo(
    () => new Map((definitions.data?.content ?? []).map((row) => [row.personnelId, row])),
    [definitions.data],
  );
  const definitionOf = (id: string) => {
    const row = amounts.get(id);
    return row && (row.officialNet !== null || row.cashNet !== null) ? row : null;
  };
  const candidates = (list.data ?? []).filter(needsAccrual);
  const selectable = candidates.filter((row) => definitionOf(row.personnelId) !== null);
  const chosen = selectable.filter((row) => selected.has(row.personnelId));
  const totalOfficial = chosen.reduce(
    (sum, row) => sum + Number(definitionOf(row.personnelId)?.officialNet ?? 0),
    0,
  );
  const totalCash = chosen.reduce(
    (sum, row) => sum + Number(definitionOf(row.personnelId)?.cashNet ?? 0),
    0,
  );
  const allChecked = selectable.length > 0 && chosen.length === selectable.length;

  const accrue = useMutation({
    mutationFn: (body: { period: string; personnelIds: string[] }) =>
      apiRequest<unknown[]>("POST", "/personnel/payroll/accruals", body),
    onSuccess: (_, body) => onDone(body.period, body.personnelIds.length),
    onSettled: () => {
      sending.current = false;
    },
  });

  const toggle = (id: string) => {
    setNoneSelected(false);
    setSelected((current) => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };
  const toggleAll = () => {
    setNoneSelected(false);
    setSelected(allChecked ? new Set() : new Set(selectable.map((row) => row.personnelId)));
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (sending.current) return;
    if (chosen.length === 0) {
      setNoneSelected(true);
      return;
    }
    sending.current = true;
    accrue.mutate({ period, personnelIds: chosen.map((row) => row.personnelId) });
  };
  const money = (value: number | null | undefined) =>
    value === null || value === undefined ? "—" : formatAmount(value);

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="md" aria-labelledby={titleId}>
      <form onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>{t("payroll.accrue.title")}</DialogTitle>
        <DialogContent dividers>
          <FieldGrid>
            <TextField
              id={periodId}
              select
              size="small"
              label={t("payroll.period")}
              value={period}
              onChange={(event) => {
                setPeriod(event.target.value);
                setSelected(new Set());
              }}
              SelectProps={{ native: true }}
              sx={{ maxWidth: 240 }}
            >
              {periodOptions().map((value) => (
                <option key={value} value={value}>
                  {periodLabel(value)}
                </option>
              ))}
            </TextField>
            <QueryState
              isPending={list.isPending || definitions.isPending}
              error={list.error ?? definitions.error}
            />
            {list.data && definitions.data && candidates.length === 0 && (
              <Alert severity="info">{t("payroll.accrue.allDone")}</Alert>
            )}
            {list.data && definitions.data && candidates.length > 0 && (
              <>
                <FormControlLabel
                  control={
                    <Checkbox
                      checked={allChecked}
                      indeterminate={chosen.length > 0 && !allChecked}
                      onChange={toggleAll}
                      disabled={selectable.length === 0}
                    />
                  }
                  label={t("payroll.accrue.selectAll")}
                />
                <TableContainer
                  role="region"
                  aria-labelledby={titleId}
                  tabIndex={0}
                  sx={{ maxHeight: (theme) => theme.spacing(45) }}
                >
                  <Table size="small" stickyHeader aria-labelledby={titleId}>
                    <TableHead>
                      <TableRow>
                        <TableCell padding="checkbox" />
                        <TableCell data-column-id="person">{t("payroll.columns.person")}</TableCell>
                        <TableCell data-column-id="official" align="right">
                          {t("payroll.columns.official")}
                        </TableCell>
                        <TableCell data-column-id="cash" align="right">
                          {t("payroll.columns.cash")}
                        </TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {candidates.map((row) => {
                        const definition = definitionOf(row.personnelId);
                        return (
                          <TableRow key={row.personnelId} hover>
                            <TableCell padding="checkbox">
                              <Checkbox
                                checked={selected.has(row.personnelId) && definition !== null}
                                disabled={definition === null}
                                onChange={() => toggle(row.personnelId)}
                                inputProps={{
                                  "aria-label": t("payroll.accrue.selectFor", {
                                    name: row.fullName,
                                  }),
                                }}
                              />
                            </TableCell>
                            <TableCell>
                              {row.fullName}
                              {row.position && (
                                <Typography
                                  variant="caption"
                                  color="text.secondary"
                                  display="block"
                                >
                                  {row.position}
                                </Typography>
                              )}
                              {definition === null && (
                                <Typography variant="caption" color="warning.main" display="block">
                                  {t("payroll.accrue.noDefinition")}
                                </Typography>
                              )}
                            </TableCell>
                            <TableCell align="right">{money(definition?.officialNet)}</TableCell>
                            <TableCell align="right">{money(definition?.cashNet)}</TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>
                {selectable.length < candidates.length && (
                  <Typography variant="body2" color="text.secondary">
                    {t("payroll.accrue.missingHint")}{" "}
                    <RouterLink to="/personnel/salary">
                      {t("payroll.accrue.toDefinitions")}
                    </RouterLink>
                  </Typography>
                )}
              </>
            )}
            <Box
              role="status"
              sx={{
                display: "grid",
                gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(4, auto)" },
                gap: 1,
                justifyContent: "start",
                columnGap: 3,
              }}
            >
              <Typography fontWeight={600}>
                {t("payroll.accrue.selected", { count: chosen.length })}
              </Typography>
              <Typography>
                {t("payroll.accrue.totalOfficial")}:{" "}
                <Box component="span" data-testid="accrue-total-official" fontWeight={600}>
                  {formatAmount(totalOfficial)}
                </Box>
              </Typography>
              <Typography>
                {t("payroll.accrue.totalCash")}:{" "}
                <Box component="span" data-testid="accrue-total-cash" fontWeight={600}>
                  {formatAmount(totalCash)}
                </Box>
              </Typography>
              <Typography>
                {t("payroll.accrue.total")}:{" "}
                <Box component="span" data-testid="accrue-total" fontWeight={600}>
                  {formatAmount(totalOfficial + totalCash)}
                </Box>
              </Typography>
            </Box>
            {noneSelected && <Alert severity="warning">{t("payroll.accrue.noneSelected")}</Alert>}
            {accrue.error && <ErrorState error={accrue.error} />}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("payroll.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={accrue.isPending}>
            {t("payroll.accrue.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
