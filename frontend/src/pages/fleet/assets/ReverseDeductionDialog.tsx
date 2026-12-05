import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { formatDate, formatMoney, today, useCan } from "../../finance/common";
import type { AssetAssignment } from "./assetApi";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "assets.reverseDeduction";

/** Kesinti yazılmış (sürücü carisine borç), henüz iptal edilmemiş kapanmış zimmet. */
export function canReverseDeduction(assignment: AssetAssignment): boolean {
  return (
    assignment.chargeDriver === true &&
    !!assignment.deduction &&
    !!assignment.closedOn &&
    !assignment.deductionReversedOn
  );
}

/** Zimmet satırında kesinti iptali düğmesi ya da "Kesinti iptal edildi" etiketi. */
export function DeductionReverseAction({
  assignment,
  onReverse,
}: {
  assignment: AssetAssignment;
  onReverse: (assignment: AssetAssignment) => void;
}) {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const canFinancial = useCan("FINANCIAL_VIEW");
  if (assignment.deductionReversedOn) {
    return (
      <Typography component="span" variant="caption" color="text.secondary">
        {t(`${S}.reversed`, { date: formatDate(assignment.deductionReversedOn) })}
      </Typography>
    );
  }
  if (!canEdit || !canFinancial || !canReverseDeduction(assignment)) return null;
  return (
    <Button
      size="small"
      color="warning"
      aria-label={t(`${S}.for`, { name: assignment.assetName })}
      onClick={() => onReverse(assignment)}
    >
      {t(`${S}.action`)}
    </Button>
  );
}

/**
 * Kesinti iptali (Paket 13): tarih (kapanıştan önce olamaz) ve zorunlu gerekçeyle sürücü carisine
 * yazılmış kesintinin ters kaydı atılır; kesinti silinmez.
 */
export function ReverseDeductionDialog({
  assignment,
  onClose,
}: {
  assignment: AssetAssignment;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [date, setDate] = useState(today());
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const dateError = date === "" || (assignment.closedOn !== null && date < assignment.closedOn);
  const reasonError = reason.trim() === "";
  const save = useMutation({
    mutationFn: () =>
      apiRequest("POST", `/fleet/asset-assignments/${assignment.id}/deduction/reverse`, {
        date,
        reason: reason.trim(),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      void client.invalidateQueries({ queryKey: ["finance"] });
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (dateError) {
      document.getElementById("zimmet-kesinti-iptal-tarih")?.focus();
      return;
    }
    if (reasonError) {
      document.getElementById("zimmet-kesinti-iptal-gerekce")?.focus();
      return;
    }
    save.mutate();
  };

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="zimmet-kesinti-iptal">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="zimmet-kesinti-iptal">{t(`${S}.title`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.intro`, {
                name: assignment.assetName,
                amount: formatMoney(assignment.deduction),
              })}
            </Typography>
            {save.isError && <ErrorState error={save.error} />}
            <DateField
              id="zimmet-kesinti-iptal-tarih"
              label={t(`${S}.date`)}
              fullWidth
              value={date}
              onChange={setDate}
              min={assignment.closedOn ?? undefined}
              error={touched && dateError}
            />
            <TextField
              id="zimmet-kesinti-iptal-gerekce"
              label={t(`${S}.reason`)}
              multiline
              required
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              error={touched && reasonError}
              helperText={touched && reasonError ? t(`${S}.reasonRequired`) : undefined}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${S}.submit`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
