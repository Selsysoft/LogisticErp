import { Alert, Box, Button, Chip, Stack, Tooltip, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useCan,
  useCurrencies,
} from "../finance/common";
import { orNull } from "../crm/common";
import { useShipmentOptions } from "./common";
import { InvoiceLinesTable, IssueInvoiceDialog } from "./InvoiceDialogs";
import { rebillBody, rebillFields, rebillSummaryText } from "./rebill";
import { FreightInvoice, LinkableExpense, Profit, Shipment, TripCost } from "./types";

const COST_KINDS = ["FUEL", "TOLL", "PER_DIEM", "OTHER"];
const DEFAULT_DUE_DAYS = 30;

export function InvoiceSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const [dialog, setDialog] = useState<"issue" | "cancel" | "close" | null>(null);
  const invoice = useQuery({
    queryKey: ["shipment", "invoice", shipment.id],
    queryFn: async () =>
      (await apiGet<FreightInvoice | undefined>(`/shipment/shipments/${shipment.id}/invoice`)) ??
      null,
  });
  const pdf = useMutation({
    mutationFn: (row: FreightInvoice) =>
      apiDownload(`/shipment/invoices/${row.id}/pdf`, `${row.number}.pdf`),
  });
  const refresh = () => {
    setDialog(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
    void client.invalidateQueries({ queryKey: ["finance"] });
  };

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
      </SectionHeader>
      <QueryState isPending={invoice.isPending} error={invoice.error} />
      {pdf.isError && <ErrorState error={pdf.error} />}
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("operations.notice.notLegalInvoice")}
      </Alert>
      {invoice.data && (
        <DataTable
          rows={[invoice.data]}
          rowKey={(row) => row.id}
          columns={[
            { header: t("finance.field.number"), render: (r) => r.number },
            {
              header: t("operations.field.invoiceDate"),
              render: (r) => formatDate(r.invoiceDate),
            },
            { header: t("operations.field.dueDate"), render: (r) => formatDate(r.dueDate) },
            { header: t("crm.field.net"), align: "right", render: (r) => formatMoney(r.net) },
            { header: t("crm.field.vat"), align: "right", render: (r) => formatMoney(r.vat) },
            {
              header: t("crm.field.withholding"),
              align: "right",
              render: (r) => formatMoney(r.withholding),
            },
            { header: t("crm.field.total"), align: "right", render: (r) => formatMoney(r.total) },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) => (
                <Button size="small" onClick={() => pdf.mutate(r)}>
                  {t("operations.action.pdf")}
                </Button>
              ),
            },
          ]}
        />
      )}
      {invoice.data && <InvoiceLinesTable invoiceId={invoice.data.id} />}
      {dialog === "issue" && (
        <IssueInvoiceDialog shipment={shipment} onClose={() => setDialog(null)} onSaved={refresh} />
      )}
      {dialog === "cancel" && invoice.data && (
        <FormDialog
          title={t("operations.action.cancelInvoice")}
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
            apiRequest("POST", `/shipment/invoices/${invoice.data?.id}/cancel`, {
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
  const options = useShipmentOptions();
  const expenses = useQuery({
    queryKey: ["shipment", "linkable", shipmentId],
    queryFn: () => apiGet<LinkableExpense[]>(`/shipment/shipments/${shipmentId}/linkable-expenses`),
  });
  if (!expenses.data) {
    return expenses.error ? <ErrorState error={expenses.error} /> : null;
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
        // Boş sahip: araç masrafındaki değer alınır (sunucu varsayılanı).
        ...rebillFields(t, options.data?.customers ?? [], { optional: true }),
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", `/shipment/shipments/${shipmentId}/costs`, {
          kind: values.kind,
          vehicleExpenseId: values.vehicleExpenseId,
          ...rebillBody(values),
        })
      }
      onSaved={onSaved}
    />
  );
}

function AddCostDialog({
  shipmentId,
  onClose,
  onSaved,
}: {
  shipmentId: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const options = useShipmentOptions();
  const currencies = useCurrencies();
  if (!options.data || !currencies.data) {
    return null;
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
          options: COST_KINDS.map((kind) => ({
            value: kind,
            label: t(`operations.costKind.${kind}`),
          })),
        },
        {
          name: "accountId",
          label: t("operations.field.account"),
          type: "select",
          required: true,
          options: options.data.costAccounts.map((a) => ({ value: a.id, label: a.label })),
          helperText:
            "Gideri bağlayacağınız müşteri veya taşıyıcı/tedarikçi firmayı seçin. Sürücü personel kayıtları bu listede yer almaz.",
        },
        { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
        {
          name: "currency",
          label: t("finance.field.currency"),
          type: "select",
          required: true,
          defaultValue: "TRY",
          options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
        },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        { name: "description", label: t("finance.field.description") },
        ...rebillFields(t, options.data.customers),
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", `/shipment/shipments/${shipmentId}/costs`, {
          kind: values.kind,
          accountId: values.accountId,
          money: { amount: values.amount, currency: values.currency },
          date: values.date,
          description: orNull(values.description),
          ...rebillBody(values),
        })
      }
      onSaved={onSaved}
    />
  );
}

