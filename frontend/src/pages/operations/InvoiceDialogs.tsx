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
import { RiskLimitNotice } from "../finance/RiskLimitNotice";
import { hasRiskNotice, type RiskLimitSummary } from "../finance/riskLimitApi";
import { Page } from "../finance/types";
import { useShipmentOptions } from "./common";
import { issueInvoiceBody } from "./rebill";
import { FreightInvoicePreview, InvoiceLine, RebillCost, Shipment } from "./types";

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
  const body = () =>
    issueInvoiceBody(
      { ...values, exchangeRate: normalizeAmount(values.exchangeRate) },
      chosen.filter((id) => eligible.some((row) => row.id === id)),
    );
  // P9-F2 (P9-B5): fatura kesmeden önce önizleme; onaydan sonra aynı gövdeyle kesilir.
  const [preview, setPreview] = useState<FreightInvoicePreview | null>(null);
  const previewCall = useMutation({
    mutationFn: () =>
      apiRequest<FreightInvoicePreview>(
        "POST",
        `/shipment/shipments/${shipment.id}/invoice/preview`,
        body(),
      ),
    onSuccess: setPreview,
  });
  // K7: fatura kesildikten sonra risk limiti aşımı/kur eksiği varsa kullanıcı görüp "Tamam" der.
  const [warned, setWarned] = useState<RiskLimitSummary | null>(null);
  const save = useMutation({
    mutationFn: () =>
      apiRequest<{ riskWarning?: RiskLimitSummary | null } | undefined>(
        "POST",
        `/shipment/shipments/${shipment.id}/invoice`,
        body(),
      ),
    onSuccess: (response) => {
      const warning = response?.riskWarning;
      if (warning && hasRiskNotice(warning)) {
        setWarned(warning);
        return;
      }
      onSaved();
    },
  });
  const set = (name: keyof typeof values) => (event: { target: { value: string } }) =>
    setValues((current) => ({ ...current, [name]: event.target.value }));
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!values.invoiceDate || !values.dueDate) {
      return;
    }
    if (preview) {
      save.mutate();
    } else {
      previewCall.mutate();
    }
  };
  const toggle = (id: string, checked: boolean) =>
    setSelected(checked ? [...chosen, id] : chosen.filter((value) => value !== id));

  return (
    <Dialog
      open
      fullWidth
      maxWidth={preview ? "md" : "sm"}
      onClose={onClose}
      aria-labelledby="fatura-baslik"
    >
      <form noValidate onSubmit={submit}>
        <DialogTitle id="fatura-baslik">
          {preview ? t("operations.invoicePreview.title") : t("operations.action.issueInvoice")}
        </DialogTitle>
        <DialogContent>
          {warned && <RiskLimitNotice summary={warned} />}
          {preview && !warned && <InvoicePreviewBody preview={preview} />}
          <Stack spacing={2} sx={{ pt: 1, display: preview || warned ? "none" : undefined }}>
            {save.isError && <ErrorState error={save.error} />}
            {previewCall.isError && <ErrorState error={previewCall.error} />}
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
          {warned ? (
            <Button type="button" variant="contained" onClick={onSaved}>
              {t("finance.riskLimit.continue")}
            </Button>
          ) : (
            <>
              <Button type="button" onClick={onClose}>
                {t("common.cancel")}
              </Button>
              {preview && (
                <Button type="button" onClick={() => setPreview(null)}>
                  {t("operations.invoicePreview.back")}
                </Button>
              )}
              <Button
                type="submit"
                variant="contained"
                disabled={save.isPending || previewCall.isPending}
              >
                {preview
                  ? t("operations.invoicePreview.confirm")
                  : t("operations.invoicePreview.show")}
              </Button>
            </>
          )}
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Önizleme gövdesi: kalemler ve toplam; mali izni olmayana tutar sütunları çizilmez. */
export function InvoicePreviewBody({ preview }: { preview: FreightInvoicePreview }) {
  const { t } = useTranslation();
  const money = preview.total !== null;
  const lineName = (line: FreightInvoicePreview["lines"][number]) =>
    line.description?.trim() || t(`operations.invoicePreview.kind.${line.kind}`);
  const totals: [string, FreightInvoicePreview["net"]][] = [
    [t("crm.field.net"), preview.net],
    [t("crm.field.vat"), preview.vat],
    [t("crm.field.withholding"), preview.withholding],
    [t("crm.field.total"), preview.total],
  ];
  return (
    <Box data-testid="fatura-onizleme" sx={{ pt: 1 }}>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        {t("operations.invoicePreview.help")}
      </Typography>
      <DataTable
        rows={preview.lines}
        rowKey={(line) => `${line.kind}:${line.tripCostId ?? line.chargeKind ?? "navlun"}`}
        columns={[
          {
            id: "kind",
            header: t("operations.invoicePreview.kindColumn"),
            render: (line) => t(`operations.invoicePreview.kind.${line.kind}`),
          },
          { id: "description", header: t("finance.field.description"), render: lineName },
          ...(money
            ? [
                {
                  id: "net",
                  header: t("crm.field.net"),
                  align: "right" as const,
                  render: (line: FreightInvoicePreview["lines"][number]) => formatMoney(line.net),
                },
                {
                  id: "vat",
                  header: t("crm.field.vat"),
                  align: "right" as const,
                  render: (line: FreightInvoicePreview["lines"][number]) => formatMoney(line.vat),
                },
                {
                  id: "total",
                  header: t("crm.field.total"),
                  align: "right" as const,
                  render: (line: FreightInvoicePreview["lines"][number]) => formatMoney(line.total),
                },
              ]
            : []),
        ]}
      />
      {money && (
        <Box component="dl" sx={{ m: 0, mt: 2, textAlign: "right" }} data-testid="onizleme-toplam">
          {totals.map(([label, value]) => (
            <Box key={label} sx={{ display: "flex", justifyContent: "flex-end", gap: 2 }}>
              <Typography component="dt" variant="body2" color="text.secondary">
                {label}
              </Typography>
              <Typography component="dd" variant="body2" sx={{ m: 0, minWidth: 120 }}>
                {formatMoney(value)}
              </Typography>
            </Box>
          ))}
        </Box>
      )}
    </Box>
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
  // Ek kalem: yansıtılan gider ya da (P9-B2) bekleme / durak masrafı.
  if (!rows.some((line) => line.tripCostId || line.chargeKind)) {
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
