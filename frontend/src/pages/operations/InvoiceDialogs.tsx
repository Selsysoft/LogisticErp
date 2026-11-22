import {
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
import { useMutation, useQuery } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, formatMoney, normalizeAmount, shiftDays, today } from "../finance/common";
import { Page } from "../finance/types";
import { useShipmentOptions } from "./common";
import { issueInvoiceBody } from "./rebill";
import { InvoiceLine, RebillCost, Shipment } from "./types";

const DEFAULT_DUE_DAYS = 30;

/** Seferin faturalanmamış müşteriye yansıtılacak giderleri (fatura diyaloğunun ek kalem adayları). */
function useRebillCandidates(shipmentId: string) {
  return useQuery({
    queryKey: ["shipment", "rebill", "candidates", shipmentId],
    queryFn: () =>
      apiGet<Page<RebillCost>>(
        `/shipment/rebill-costs?shipmentId=${shipmentId}&size=100&sort=paidOn,asc`,
      ),
    select: (page) => page.content.filter((row) => row.source === "TRIP_COST"),
  });
}

/**
 * Navlun faturası kesme penceresi (P4-UI2b, 1.40): tarih, vade, (dövizde) kur ve müşteriye
 * yansıtılacak giderlerden ek kalem seçimi. Seçilen giderler navlun satırının ardından fatura kalemi
 * olur; KDV seçilen orandan, boşsa seferin KDV oranından hesaplanır. Cariye tek kayıt yazılır.
 */
export function IssueInvoiceDialog({
  shipment,
  onClose,
  onSaved,
}: {
  shipment: Shipment;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const options = useShipmentOptions();
  const candidates = useRebillCandidates(shipment.id);
  const foreign = shipment.total.currency !== "TRY";
  const [values, setValues] = useState({
    invoiceDate: today(),
    dueDate: shiftDays(today(), DEFAULT_DUE_DAYS),
    exchangeRate: "",
    rebillTaxRateId: "",
  });
  // Varsayılan: faturalanabilir adaylar seçili (kullanıcı çıkarabilir); başka müşteriye ya da para
  // birimine ait gider pasif satırdır (sunucu `invoiceable`). İlk yükte bir kez kurulur.
  const [selected, setSelected] = useState<string[] | null>(null);
  const rows = candidates.data ?? [];
  const eligible = rows.filter((row) => row.invoiceable);
  const chosen = selected ?? eligible.map((row) => row.id);
  const save = useMutation({
    mutationFn: () =>
      apiRequest(
        "POST",
        `/shipment/shipments/${shipment.id}/invoice`,
        issueInvoiceBody(
          { ...values, exchangeRate: normalizeAmount(values.exchangeRate) },
          chosen.filter((id) => eligible.some((row) => row.id === id)),
        ),
      ),
    onSuccess: onSaved,
  });
  const set = (name: keyof typeof values) => (event: { target: { value: string } }) =>
    setValues((current) => ({ ...current, [name]: event.target.value }));
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!values.invoiceDate || !values.dueDate) {
      return;
    }
    save.mutate();
  };
  const toggle = (id: string, checked: boolean) =>
    setSelected(checked ? [...chosen, id] : chosen.filter((value) => value !== id));

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose}>
      <form noValidate onSubmit={submit}>
        <DialogTitle>{t("operations.action.issueInvoice")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            {/* P4b-F4: tarih biçimi tarayıcı dilinden bağımsız GG.AA.YYYY; değer ISO. */}
            <DateField
              id="fatura-tarih"
              required
              label={t("operations.field.invoiceDate")}
              value={values.invoiceDate}
              onChange={(iso) => setValues((current) => ({ ...current, invoiceDate: iso }))}
            />
            <DateField
              id="fatura-vade"
              required
              label={t("operations.field.dueDate")}
              value={values.dueDate}
              min={values.invoiceDate || undefined}
              onChange={(iso) => setValues((current) => ({ ...current, dueDate: iso }))}
            />
            {foreign && (
              <TextField
                id="fatura-kur"
                label={t("operations.field.exchangeRate")}
                helperText={t("operations.field.exchangeRateHelp")}
                value={values.exchangeRate}
                onChange={set("exchangeRate")}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
            )}
            {candidates.isError && <ErrorState error={candidates.error} />}
            {rows.length > 0 && (
              <Box
                role="group"
                aria-labelledby="fatura-ek-kalem-baslik"
                data-testid="fatura-ek-kalem"
              >
                <Typography id="fatura-ek-kalem-baslik" variant="subtitle2">
                  {t("operations.rebill.invoiceLines")}
                </Typography>
                <Typography variant="caption" color="text.secondary" component="p">
                  {t("operations.rebill.invoiceLinesHelp")}
                </Typography>
                {rows.map((row) => (
                  <FormControlLabel
                    key={row.id}
                    sx={{ display: "flex" }}
                    disabled={!row.invoiceable}
                    label={`${t(`operations.costKind.${row.kind}`, { defaultValue: row.kind })}${
                      row.description ? ` · ${row.description}` : ""
                    } · ${formatMoney(row.money)}${
                      row.invoiceable ? "" : ` · ${row.accountName ?? ""}`
                    }`}
                    control={
                      <Checkbox
                        checked={row.invoiceable && chosen.includes(row.id)}
                        onChange={(event) => toggle(row.id, event.target.checked)}
                      />
                    }
                  />
                ))}
                {rows.some((row) => !row.invoiceable) && (
                  <Typography variant="caption" color="text.secondary" component="p">
                    {t("operations.rebill.notInvoiceable")}
                  </Typography>
                )}
                <TextField
                  id="fatura-ek-kdv"
                  select
                  fullWidth
                  sx={{ mt: 1 }}
                  label={t("operations.rebill.taxRate")}
                  helperText={t("operations.rebill.taxRateHelp")}
                  value={values.rebillTaxRateId}
                  onChange={set("rebillTaxRateId")}
                >
                  <MenuItem value="">—</MenuItem>
                  {(options.data?.taxRates ?? []).map((rate) => (
                    <MenuItem key={rate.id} value={rate.id}>
                      {rate.label}
                    </MenuItem>
                  ))}
                </TextField>
              </Box>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Fatura kalemleri (navlun + yansıtılan giderler); yalnız ek kalem varsa gösterilir. */
export function InvoiceLinesTable({ invoiceId }: { invoiceId: string }) {
  const { t } = useTranslation();
  const lines = useQuery({
    queryKey: ["shipment", "invoice-lines", invoiceId],
    queryFn: () => apiGet<InvoiceLine[]>(`/shipment/invoices/${invoiceId}/lines`),
  });
  const rows = lines.data ?? [];
  if (!rows.some((line) => line.tripCostId)) {
    return null;
  }
  return (
    <Box sx={{ mt: 2 }}>
      <Typography variant="subtitle2" component="h3" sx={{ mb: 1 }}>
        {t("operations.rebill.lines")}
      </Typography>
      <DataTable
        rows={rows}
        rowKey={(line) => line.id}
        columns={[
          { header: t("finance.field.description"), render: (l) => l.description },
          { header: t("crm.field.net"), align: "right", render: (l) => formatMoney(l.net) },
          { header: t("crm.field.vat"), align: "right", render: (l) => formatMoney(l.vat) },
          { header: t("crm.field.total"), align: "right", render: (l) => formatMoney(l.total) },
        ]}
      />
    </Box>
  );
}
