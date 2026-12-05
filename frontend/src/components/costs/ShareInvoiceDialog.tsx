import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  TextField,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { DateField } from "../DateField";
import { ErrorState } from "../ErrorState";
import { today } from "../../pages/finance/common";
import { cancelShareInvoice, invoiceShare } from "./costsApi";
import { FieldGrid } from "../FieldGrid";

const S = "costs.shareInvoice";

/**
 * Sefersiz müşteri payının yansıtma faturası (P4b inceleme): `issue` kipinde tarih, vade ve belge
 * no ile `POST /costs/shares/{id}/invoice` (müşteri carisine BORÇ); `cancel` kipinde tarih ve neden
 * ile faturayı ters kayıtla iptal eder (`…/invoice/cancel`), pay yeniden açılır.
 */
export function ShareInvoiceDialog({
  shareId,
  mode,
  summary,
  onClose,
}: {
  shareId: string;
  mode: "issue" | "cancel";
  /** Gövde metni: cari · tutar. */
  summary: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const [date, setDate] = useState(today());
  const [dueDate, setDueDate] = useState(today());
  const [documentNo, setDocumentNo] = useState("");
  const [reason, setReason] = useState("");
  const dueInvalid = mode === "issue" && dueDate !== "" && date !== "" && dueDate < date;
  const run = useMutation({
    mutationFn: () =>
      mode === "issue"
        ? invoiceShare(shareId, {
            date,
            dueDate: dueDate || null,
            documentNo: documentNo.trim() || null,
          })
        : cancelShareInvoice(shareId, { date, reason: reason.trim() || null }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["costs"] });
      void client.invalidateQueries({ queryKey: ["shipment"] });
      void client.invalidateQueries({ queryKey: ["finance"] });
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (date && !dueInvalid) run.mutate();
  };
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby={titleId}>
      <form noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t(`${S}.${mode}.title`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {run.isError && <ErrorState error={run.error} />}
            <DialogContentText>{t(`${S}.${mode}.body`, { summary })}</DialogContentText>
            <DateField
              id="yansitma-tarih"
              label={t(`${S}.date`)}
              required
              value={date}
              onChange={setDate}
            />
            {mode === "issue" ? (
              <>
                <DateField
                  id="yansitma-vade"
                  label={t(`${S}.dueDate`)}
                  value={dueDate}
                  onChange={setDueDate}
                  error={dueInvalid}
                  helperText={dueInvalid ? t(`${S}.dueBefore`) : undefined}
                />
                <TextField
                  id="yansitma-belge"
                  size="small"
                  label={t(`${S}.documentNo`)}
                  helperText={t(`${S}.documentNoHint`)}
                  value={documentNo}
                  onChange={(event) => setDocumentNo(event.target.value)}
                  slotProps={{ htmlInput: { maxLength: 50 } }}
                />
              </>
            ) : (
              <TextField
                id="yansitma-neden"
                size="small"
                label={t(`${S}.reason`)}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
                slotProps={{ htmlInput: { maxLength: 200 } }}
              />
            )}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button
            type="submit"
            variant="contained"
            color={mode === "cancel" ? "error" : "primary"}
            disabled={!date || dueInvalid || run.isPending}
          >
            {t(`${S}.${mode}.confirm`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
