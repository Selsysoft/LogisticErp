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
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { TFunction } from "i18next";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, formatAmount, QueryState, useCan } from "../finance/common";
import { FieldGrid } from "../../components/FieldGrid";

export type StandingKind = "GARNISHMENT" | "ALIMONY" | "PENSION" | "OTHER";

/** `StandingDeductionResponse`; mali izni olmayana aylık tutar boştur. */
export interface StandingDeduction {
  id: string;
  personnelId: string;
  kind: StandingKind;
  monthlyAmount: string | number | null;
  currency: string | null;
  fileNo: string | null;
  description: string | null;
  startPeriod: string | null;
  endPeriod: string | null;
  active: boolean;
  updatedBy: string | null;
  updatedAt: string | null;
}

const K = "payroll.standing";
const KINDS: StandingKind[] = ["GARNISHMENT", "ALIMONY", "PENSION", "OTHER"];
const PERIOD = /^\d{4}-(0[1-9]|1[0-2])$/;

/** Bir satırın kısa metni (maaş ödeme diyaloğundaki bilgi satırı da kullanır). */
export function standingText(row: StandingDeduction, t: TFunction) {
  return [
    t(`${K}.kindValue.${row.kind}`),
    row.monthlyAmount == null ? null : `${formatAmount(row.monthlyAmount)} ${row.currency ?? ""}`,
    row.fileNo,
    row.description,
  ]
    .filter(Boolean)
    .join(" · ");
}

interface FormState {
  kind: StandingKind;
  amount: string;
  currency: string;
  fileNo: string;
  description: string;
  startPeriod: string;
  endPeriod: string;
  active: boolean;
}

function formOf(row: StandingDeduction | null): FormState {
  return {
    kind: row?.kind ?? "GARNISHMENT",
    amount: row?.monthlyAmount == null ? "" : String(row.monthlyAmount),
    currency: row?.currency ?? "TRY",
    fileNo: row?.fileNo ?? "",
    description: row?.description ?? "",
    startPeriod: row?.startPeriod ?? "",
    endPeriod: row?.endPeriod ?? "",
    active: row?.active ?? true,
  };
}

