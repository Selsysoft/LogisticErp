import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { DateField } from "../DateField";
import { ErrorState } from "../ErrorState";
import { formatMoney, QueryState, today } from "../../pages/finance/common";
import { saveCostShares, useCanEditShares, useCostShareSet, useShareOptions } from "./costsApi";
import { ShareEditor } from "./ShareEditor";
import { ShareInvoiceDialog } from "./ShareInvoiceDialog";
import { draftsOf, evaluateShares, shareLinesOf } from "./shareMath";
import type { CostShareSet, ShareDraft, ShareOptions, ShareSourceType } from "./types";
import { FieldGrid } from "../FieldGrid";

const S = "costs.share";

/**
 * Masraf paylaştırma penceresi (P4b-F4): kaynağın geçerli paylarını okur (`GET /costs/shares`,
 * kaynak sunucuda kanonikleşir — araç masrafına bağlı sefer giderinin payları araç masrafındadır),
 * `ShareEditor` ile düzenletir ve tam takımı `PUT` eder. Paylar toplamı masrafa eşit değilken ya da
 * bir satırda eksik bilgi varken "Kaydet" pasiftir (kart kabulü).
 */
export function CostSharesDialog({
  sourceType,
  sourceId,
  name,
  onClose,
  onSaved,
}: {
  sourceType: ShareSourceType;
  sourceId: string;
  /** Başlıkta gösterilen masraf özeti. */
  name?: string;
  onClose: () => void;
  onSaved?: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const set = useCostShareSet(sourceType, sourceId);
  const shareOptions = useShareOptions(set.data?.shipmentId ?? null);
  return (
    <Dialog open fullWidth maxWidth="md" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>
        {name ? t(`${S}.titleFor`, { name }) : t(`${S}.title`)}
      </DialogTitle>
      {set.data && shareOptions.ready ? (
        <ShareForm
          // Yansıtma faturası iptalinden sonra satırlar yeni durumla kurulur.
          key={set.data.shares.map((share) => `${share.id}:${share.status}`).join(",")}
          set={set.data}
          options={shareOptions.options}
          onClose={onClose}
          onSaved={onSaved}
        />
      ) : (
        <>
          <DialogContent>
            <QueryState isPending={set.isPending} error={set.error} />
          </DialogContent>
          <DialogActions>
            <Button type="button" onClick={onClose}>
              {t("common.cancel")}
            </Button>
          </DialogActions>
        </>
      )}
    </Dialog>
  );
}

function ShareForm({
  set,
  options,
  onClose,
  onSaved,
}: {
  set: CostShareSet;
  options: ShareOptions;
  onClose: () => void;
  onSaved?: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCanEditShares();
  const [cancelling, setCancelling] = useState<CostShareSet["shares"][number] | null>(null);
  // Sefersiz masrafta yansıtma faturası kesilmiş müşteri payı: buradan iptal edilir.
  const reflected = set.shares.filter(
    (share) =>
      share.party === "CUSTOMER" && share.status === "INVOICED" && share.accountDocumentId !== null,
  );
  const [rows, setRows] = useState<ShareDraft[]>(() => draftsOf(set, options.drivers));
  const [date, setDate] = useState(today());
  const total = Number(set.money.amount);
  const hasShipment = set.shipmentId !== null;
  const evaluation = evaluateShares(total, rows, { hasShipment });
  const save = useMutation({
    mutationFn: () =>
      saveCostShares({
        sourceType: set.sourceType,
        sourceId: set.sourceId,
        date,
        shares: shareLinesOf(rows),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["costs"] });
      void client.invalidateQueries({ queryKey: ["shipment"] });
      void client.invalidateQueries({ queryKey: ["fleet"] });
      void client.invalidateQueries({ queryKey: ["finance"] });
      onSaved?.();
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (evaluation.valid && date) save.mutate();
  };

  return (
    <form noValidate onSubmit={submit}>
      <DialogContent>
        <FieldGrid>
          {save.isError && <ErrorState error={save.error} />}
          <Typography variant="body2">
            {formatMoney(set.money)} · {t(`${S}.invoiceMode.${set.invoiceMode}`)}
          </Typography>
          <Alert severity="info">{t(`${S}.effects`)}</Alert>
          {reflected.map((share) => {
            const name = share.accountName ?? t(`costs.party.CUSTOMER`);
            return (
              <Alert
                key={share.id}
                severity="success"
                action={
                  canEdit ? (
                    <Button
                      color="inherit"
                      size="small"
                      aria-label={t("costs.shareInvoice.cancel.action", { name })}
                      onClick={() => setCancelling(share)}
                    >
                      {t("costs.shareInvoice.cancel.title")}
                    </Button>
                  ) : undefined
                }
              >
                {t("costs.shareInvoice.invoiced", { name, amount: formatMoney(share.money) })}
              </Alert>
            );
          })}
          <ShareEditor
            idPrefix="pay"
            total={total}
            currency={set.money.currency}
            rows={rows}
            onChange={setRows}
            options={options}
            hasShipment={hasShipment}
            evaluation={evaluation}
          />
          <DateField
            id="pay-tarih"
            label={t(`${S}.date`)}
            required
            value={date}
            onChange={setDate}
            sx={{ maxWidth: 220 }}
          />
        </FieldGrid>
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <Button
          type="submit"
          variant="contained"
          disabled={!evaluation.valid || !date || save.isPending}
        >
          {t("common.save")}
        </Button>
      </DialogActions>
      {cancelling && (
        <ShareInvoiceDialog
          shareId={cancelling.id}
          mode="cancel"
          summary={`${cancelling.accountName ?? ""} · ${formatMoney(cancelling.money)}`}
          onClose={() => setCancelling(null)}
        />
      )}
    </form>
  );
}
