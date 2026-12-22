import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Paper,
  Stack,
  Tooltip,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet, apiRequest } from "../../api/client";
import { CostSharesDialog } from "../../components/costs/CostSharesDialog";
import { ErrorState } from "../../components/ErrorState";
import { LABEL_SX, TOKENS, VALUE_SX } from "../../theme";
import {
  Column,
  DataTable,
  DialogQueryFallback,
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useCan,
  useConfirm,
  useCurrencies,
} from "../finance/common";
import { orNull } from "../crm/common";
import { DailyRateNotice } from "../finance/DailyRateNotice";
import { ApproveCostDialog, ReverseCostDialog } from "./CostApprovalDialogs";
import { useShipmentOptions } from "./common";
import { InvoiceLinesTable, IssueInvoiceDialog } from "./InvoiceDialogs";
import { rebillSummaryText } from "./rebill";
import { legVehiclesOf, ShipmentFuelDialog } from "./ShipmentFuelDialog";
import { FreightInvoice, LinkableExpense, Profit, Shipment, TripCost } from "./types";

const COST_KINDS = ["FUEL", "ADBLUE", "TOLL", "PER_DIEM", "COMMISSION", "OTHER"];
/** DA-22: yakıt yalnız araç yakıt kaydı olarak girilir ("Yakıt ekle"); gider formunda yok. */
const ADD_COST_KINDS = COST_KINDS.filter((kind) => kind !== "FUEL");

/** P9-B3: net + KDV oranından brüt; giriş geçersizse boş. */
function grossOf(net: unknown, rate: unknown): number | null {
  const amount = Number(String(net ?? "").replace(",", "."));
  const percent = Number(String(rate ?? "").replace(",", ".") || "0");
  if (!String(net ?? "") || Number.isNaN(amount) || Number.isNaN(percent)) return null;
  return Math.round(amount * (100 + percent)) / 100;
}
const DEFAULT_DUE_DAYS = 30;