function StandingDialog({
  personnelId,
  row,
  onClose,
}: {
  personnelId: string;
  row: StandingDeduction | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const ids = {
    kind: useId(),
    amount: useId(),
    currency: useId(),
    fileNo: useId(),
    description: useId(),
    start: useId(),
    end: useId(),
  };
  const [form, setForm] = useState<FormState>(() => formOf(row));
  const [touched, setTouched] = useState(false);
  const set = <F extends keyof FormState>(key: F, value: FormState[F]) =>
    setForm((previous) => ({ ...previous, [key]: value }));
  const amount = form.amount.trim() === "" ? null : Number(form.amount.replace(",", "."));
  const amountError = touched && amount !== null && !(Number.isFinite(amount) && amount > 0);
  const startError = touched && form.startPeriod !== "" && !PERIOD.test(form.startPeriod);
  const endError = touched && form.endPeriod !== "" && !PERIOD.test(form.endPeriod);

  const save = useMutation({
    mutationFn: () => {
      const body = {
        kind: form.kind,
        monthlyAmount: amount === null ? null : String(amount),
        currency: amount === null ? null : form.currency,
        fileNo: form.fileNo.trim() || null,
        description: form.description.trim() || null,
        startPeriod: form.startPeriod || null,
        endPeriod: form.endPeriod || null,
        active: form.active,
      };
      return row
        ? apiRequest<StandingDeduction>("PUT", `/personnel/standing-deductions/${row.id}`, body)
        : apiRequest<StandingDeduction>(
            "POST",
            `/personnel/${personnelId}/standing-deductions`,
            body,
          );
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["personnel", "standing", personnelId] });
      onClose();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (
      (amount !== null && !(Number.isFinite(amount) && amount > 0)) ||
      (form.startPeriod !== "" && !PERIOD.test(form.startPeriod)) ||
      (form.endPeriod !== "" && !PERIOD.test(form.endPeriod))
    ) {
      return;
    }
    save.mutate();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>{t(row ? `${K}.editTitle` : `${K}.newTitle`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              select
              id={ids.kind}
              label={t(`${K}.kind`)}
              value={form.kind}
              onChange={(event) => set("kind", event.target.value as StandingKind)}
            >
              {KINDS.map((kind) => (
                <MenuItem key={kind} value={kind}>
                  {t(`${K}.kindValue.${kind}`)}
                </MenuItem>
              ))}
            </TextField>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id={ids.amount}
                label={t(`${K}.monthlyAmount`)}
                value={form.amount}
                error={amountError}
                onChange={(event) => set("amount", event.target.value)}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id={ids.currency}
                label={t(`${K}.currency`)}
                value={form.currency}
                onChange={(event) => set("currency", event.target.value.toUpperCase().slice(0, 3))}
                slotProps={{ htmlInput: { spellCheck: false, maxLength: 3 } }}
              />
            </Stack>
            <TextField
              id={ids.fileNo}
              label={t(`${K}.fileNo`)}
              value={form.fileNo}
              onChange={(event) => set("fileNo", event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100, spellCheck: false } }}
            />
            <TextField
              id={ids.description}
              label={t(`${K}.description`)}
              value={form.description}
              onChange={(event) => set("description", event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id={ids.start}
                label={t(`${K}.startPeriod`)}
                value={form.startPeriod}
                error={startError}
                helperText={startError ? t(`${K}.invalidPeriod`) : t(`${K}.periodHelp`)}
                onChange={(event) => set("startPeriod", event.target.value.trim())}
                slotProps={{ htmlInput: { inputMode: "numeric", spellCheck: false } }}
              />
              <TextField
                id={ids.end}
                label={t(`${K}.endPeriod`)}
                value={form.endPeriod}
                error={endError}
                helperText={endError ? t(`${K}.invalidPeriod`) : t(`${K}.periodHelp`)}
                onChange={(event) => set("endPeriod", event.target.value.trim())}
                slotProps={{ htmlInput: { inputMode: "numeric", spellCheck: false } }}
              />
            </Stack>
            <FormControlLabel
              control={
                <Checkbox
                  checked={form.active}
                  onChange={(event) => set("active", event.target.checked)}
                />
              }
              label={t(`${K}.active`)}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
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

/** Personel kartı "Sürekli kesintiler" sekmesi (K9, 9.9): icra, nafaka, BES; hesaba girmez. */
export function StandingDeductionPanel({ personnelId }: { personnelId: string }) {
  const { t } = useTranslation();
  const canEdit = useCan("PERSONNEL_EDIT");
  const [editing, setEditing] = useState<StandingDeduction | "new" | null>(null);
  const list = useQuery({
    queryKey: ["personnel", "standing", personnelId],
    queryFn: () => apiGet<StandingDeduction[]>(`/personnel/${personnelId}/standing-deductions`),
  });
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setEditing("new")}>
      {t(`${K}.add`)}
    </Button>
  ) : undefined;
  return (
    <Stack spacing={2} sx={{ mt: 2 }}>
      <Typography variant="body2" color="text.secondary">
        {t(`${K}.intro`)}
      </Typography>
      {canEdit && <Box sx={{ alignSelf: "flex-end" }}>{addButton}</Box>}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.data && (
        <DataTable
          rows={list.data}
          rowKey={(row) => row.id}
          empty={{
            title: t(`${K}.empty`),
            description: t(`${K}.emptyHint`),
            action: addButton,
          }}
          columns={[
            { id: "kind", header: t(`${K}.kind`), render: (r) => t(`${K}.kindValue.${r.kind}`) },
            {
              id: "amount",
              header: t(`${K}.monthlyAmount`),
              align: "right",
              render: (r) =>
                r.monthlyAmount == null
                  ? "—"
                  : `${formatAmount(r.monthlyAmount)} ${r.currency ?? ""}`,
            },
            { id: "fileNo", header: t(`${K}.fileNo`), render: (r) => r.fileNo ?? "—" },
            {
              id: "period",
              header: t(`${K}.startPeriod`),
              render: (r) => [r.startPeriod ?? "…", r.endPeriod ?? "…"].join(" – "),
            },
            {
              id: "status",
              header: t(`${K}.status`),
              render: (r) => t(r.active ? `${K}.active` : `${K}.inactive`),
            },
            {
              id: "actions",
              header: "",
              render: (r) =>
                canEdit ? (
                  <Button
                    size="small"
                    aria-label={t(`${K}.editLabel`, { kind: t(`${K}.kindValue.${r.kind}`) })}
                    onClick={() => setEditing(r)}
                  >
                    {t(`${K}.edit`)}
                  </Button>
                ) : null,
            },
          ]}
        />
      )}
      {!canEdit && <Alert severity="info">{t("personnelCard.card.readOnly")}</Alert>}
      {editing && (
        <StandingDialog
          personnelId={personnelId}
          row={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
        />
      )}
    </Stack>
  );
}