export function CostsSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const open = shipment.status !== "CLOSED" && shipment.status !== "CANCELLED";
  const [dialog, setDialog] = useState<"add" | "link" | null>(null);
  const [rebilling, setRebilling] = useState<TripCost | null>(null);
  const options = useShipmentOptions();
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
    setRebilling(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
  };
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/shipment/costs/${id}`),
    onSuccess: refresh,
  });

  return (
    <Box>
      <SectionHeader title={t("operations.sections.costs")}>
        {canDispatch && open && (
          <>
            <Button variant="outlined" onClick={() => setDialog("link")}>
              {t("operations.action.linkExpense")}
            </Button>
            <Button variant="outlined" onClick={() => setDialog("add")}>
              {t("operations.action.addCost")}
            </Button>
          </>
        )}
      </SectionHeader>
      <QueryState isPending={costs.isPending} error={costs.error} />
      {remove.isError && <ErrorState error={remove.error} />}
      {costs.data && (
        <DataTable
          rows={costs.data}
          rowKey={(cost) => cost.id}
          columns={[
            {
              header: t("operations.field.costKind"),
              render: (c) => t(`operations.costKind.${c.kind}`),
            },
            {
              header: t("operations.field.account"),
              render: (c) => c.accountName ?? t("operations.field.expense"),
            },
            { header: t("finance.field.description"), render: (c) => c.description },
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
                    <span>{formatMoney(payable)}</span>
                  </Tooltip>
                );
              },
            },
            {
              header: t("operations.field.tlAmount"),
              align: "right",
              render: (c) => formatAmount(c.tlAmount),
            },
            {
              // P4-UI2b (1.40): masrafın sahibi; faturaya eklenmiş gider değişmez, silinmez.
              id: "rebill",
              header: t("operations.rebill.owner"),
              render: (c) => (
                <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                  <Chip
                    size="small"
                    variant="outlined"
                    color={c.rebill === "CUSTOMER" ? "warning" : "default"}
                    label={t(`operations.rebill.ownerValue.${c.rebill ?? "OURS"}`)}
                  />
                  {c.rebillInvoiceId && (
                    <Chip size="small" color="success" label={t("operations.rebill.invoiced")} />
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
                  spacing={0.5}
                  useFlexGap
                  sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}
                >
                  {canDispatch && !c.rebillInvoiceId && c.kind !== "SUBCONTRACTOR" && (
                    <Button size="small" onClick={() => setRebilling(c)}>
                      {t("operations.rebill.change")}
                    </Button>
                  )}
                  {c.postedAt || (c.status && c.status !== "OPEN") ? (
                    t("operations.field.posted")
                  ) : canDispatch && open && c.kind !== "SUBCONTRACTOR" && !c.rebillInvoiceId ? (
                    <Button size="small" color="error" onClick={() => remove.mutate(c.id)}>
                      {t("common.delete")}
                    </Button>
                  ) : null}
                </Stack>
              ),
            },
          ]}
        />
      )}
      {profit.data && (
        <Stack direction="row" spacing={3} useFlexGap sx={{ mt: 2, flexWrap: "wrap" }}>
          <Typography variant="body2">
            {t("operations.field.revenue")}:{" "}
            {profit.data.revenueTl === null ? "—" : formatAmount(profit.data.revenueTl)}
            {!profit.data.invoiced && ` (${t("operations.field.estimated")})`}
          </Typography>
          <Typography variant="body2">
            {t("operations.field.cost")}: {formatAmount(profit.data.costTl)}
          </Typography>
          <Typography variant="subtitle2">
            {t("operations.field.margin")}:{" "}
            {profit.data.marginTl === null ? "—" : formatAmount(profit.data.marginTl)}
            {profit.data.marginPercent !== null && ` (%${formatAmount(profit.data.marginPercent)})`}
          </Typography>
        </Stack>
      )}
      {dialog === "add" && (
        <AddCostDialog shipmentId={shipment.id} onClose={() => setDialog(null)} onSaved={refresh} />
      )}
      {rebilling && (
        <FormDialog
          title={t("operations.rebill.change")}
          fields={rebillFields(t, options.data?.customers ?? []).map((field) => ({
            ...field,
            defaultValue:
              field.name === "rebill"
                ? (rebilling.rebill ?? "OURS")
                : rebilling.rebill === "CUSTOMER"
                  ? (rebilling.rebillAccountId ?? "")
                  : "",
          }))}
          onClose={() => setRebilling(null)}
          onSubmit={(values) =>
            apiRequest("PUT", `/shipment/costs/${rebilling.id}/rebill`, rebillBody(values))
          }
          onSaved={refresh}
        />
      )}
      {dialog === "link" && (
        <LinkExpenseDialog
          shipmentId={shipment.id}
          onClose={() => setDialog(null)}
          onSaved={refresh}
        />
      )}
    </Box>
  );
}