export function InvoiceSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canInvoice = useCan("SHIPMENT_INVOICE");
  // P5-B1: FINANCIAL_VIEW yoksa sunucu fatura tutarlarını null döner ve PDF 403'tür; tutar
  // sütunları ve PDF düğmesi hiç çizilmez.
  const canFinancial = useCan("FINANCIAL_VIEW");
  const [dialog, setDialog] = useState<"issue" | "cancel" | "close" | "fee" | null>(null);
  // P4b-F4: fatura geçmişi (iptal edilenler dahil, yeniden eskiye); geçerli fatura ISSUED olandır.
  const invoices = useQuery({
    queryKey: ["shipment", "invoices", shipment.id],
    queryFn: () => apiGet<FreightInvoice[]>(`/shipment/shipments/${shipment.id}/invoices`),
  });
  const issued = invoices.data?.find((row) => row.status === "ISSUED") ?? null;
  const cancelledShipment = shipment.status === "CANCELLED";
  const pdf = useMutation({
    mutationFn: (row: FreightInvoice) =>
      apiDownload(`/shipment/invoices/${row.id}/pdf`, `${row.number}.pdf`),
  });
  const refresh = () => {
    setDialog(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
    void client.invalidateQueries({ queryKey: ["finance"] });
  };
  const cancelTitle =
    issued?.kind === "CANCELLATION_FEE"
      ? t("costs.invoice.cancelFee")
      : t("operations.action.cancelInvoice");

  return (
    <Box>
      <SectionHeader title={t("operations.sections.invoice")}>
        {canInvoice && shipment.status === "DELIVERED" && (
          <Button variant="contained" onClick={() => setDialog("issue")}>
            {t("operations.action.issueInvoice")}
          </Button>
        )}
        {canInvoice && shipment.status === "INVOICED" && (
          <>
            <Button color="error" onClick={() => setDialog("cancel")}>
              {t("operations.action.cancelInvoice")}
            </Button>
            <Button variant="contained" onClick={() => setDialog("close")}>
              {t("operations.action.close")}
            </Button>
          </>
        )}
        {/* P4b-F4 (K-2): iptal edilmiş seferde durum × fatura matrisi. */}
        {canInvoice && cancelledShipment && invoices.data && issued && (
          <Button color="error" onClick={() => setDialog("cancel")}>
            {t("costs.invoice.cancelFee")}
          </Button>
        )}
        {canInvoice && cancelledShipment && invoices.data && !issued && (
          <Button variant="contained" onClick={() => setDialog("fee")}>
            {t("costs.invoice.issueFee")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={invoices.isPending} error={invoices.error} />
      {pdf.isError && <ErrorState error={pdf.error} />}
      {cancelledShipment && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          {t("costs.invoice.cancelledNotice")}
        </Alert>
      )}
      {invoices.data && invoices.data.length > 0 && (
        <>
          <Typography variant="subtitle2" component="h3" sx={{ mb: 1 }}>
            {t("costs.invoice.history")}
          </Typography>
          <DataTable
            rows={invoices.data}
            rowKey={(row) => row.id}
            selectedKey={issued?.id ?? null}
            columns={[
              { id: "number", header: t("finance.field.number"), render: (r) => r.number },
              {
                id: "kind",
                header: t("costs.invoice.kindColumn"),
                render: (r) => t(`costs.invoice.kind.${r.kind}`, { defaultValue: r.kind }),
              },
              {
                id: "status",
                header: t("costs.invoice.statusColumn"),
                render: (r) => (
                  <Chip
                    size="small"
                    color={r.status === "ISSUED" ? "success" : "default"}
                    label={t(`costs.invoice.status.${r.status}`)}
                  />
                ),
              },
              {
                id: "invoiceDate",
                header: t("operations.field.invoiceDate"),
                render: (r) => formatDate(r.invoiceDate),
              },
              {
                id: "dueDate",
                header: t("operations.field.dueDate"),
                render: (r) => formatDate(r.dueDate),
              },
              ...(canFinancial
                ? [
                    {
                      id: "net",
                      header: t("crm.field.net"),
                      align: "right" as const,
                      render: (r: FreightInvoice) => formatMoney(r.net),
                    },
                    {
                      id: "vat",
                      header: t("crm.field.vat"),
                      align: "right" as const,
                      render: (r: FreightInvoice) => formatMoney(r.vat),
                    },
                    {
                      id: "withholding",
                      header: t("crm.field.withholding"),
                      align: "right" as const,
                      render: (r: FreightInvoice) => formatMoney(r.withholding),
                    },
                    {
                      id: "total",
                      header: t("crm.field.total"),
                      align: "right" as const,
                      render: (r: FreightInvoice) => formatMoney(r.total),
                    },
                    {
                      id: "actions",
                      header: t("common.actions"),
                      align: "right" as const,
                      render: (r: FreightInvoice) => (
                        <Button
                          size="small"
                          disabled={pdf.isPending}
                          aria-label={`${r.number} ${t("operations.action.pdf")}`}
                          onClick={() => pdf.mutate(r)}
                        >
                          {t("operations.action.pdf")}
                        </Button>
                      ),
                    },
                  ]
                : []),
            ]}
          />
        </>
      )}
      {issued && canFinancial && <InvoiceLinesTable invoiceId={issued.id} />}
      {dialog === "issue" && (
        <IssueInvoiceDialog shipment={shipment} onClose={() => setDialog(null)} onSaved={refresh} />
      )}
      {dialog === "fee" && (
        <CancellationFeeDialog
          shipment={shipment}
          onClose={() => setDialog(null)}
          onSaved={refresh}
        />
      )}
      {dialog === "cancel" && issued && (
        <FormDialog
          title={cancelTitle}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          onClose={() => setDialog(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/invoices/${issued.id}/cancel`, {
              date: values.date,
            })
          }
          onSaved={refresh}
        />
      )}
      {dialog === "close" && (
        <FormDialog
          title={t("operations.action.close")}
          fields={[
            {
              name: "date",
              label: t("operations.field.closeDate"),
              type: "date",
              required: true,
              defaultValue: today(),
              helperText: t("operations.notice.closeExplain"),
            },
            {
              name: "dueDate",
              label: t("operations.field.closeDue"),
              type: "date",
              required: true,
              defaultValue: shiftDays(today(), DEFAULT_DUE_DAYS),
            },
          ]}
          // P4-UI2b (1.40): faturalanmamış müşteriye yansıtılacak gider varsa kapanışta uyarı.
          notice={() =>
            shipment.unbilledRebill && shipment.unbilledRebill.count > 0 ? (
              <Alert severity="warning" data-testid="kapanis-yansitma-uyari">
                {t("operations.rebill.closeWarning", {
                  summary: rebillSummaryText(t, shipment.unbilledRebill),
                })}
              </Alert>
            ) : null
          }
          onClose={() => setDialog(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/shipments/${shipment.id}/close`, {
              date: values.date,
              dueDate: values.dueDate,
            })
          }
          onSaved={refresh}
        />
      )}
    </Box>
  );
}

/**
 * İptal edilmiş sefere iptal bedeli faturası (P4b-B1, K-2): bedelsiz iptal edilmiş sefere de
 * sonradan kesilir; geçerli fatura varsa sunucu 409 döner (düğme o durumda görünmez).
 */
function CancellationFeeDialog({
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
  if (!options.data) {
    return (
      <DialogQueryFallback
        title={t("costs.invoice.issueFee")}
        isPending={!options.error && options.isPending}
        error={options.error}
        onClose={onClose}
      />
    );
  }
  return (
    <FormDialog
      title={t("costs.invoice.issueFee")}
      fields={[
        {
          name: "net",
          label: t("costs.invoice.feeNet", { currency: shipment.total.currency }),
          type: "amount",
          required: true,
        },
        {
          name: "taxRateId",
          label: t("costs.invoice.taxRate"),
          type: "select",
          required: true,
          options: options.data.taxRates.map((rate) => ({ value: rate.id, label: rate.label })),
        },
        {
          name: "date",
          label: t("costs.invoice.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "dueDate",
          label: t("costs.invoice.dueDate"),
          type: "date",
          required: true,
          defaultValue: shiftDays(today(), DEFAULT_DUE_DAYS),
        },
      ]}
      onClose={onClose}
      onSubmit={(values) => {
        if (values.dueDate < values.date) {
          return Promise.reject(new Error(t("costs.invoice.dueBefore")));
        }
        return apiRequest("POST", `/shipment/shipments/${shipment.id}/cancellation-fee`, {
          net: values.net,
          taxRateId: values.taxRateId,
          date: values.date,
          dueDate: values.dueDate,
        });
      }}
      onSaved={onSaved}
    />
  );
}

function LinkExpenseDialog({
  shipmentId,
  onClose,
  onSaved,
}: {
  shipmentId: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const expenses = useQuery({
    queryKey: ["shipment", "linkable", shipmentId],
    queryFn: () => apiGet<LinkableExpense[]>(`/shipment/shipments/${shipmentId}/linkable-expenses`),
  });
  if (!expenses.data) {
    return (
      <DialogQueryFallback
        title={t("operations.action.linkExpense")}
        isPending={!expenses.error && expenses.isPending}
        error={expenses.error}
        onClose={onClose}
      />
    );
  }
  if (expenses.data.length === 0) {
    return (
      <Dialog open onClose={onClose} fullWidth maxWidth="xs">
        <DialogTitle>{t("operations.action.linkExpense")}</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary">
            {t("common.searchSelect.noOption")}
          </Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.a11y.close")}</Button>
        </DialogActions>
      </Dialog>
    );
  }
  return (
    <FormDialog
      title={t("operations.action.linkExpense")}
      fields={[
        {
          name: "vehicleExpenseId",
          label: t("operations.field.expense"),
          type: "select",
          required: true,
          options: expenses.data.map((expense) => ({
            value: expense.id,
            label: `${expense.plate} · ${formatDate(expense.date)} · ${formatMoney(expense.money)}`,
          })),
        },
        {
          name: "kind",
          label: t("operations.field.costKind"),
          type: "select",
          required: true,
          options: COST_KINDS.map((kind) => ({
            value: kind,
            label: t(`operations.costKind.${kind}`),
          })),
        },
      ]}
      onClose={onClose}
      // P4b-B4: bağlanan araç masrafının payları masrafta kalır (sahip gönderilmez).
      onSubmit={(values) =>
        apiRequest("POST", `/shipment/shipments/${shipmentId}/costs`, {
          kind: values.kind,
          vehicleExpenseId: values.vehicleExpenseId,
        })
      }
      onSaved={onSaved}
    />
  );
}

/**
 * Gider carileri (sunucu: taşıyıcı, tedarikçi, personel; `ShipmentController` options): taşıyıcılar
 * başta ve önekli, kalanlar ad sırasıyla (P4b-F4 cari gruplama; seçenek türü yanıtta yok).
 */
export function groupedCostAccounts(
  costAccounts: { id: string; label: string }[],
  carriers: { id: string; label: string }[],
  carrierPrefix: string,
) {
  const carrierIds = new Set(carriers.map((carrier) => carrier.id));
  const collator = new Intl.Collator("tr");
  const byLabel = (a: { label: string }, b: { label: string }) =>
    collator.compare(a.label, b.label);
  return [
    ...costAccounts
      .filter((account) => carrierIds.has(account.id))
      .sort(byLabel)
      .map((account) => ({ value: account.id, label: `${carrierPrefix} · ${account.label}` })),
    ...costAccounts
      .filter((account) => !carrierIds.has(account.id))
      .sort(byLabel)
      .map((account) => ({ value: account.id, label: account.label })),
  ];
}

function AddCostDialog({
  shipmentId,
  legs,
  onClose,
  onSaved,
}: {
  shipmentId: string;
  /** Çok etaplı seferde etap seçilir (harcırahta etap sürücüsünün carisi, P9-B3). */
  legs: Shipment["legs"];
  onClose: () => void;
  /** "Kaydettikten sonra paylaştır" işaretliyse oluşan gider. */
  onSaved: (split: TripCost | null) => void;
}) {
  const { t } = useTranslation();
  const options = useShipmentOptions();
  const currencies = useCurrencies();
  const created = useRef<TripCost | null>(null);
  const setupError = options.error ?? currencies.error;
  if (!options.data || !currencies.data) {
    return (
      <DialogQueryFallback
        title={t("operations.action.addCost")}
        isPending={!setupError && (options.isPending || currencies.isPending)}
        error={setupError}
        onClose={onClose}
      />
    );
  }
  return (
    <FormDialog
      title={t("operations.action.addCost")}
      fields={[
        {
          name: "kind",
          label: t("operations.field.costKind"),
          type: "select",
          required: true,
          options: ADD_COST_KINDS.map((kind) => ({
            value: kind,
            label: t(`operations.costKind.${kind}`),
          })),
          helperText: t("operations.fuelSingleSource"),
        },
        {
          name: "accountId",
          label: t("operations.field.account"),
          type: "select",
          options: groupedCostAccounts(
            options.data.costAccounts,
            options.data.carriers,
            t("costs.tripCost.carrierPrefix"),
          ),
          helperText: `${t("costs.tripCost.accountHelp")} ${t("operations.tripCostVat.perDiemAccountHelp")}`,
        },
        ...(legs && legs.length > 1
          ? [
              {
                name: "legId",
                label: t("operations.tripCostVat.leg"),
                type: "select" as const,
                options: legs.map((leg) => ({
                  value: leg.id,
                  label: [
                    t("operations.tripCostVat.legOption", {
                      sequence: leg.sequenceNo,
                      origin: leg.origin,
                      destination: leg.destination,
                    }),
                    leg.driverName,
                  ]
                    .filter(Boolean)
                    .join(" · "),
                })),
              },
            ]
          : []),
        { name: "amount", label: t("operations.field.net"), type: "amount", required: true },
        {
          name: "vatRate",
          label: t("operations.tripCostVat.vatRate"),
          type: "amount",
          helperText: t("operations.tripCostVat.vatRateHelp"),
        },
        {
          name: "currency",
          label: t("finance.field.currency"),
          type: "select",
          required: true,
          defaultValue: "TRY",
          options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
        },
        // DA-20b P5b: kur para biriminin yanında; boşsa o günün kuru (günlük elle kur → TCMB).
        {
          name: "exchangeRate",
          label: t("finance.field.rate"),
          type: "amount",
          helperText: t("finance.field.rateHint"),
        },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        { name: "description", label: t("finance.field.description") },
        {
          name: "split",
          label: t("costs.share.splitAfter"),
          type: "checkbox",
          helperText: t("costs.share.splitAfterHelp"),
        },
      ]}
      notice={(values) => {
        const gross = grossOf(values.amount, values.vatRate);
        return (
          <>
            {gross !== null && (
              <Typography variant="body2">
                {t("operations.tripCostVat.gross", { amount: formatAmount(gross) })}
              </Typography>
            )}
            <DailyRateNotice
              date={String(values.date ?? "")}
              currency={String(values.currency ?? "")}
              amount={String(values.amount ?? "")}
              enteredRate={String(values.exchangeRate ?? "")}
            />
          </>
        );
      }}
      onClose={onClose}
      onSubmit={async (values, flags) => {
        const cost = await apiRequest<TripCost>("POST", `/shipment/shipments/${shipmentId}/costs`, {
          kind: values.kind,
          accountId: orNull(values.accountId),
          legId: orNull(values.legId),
          vatRate: orNull(values.vatRate),
          money: { amount: values.amount, currency: values.currency },
          exchangeRate: orNull(values.exchangeRate),
          date: values.date,
          description: orNull(values.description),
        });
        created.current = flags.split ? cost : null;
        return cost;
      }}
      onSaved={() => onSaved(created.current)}
    />
  );
}

/**
 * Gider eklenebilir mi (P9-B5): iptal edilmemiş ve geçerli faturası olmayan her sefer, kapanmış olsa
 * da. Kapanmış seferde fatura sorgusu (InvoiceSection ile aynı anahtar) bitene kadar eklenemez.
 */
export function useCanAddCost(shipment: Shipment) {
  const closed = shipment.status === "CLOSED";
  const invoices = useQuery({
    queryKey: ["shipment", "invoices", shipment.id],
    queryFn: () => apiGet<FreightInvoice[]>(`/shipment/shipments/${shipment.id}/invoices`),
    enabled: closed,
  });
  if (shipment.status === "CANCELLED" || shipment.status === "INVOICED") {
    return false;
  }
  if (!closed) {
    return true;
  }
  return invoices.data !== undefined && !invoices.data.some((row) => row.status === "ISSUED");
}

const AUTO_COST_KINDS = new Set([
  "FUEL_ALLOCATED",
  "FIXED_SHARE",
  "DRIVER_ENTITLEMENT",
  "DRIVER_TRIP_FEE",
  "RECOVERED",
]);

const COMPACT_ACTION_SX = {
  minWidth: 0,
  minHeight: 26,
  px: 0.65,
  fontSize: 12,
  whiteSpace: "nowrap",
} as const;

export function CostsSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canFinancial = useCan("FINANCIAL_VIEW");
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const canFleetEdit = useCan("FLEET_EDIT");
  const open = useCanAddCost(shipment);
  const [dialog, setDialog] = useState<"add" | "link" | "fuel" | null>(null);
  // P4b-F4: paylaştırılan sefer gideri (sunucu araç masrafına bağlıysa kaynağı masrafa çevirir).
  const [sharing, setSharing] = useState<TripCost | null>(null);
  // P6-F2 (D-22): gider onayı / ters kayıt / reddetme diyaloğu.
  const [action, setAction] = useState<{
    cost: TripCost;
    kind: "approve" | "reverse" | "reject";
  } | null>(null);
  const costs = useQuery({
    queryKey: ["shipment", "costs", shipment.id],
    queryFn: () => apiGet<TripCost[]>(`/shipment/shipments/${shipment.id}/costs`),
  });
  const profit = useQuery({
    queryKey: ["shipment", "profit", shipment.id],
    queryFn: () => apiGet<Profit>(`/shipment/shipments/${shipment.id}/profit`),
  });
  const refresh = () => {
    setDialog(null);
    setSharing(null);
    setAction(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
  };
  const costLabel = (c: TripCost) =>
    [t(`operations.costKind.${c.kind}`, { defaultValue: c.kind }), c.accountName]
      .filter(Boolean)
      .join(" · ");
  const confirmDelete = useConfirm({
    title: t("ztoFinans:modal.deleteTitle"),
    confirm: t("common.delete"),
    cancel: t("common.cancel"),
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/shipment/costs/${id}`),
    onSuccess: refresh,
  });
  const breakdown = profit.data?.costBreakdown ?? [];
  const totalCostNum = profit.data ? Number(profit.data.costTl) : 0;
  const marginNum = profit.data?.marginTl != null ? Number(profit.data.marginTl) : null;

  return (
    <Stack spacing={2.5}>
      {canFinancial && profit.data && (
        <Box
          sx={{
            display: "grid",
            gridTemplateColumns: { xs: "1fr", sm: "repeat(3, minmax(0, 1fr))" },
            gap: 1.5,
          }}
        >
          <Paper
            variant="outlined"
            sx={{
              p: 1.5,
              borderRadius: 1.5,
              borderTop: `3px solid ${TOKENS.primary.main}`,
              bgcolor: "#ffffff",
            }}
          >
            <Typography sx={LABEL_SX}>
              {t("operations.field.revenue")}
              {!profit.data.invoiced && ` (${t("operations.field.estimated")})`}
            </Typography>
            <Typography sx={{ ...VALUE_SX, fontSize: 17, mt: 0.5 }}>
              {profit.data.revenueTl === null ? "—" : `${formatAmount(profit.data.revenueTl)} TL`}
            </Typography>
          </Paper>
          <Paper
            variant="outlined"
            sx={{
              p: 1.5,
              borderRadius: 1.5,
              borderTop: `3px solid ${TOKENS.box.topLine.default}`,
              bgcolor: "#ffffff",
            }}
          >
            <Typography sx={LABEL_SX}>{t("operations.field.cost")}</Typography>
            <Typography sx={{ ...VALUE_SX, fontSize: 17, mt: 0.5 }}>
              {`${formatAmount(profit.data.costTl)} TL`}
            </Typography>
          </Paper>
          <Paper
            variant="outlined"
            sx={{
              p: 1.5,
              borderRadius: 1.5,
              borderTop: `3px solid ${marginNum !== null && marginNum < 0 ? TOKENS.error : TOKENS.success}`,
              bgcolor: "#ffffff",
            }}
          >
            <Typography sx={LABEL_SX}>{t("operations.field.margin")}</Typography>
            <Stack direction="row" spacing={1} sx={{ alignItems: "baseline", mt: 0.5 }}>
              <Typography
                sx={{
                  ...VALUE_SX,
                  fontSize: 17,
                  color:
                    marginNum === null
                      ? TOKENS.text.primary
                      : marginNum < 0
                        ? TOKENS.error
                        : TOKENS.success,
                }}
              >
                {profit.data.marginTl === null ? "—" : `${formatAmount(profit.data.marginTl)} TL`}
              </Typography>
              {profit.data.marginPercent !== null && (
                <Chip
                  size="small"
                  color={marginNum !== null && marginNum < 0 ? "error" : "success"}
                  label={`%${formatAmount(profit.data.marginPercent)}`}
                />
              )}
            </Stack>
          </Paper>
        </Box>
      )}
      <Box>
        <SectionHeader title={t("operations.sections.costs")}>
          {canDispatch && open && (
            <>
              <Button variant="outlined" onClick={() => setDialog("link")}>
                {t("operations.action.linkExpense")}
              </Button>
              {canFleetEdit && legVehiclesOf(shipment).length > 0 && (
                <Button variant="outlined" onClick={() => setDialog("fuel")}>
                  {t("operations.profitTab.addFuel")}
                </Button>
              )}
              <Button variant="outlined" onClick={() => setDialog("add")}>
                {t("operations.action.addCost")}
              </Button>
            </>
          )}
        </SectionHeader>
        {dialog === "fuel" && (
          <ShipmentFuelDialog shipment={shipment} onClose={() => setDialog(null)} />
        )}
        <QueryState
          isPending={costs.isPending}
          error={costs.error ?? (canFinancial ? profit.error : null)}
        />
        {confirmDelete.dialog}
        {remove.isError && <ErrorState error={remove.error} />}
        {costs.data && (
          <Box
            sx={{
              "& .MuiTableCell-head": { fontSize: 11, px: 0.85, lineHeight: 1.2 },
              "& .MuiTableCell-body": {
                fontSize: 12.5,
                px: 0.85,
                fontVariantNumeric: "tabular-nums",
              },
            }}
          >
            <DataTable
              rows={costs.data}
              rowKey={(cost) => cost.id}
              empty={{
                title: t("operations.tripCostVat.emptyTitle"),
                description:
                  canFinancial && breakdown.length > 0
                    ? t("operations.tripCostVat.emptyWithBreakdown")
                    : undefined,
              }}
              columns={[
                {
                  header: t("operations.field.costKind"),
                  render: (c) => (
                    <Box component="span" sx={{ fontWeight: 600, whiteSpace: "nowrap" }}>
                      {t(`operations.costKind.${c.kind}`)}
                    </Box>
                  ),
                },
                {
                  header: t("operations.field.account"),
                  render: (c) => c.accountName ?? t("operations.field.expense"),
                },
                {
                  header: t("finance.field.description"),
                  render: (c) => c.description || "—",
                },
                {
                  header: t("finance.definitions.status"),
                  render: (c) =>
                    c.status ? (
                      <Chip
                        size="small"
                        color={c.status === "POSTED" ? "success" : "default"}
                        label={t(`ztoFinans:salesTruckExpenses.mui.costStatus.${c.status}`)}
                      />
                    ) : null,
                },
                // P5-F3: FINANCIAL_VIEW yoksa sunucu tutarları null döner; tutar sütunları hiç çizilmez.
                ...(canFinancial
                  ? ([
                      {
                        // 12.7 §5.8: cariye yazılan tutar (net + KDV − tevkifat − kesinti); ipucunda kırılım.
                        header: t("finance.field.amount"),
                        align: "right",
                        render: (c) => {
                          const payable = {
                            amount: c.payableAmount ?? c.money.amount,
                            currency: c.money.currency,
                          };
                          return (
                            <Tooltip
                              title={t("ztoFinans:salesTruckExpenses.mui.breakdown", {
                                net: formatAmount(c.money.amount),
                                vat: formatAmount(c.vatAmount ?? "0"),
                                withholding: formatAmount(c.withholdingAmount ?? "0"),
                                deduction: formatAmount(c.deductionAmount ?? "0"),
                              })}
                            >
                              <Box component="span" sx={{ whiteSpace: "nowrap" }}>
                                {formatMoney(payable)}
                              </Box>
                            </Tooltip>
                          );
                        },
                      },
                      {
                        header: t("operations.field.tlAmount"),
                        align: "right",
                        render: (c) => (
                          <Box component="span" sx={{ whiteSpace: "nowrap", fontWeight: 600 }}>
                            {formatAmount(c.tlAmount)}
                          </Box>
                        ),
                      },
                    ] as Column<TripCost>[])
                  : []),
                {
                  // P4-UI2b (1.40): masrafın sahibi; faturaya eklenmiş gider değişmez, silinmez.
                  id: "rebill",
                  header: t("operations.rebill.owner"),
                  render: (c) => (
                    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "nowrap" }}>
                      <Chip
                        size="small"
                        variant="outlined"
                        color={c.rebill === "CUSTOMER" ? "warning" : "default"}
                        label={t(`operations.rebill.ownerValue.${c.rebill ?? "OURS"}`)}
                      />
                      {c.rebillInvoiceId && (
                        <Chip
                          size="small"
                          color="success"
                          label={t("operations.rebill.invoiced")}
                        />
                      )}
                    </Stack>
                  ),
                },
                {
                  header: t("common.actions"),
                  align: "right",
                  render: (c) => (
                    <Stack
                      direction="row"
                      spacing={0.25}
                      sx={{ justifyContent: "flex-end", alignItems: "center", flexWrap: "nowrap" }}
                    >
                      {canDispatch && !c.rebillInvoiceId && c.kind !== "SUBCONTRACTOR" && (
                        <Button
                          size="small"
                          sx={COMPACT_ACTION_SX}
                          aria-label={t("costs.share.actionFor", { name: costLabel(c) })}
                          onClick={() => setSharing(c)}
                        >
                          {t("costs.share.action")}
                        </Button>
                      )}
                      {canInvoice && c.status === "OPEN" && (
                        <>
                          <Button
                            size="small"
                            sx={COMPACT_ACTION_SX}
                            aria-label={t("shipmentMovements.cost.approveFor", {
                              name: costLabel(c),
                            })}
                            onClick={() => setAction({ cost: c, kind: "approve" })}
                          >
                            {t("shipmentMovements.cost.approve")}
                          </Button>
                          <Button
                            size="small"
                            color="error"
                            sx={COMPACT_ACTION_SX}
                            aria-label={t("shipmentMovements.cost.rejectFor", {
                              name: costLabel(c),
                            })}
                            onClick={() => setAction({ cost: c, kind: "reject" })}
                          >
                            {t("shipmentMovements.cost.reject")}
                          </Button>
                        </>
                      )}
                      {canInvoice && c.status === "POSTED" && (
                        <Button
                          size="small"
                          color="error"
                          sx={COMPACT_ACTION_SX}
                          aria-label={t("shipmentMovements.cost.reverseFor", {
                            name: costLabel(c),
                          })}
                          onClick={() => setAction({ cost: c, kind: "reverse" })}
                        >
                          {t("shipmentMovements.cost.reverse")}
                        </Button>
                      )}
                      {c.postedAt || (c.status && c.status !== "OPEN") ? (
                        <Typography variant="caption" color="text.secondary" noWrap>
                          {t("operations.field.posted")}
                        </Typography>
                      ) : canDispatch &&
                        open &&
                        c.kind !== "SUBCONTRACTOR" &&
                        !c.rebillInvoiceId ? (
                        <Button
                          size="small"
                          color="error"
                          sx={COMPACT_ACTION_SX}
                          disabled={remove.isPending}
                          aria-label={`${t("common.delete")}: ${costLabel(c)}`}
                          onClick={async () => {
                            if (await confirmDelete.ask(t("ztoFinans:modal.deleteQuestion"))) {
                              remove.mutate(c.id);
                            }
                          }}
                        >
                          {t("common.delete")}
                        </Button>
                      ) : null}
                    </Stack>
                  ),
                },
              ]}
            />
          </Box>
        )}
      </Box>
      {canFinancial && profit.data && breakdown.length > 0 && (
        <Paper
          variant="outlined"
          sx={{ borderRadius: 1.5, overflow: "hidden", bgcolor: "#ffffff" }}
        >
          <Stack
            direction="row"
            sx={{
              px: 2,
              py: 1.1,
              alignItems: "center",
              justifyContent: "space-between",
              bgcolor: TOKENS.dialog.band,
              borderBottom: `1px solid ${TOKENS.divider}`,
            }}
          >
            <Typography sx={{ fontSize: 13.5, fontWeight: 700 }}>
              {t("operations.tripCostVat.breakdown")}
            </Typography>
            <Typography
              sx={{
                fontSize: 12.5,
                fontWeight: 700,
                color: TOKENS.text.secondary,
                fontVariantNumeric: "tabular-nums",
              }}
            >
              {`${t("operations.tripCostVat.totalCost")}: ${formatAmount(profit.data.costTl)} TL`}
            </Typography>
          </Stack>
          <Box
            component="ul"
            aria-label={t("operations.tripCostVat.breakdown")}
            sx={{ m: 0, p: 0, listStyle: "none" }}
          >
            {breakdown.map((share, index) => {
              const amountNum = Number(share.costTl);
              const pct =
                totalCostNum > 0 && amountNum > 0
                  ? Math.round((amountNum / totalCostNum) * 10000) / 100
                  : null;
              const isAuto = AUTO_COST_KINDS.has(share.kind);
              return (
                <Box
                  component="li"
                  key={share.kind}
                  sx={{
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "space-between",
                    gap: 1.5,
                    px: 2,
                    py: 1,
                    borderBottom:
                      index < breakdown.length - 1 ? `1px solid ${TOKENS.divider}` : "none",
                  }}
                >
                  <Stack
                    direction="row"
                    spacing={1}
                    useFlexGap
                    sx={{ alignItems: "center", flexWrap: "wrap", minWidth: 0 }}
                  >
                    <Typography sx={{ fontSize: 12.5, color: TOKENS.text.primary }}>
                      {t(`operations.costKind.${share.kind}`, { defaultValue: share.kind })}
                    </Typography>
                    <Chip
                      size="small"
                      variant="outlined"
                      color={isAuto ? "info" : "default"}
                      label={
                        isAuto
                          ? t("operations.tripCostVat.autoShare")
                          : t("operations.tripCostVat.directCost")
                      }
                    />
                  </Stack>
                  <Stack
                    direction="row"
                    spacing={1.25}
                    sx={{ alignItems: "baseline", flexShrink: 0, whiteSpace: "nowrap" }}
                  >
                    {pct !== null && (
                      <Typography
                        variant="caption"
                        color="text.secondary"
                        sx={{ fontVariantNumeric: "tabular-nums" }}
                      >
                        %{formatAmount(pct)}
                      </Typography>
                    )}
                    <Typography
                      sx={{
                        fontSize: 12.5,
                        fontWeight: 600,
                        fontVariantNumeric: "tabular-nums",
                        color: amountNum < 0 ? TOKENS.success : TOKENS.text.primary,
                      }}
                    >
                      {formatAmount(share.costTl)} TL
                    </Typography>
                  </Stack>
                </Box>
              );
            })}
          </Box>
        </Paper>
      )}
      {dialog === "add" && (
        <AddCostDialog
          shipmentId={shipment.id}
          legs={shipment.legs}
          onClose={() => setDialog(null)}
          onSaved={(split) => {
            refresh();
            setSharing(split);
          }}
        />
      )}
      {action?.kind === "approve" && (
        <ApproveCostDialog
          costId={action.cost.id}
          onClose={() => setAction(null)}
          onSaved={refresh}
        />
      )}
      {(action?.kind === "reverse" || action?.kind === "reject") && (
        <ReverseCostDialog
          costId={action.cost.id}
          reject={action.kind === "reject"}
          onClose={() => setAction(null)}
          onSaved={refresh}
        />
      )}
      {sharing && (
        <CostSharesDialog
          sourceType="TRIP_COST"
          sourceId={sharing.id}
          name={costLabel(sharing)}
          onClose={() => setSharing(null)}
        />
      )}
      {dialog === "link" && (
        <LinkExpenseDialog
          shipmentId={shipment.id}
          onClose={() => setDialog(null)}
          onSaved={refresh}
        />
      )}
    </Stack>
  );
}
