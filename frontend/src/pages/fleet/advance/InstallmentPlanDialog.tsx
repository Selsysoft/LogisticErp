import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { Column, DataTable, formatAmount, QueryState, today } from "../../finance/common";
import { FieldGrid } from "../../../components/FieldGrid";

/** `InstallmentResponse`. */
export interface Installment {
  seqNo: number;
  period: string;
  amount: string | number | null;
  covered: string | number | null;
  state: "PAID" | "PARTIAL" | "OPEN";
  settled: boolean;
}

/** `InstallmentPlanResponse`; mali izni olmayana tutarlar boştur. */
export interface InstallmentPlan {
  advanceId: string;
  requestNo: string;
  amount: string | number | null;
  currency: string;
  used: string | number | null;
  open: string | number | null;
  installments: Installment[];
}

const PERIOD = /^\d{4}-(0[1-9]|1[0-2])$/;
const K = "payroll.installments";

const thisMonth = () => today().slice(0, 7);
const money = (value: string | number | null, currency: string) =>
  value == null ? "—" : `${formatAmount(value)} ${currency}`;

/**
 * Taksitli avans planı (K9, 9.19): avans kartındaki "Taksit planı" eylemi. Plan yalnız maaş
 * mahsubunun sırasını/tutarını belirler (defter yazmaz); kalan tutar taksitlere bölünür, plan
 * değişikliğinde ve erken kapamada mahsup edilmiş kısım korunur.
 */
export function InstallmentPlanDialog({
  advanceId,
  requestNo,
  canEdit,
  onClose,
}: {
  advanceId: string;
  requestNo: string;
  canEdit: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const ids = { start: useId(), count: useId(), close: useId() };
  const key = ["fleet", "advance-installments", advanceId];
  const plan = useQuery({
    queryKey: key,
    queryFn: () => apiGet<InstallmentPlan>(`/fleet/advance-requests/${advanceId}/installments`),
  });
  const [start, setStart] = useState(thisMonth);
  const [countText, setCountText] = useState("3");
  const [closePeriod, setClosePeriod] = useState(thisMonth);
  const [touched, setTouched] = useState(false);
  const [done, setDone] = useState(false);

  const count = Number(countText);
  const startError = touched && !PERIOD.test(start);
  const countError = touched && !(Number.isInteger(count) && count >= 1 && count <= 60);

  const save = useMutation({
    mutationFn: (body: { mode: "plan" | "close" }) =>
      body.mode === "plan"
        ? apiRequest<InstallmentPlan>("PUT", `/fleet/advance-requests/${advanceId}/installments`, {
            startPeriod: start,
            count,
          })
        : apiRequest<InstallmentPlan>(
            "POST",
            `/fleet/advance-requests/${advanceId}/installments/close-early`,
            { period: closePeriod },
          ),
    onSuccess: (saved) => {
      client.setQueryData(key, saved);
      void client.invalidateQueries({ queryKey: ["personnel", "payroll"] });
      setDone(true);
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    setDone(false);
    if (!PERIOD.test(start) || !(Number.isInteger(count) && count >= 1 && count <= 60)) return;
    save.mutate({ mode: "plan" });
  };

  const data = plan.data;
  const hasOpen = data != null && (data.open == null || Number(data.open) > 0);
  const columns: Column<Installment>[] = [
    { id: "seq", header: t(`${K}.seq`), render: (r) => r.seqNo },
    {
      id: "period",
      header: t(`${K}.period`),
      render: (r) => (r.settled ? `${r.period} · ${t(`${K}.settled`)}` : r.period),
    },
    {
      id: "amount",
      header: t(`${K}.amount`),
      align: "right",
      render: (r) => money(r.amount, data?.currency ?? ""),
    },
    {
      id: "covered",
      header: t(`${K}.covered`),
      align: "right",
      render: (r) => money(r.covered, data?.currency ?? ""),
    },
    { id: "state", header: t(`${K}.state`), render: (r) => t(`${K}.stateValue.${r.state}`) },
  ];

  return (
    <Dialog open fullWidth maxWidth="md" onClose={onClose} aria-labelledby={titleId}>
      <Box component="form" onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>{t(`${K}.title`, { no: requestNo })}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Typography variant="body2" color="text.secondary">
              {t(`${K}.intro`)}
            </Typography>
            <QueryState isPending={plan.isPending} error={plan.error} />
            {save.isError && <ErrorState error={save.error} />}
            {done && (
              <Alert severity="success" role="status">
                {t(`${K}.saved`)}
              </Alert>
            )}
            {data && (
              <>
                <Typography variant="body2">
                  {t(`${K}.summary`, {
                    amount: money(data.amount, data.currency),
                    used: money(data.used, data.currency),
                    open: money(data.open, data.currency),
                  })}
                </Typography>
                <Box role="region" aria-label={t(`${K}.tableLabel`)}>
                  <DataTable
                    rows={data.installments}
                    rowKey={(r) => String(r.seqNo)}
                    columns={columns}
                    empty={{ title: t(`${K}.empty`) }}
                  />
                </Box>
                {!hasOpen && <Alert severity="info">{t(`${K}.nothingOpen`)}</Alert>}
                {canEdit && hasOpen && (
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      id={ids.start}
                      label={t(`${K}.startPeriod`)}
                      value={start}
                      required
                      error={startError}
                      helperText={startError ? t(`${K}.invalidPeriod`) : "YYYY-AA"}
                      onChange={(event) => setStart(event.target.value.trim())}
                      slotProps={{ htmlInput: { inputMode: "numeric", spellCheck: false } }}
                    />
                    <TextField
                      id={ids.count}
                      label={t(`${K}.count`)}
                      value={countText}
                      required
                      error={countError}
                      helperText={countError ? t(`${K}.invalidCount`) : t(`${K}.countHelp`)}
                      onChange={(event) => setCountText(event.target.value)}
                      slotProps={{ htmlInput: { inputMode: "numeric" } }}
                    />
                  </Stack>
                )}
                {canEdit && hasOpen && data.installments.length > 0 && (
                  <Stack
                    direction={{ xs: "column", sm: "row" }}
                    spacing={2}
                    sx={{ alignItems: "center" }}
                  >
                    <TextField
                      id={ids.close}
                      label={t(`${K}.closePeriod`)}
                      value={closePeriod}
                      helperText={t(`${K}.closeEarlyHelp`)}
                      onChange={(event) => setClosePeriod(event.target.value.trim())}
                      slotProps={{ htmlInput: { inputMode: "numeric", spellCheck: false } }}
                    />
                    <Button
                      type="button"
                      variant="outlined"
                      disabled={!PERIOD.test(closePeriod)}
                      loading={save.isPending}
                      onClick={() => {
                        setDone(false);
                        save.mutate({ mode: "close" });
                      }}
                    >
                      {t(`${K}.closeEarly`)}
                    </Button>
                  </Stack>
                )}
              </>
            )}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t(`${K}.close`)}
          </Button>
          {canEdit && hasOpen && (
            <Button type="submit" variant="contained" loading={save.isPending}>
              {t(`${K}.save`)}
            </Button>
          )}
        </DialogActions>
      </Box>
    </Dialog>
  );
}
