import { Alert, Button, Stack } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useCallback, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { companyOfBranch } from "./branchOptions";
import {
  type Column,
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  today,
  useAccounts,
  useBranchOptions,
  useCan,
  useCompanyName,
  useConfirm,
  useCurrencies,
  useMultiCompany,
} from "./common";
import { withCompany } from "./companyQuery";
import { useInvoiceGaps } from "./fundApi";
import { useListEmpty } from "./listEmpty";
import { gapsForCompany, invoiceGapText, type Translate } from "./settlementWarnings";
import { Invoice, Page } from "./types";

const STATUSES = ["OPEN", "CANCELLED"];
const SEARCH_KEY = "ara";

/**
 * Alış faturası listesi süzgeci: durum, cari, iş yeri, şirket, tarih, arama. ≤ 200 kayıtta istemcide
 * (P4-UI1a); fazlasında aynı parametreler uca gider ve tablo sunucu sayfalıdır. Şirket kartı
 * `companyIds` kullanır (`companyId` aktif şirket parametresidir).
 */
function useInvoiceFilter(multiCompany: boolean): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("finance.field.status"),
    },
    cards: [
      {
        field: "account",
        urlKey: "cari",
        apiParam: "accountId",
        label: t("finance.field.account"),
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
      ...(multiCompany
        ? [
            {
              field: "company",
              urlKey: "sirket",
              apiParam: "companyIds",
              label: t("finance.field.company"),
            },
          ]
        : []),
    ],
    dateRange: {
      label: t("finance.field.invoiceDate"),
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

type GapTarget = { accountId: string; companyId: string | null; currency: string };

/** Fatura girişi formundaki cari/iş yeri/para birimi seçimi (eksik fatura notu için). */
function gapTarget(
  values: Record<string, string | boolean>,
  companyOf: (branchId: string) => string | undefined,
): GapTarget | null {
  const accountId = typeof values.accountId === "string" ? values.accountId : "";
  const branchId = typeof values.branchId === "string" ? values.branchId : "";
  const currency = typeof values.currency === "string" ? values.currency : "";
  if (!accountId || !currency) return null;
  return { accountId, companyId: (branchId && companyOf(branchId)) || null, currency };
}

export function InvoicesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canPost = useCan("FINANCE_PAYMENT_CREATE");
  const accounts = useAccounts();
  const { branches, optionsFor } = useBranchOptions();
  const companyId = useActiveCompanyId();
  const multiCompany = useMultiCompany();
  const companyName = useCompanyName();
  const currencies = useCurrencies();
  const [adding, setAdding] = useState(false);
  // Eksik fatura notu (K-12.2-4 "fatura giriş ekranı"): cari + iş yerinin şirketi + para birimi.
  const [target, setTarget] = useState<GapTarget | null>(null);
  const targetKey = target ? `${target.accountId}|${target.companyId}|${target.currency}` : "";
  const onValuesChange = useCallback(
    (values: Record<string, string | boolean>) => {
      const next = gapTarget(values, (id) => companyOfBranch(branches.data, id));
      const key = next ? `${next.accountId}|${next.companyId}|${next.currency}` : "";
      setTarget((current) => {
        const currentKey = current
          ? `${current.accountId}|${current.companyId}|${current.currency}`
          : "";
        return currentKey === key ? current : next;
      });
    },
    [branches.data],
  );
  const gaps = useInvoiceGaps(
    { companyId: target?.companyId ?? undefined, side: "PAYABLE" },
    { enabled: adding && target !== null },
  );
  const gapRows =
    target && targetKey
      ? gapsForCompany(gaps.data, target.companyId, {
          accountId: target.accountId,
          side: "PAYABLE",
          currency: target.currency,
        })
      : [];
  const translate: Translate = (key, values) => t(key, values);

  const cancel = useMutation({
    mutationFn: (id: string) =>
      apiRequest("POST", `/finance/purchase-invoices/${id}/cancel`, { date: today() }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["finance"] }),
  });
  // P4b-F5: iptal onaysız çalışmaz (fatura no + tutar + ters kayıt notu).
  const confirm = useConfirm({
    title: t("finance.listing.cancelInvoiceTitle"),
    confirm: t("finance.listing.cancelInvoiceOk"),
    cancel: t("finance.listing.confirmCancel"),
  });
  const askCancel = async (invoice: Invoice) => {
    const ok = await confirm.ask(
      t("finance.listing.cancelInvoiceBody", {
        number: invoice.number,
        amount: formatMoney(invoice.total),
      }),
    );
    if (ok) cancel.mutate(invoice.id);
  };
  const accountName = (id: string) => accounts.data?.find((a) => a.id === id)?.name ?? "—";
  const branchName = (id: string) => branches.data?.find((b) => b.id === id)?.name ?? "—";
  const config = useInvoiceFilter(multiCompany);
  const accessors: ClientFacetAccessors<Invoice> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`finance.invoiceStatus.${v}`),
        options: STATUSES,
      },
      account: { value: (r) => r.accountId, label: accountName },
      branch: { value: (r) => r.branchId, label: branchName },
      company: { value: (r) => r.companyId, label: (v) => companyName(v) },
    },
    date: (r) => r.invoiceDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.number} ${accountName(r.accountId)} ${r.description ?? ""}`,
    },
  };
  const list = useHybridList({
    queryKey: ["finance", "invoices", companyId],
    fetchPage: (query) =>
      apiGet<Page<Invoice>>(withCompany(`/finance/purchase-invoices?${query}`, companyId)),
    sort: "invoiceDate,desc",
    config,
    accessors,
  });
  const empty = useListEmpty(config, {
    title: t("finance.listing.invoicesEmpty"),
    description: t("finance.listing.invoicesEmptyHint"),
    action: canPost ? (
      <Button variant="contained" onClick={() => setAdding(true)}>
        {t("finance.action.newInvoice")}
      </Button>
    ) : undefined,
  });
  const columns: Column<Invoice>[] = [
    { header: t("finance.field.number"), render: (r) => r.number },
    ...(multiCompany
      ? [{ header: t("finance.field.company"), render: (r: Invoice) => companyName(r.companyId) }]
      : []),
    { header: t("finance.field.account"), render: (r) => accountName(r.accountId) },
    { header: t("finance.field.invoiceDate"), render: (r) => formatDate(r.invoiceDate) },
    { header: t("finance.field.dueDate"), render: (r) => formatDate(r.dueDate) },
    {
      header: t("finance.field.status"),
      render: (r) => t(`finance.invoiceStatus.${r.status}`),
    },
    {
      header: t("finance.field.total"),
      align: "right",
      render: (r) => formatMoney(r.total),
    },
    {
      header: t("common.actions"),
      align: "right",
      render: (r) =>
        canPost &&
        r.status === "OPEN" && (
          <Button
            size="small"
            color="error"
            disabled={cancel.isPending}
            aria-label={`${r.number} ${t("finance.action.cancelInvoice")}`}
            onClick={() => void askCancel(r)}
          >
            {t("finance.action.cancelInvoice")}
          </Button>
        ),
    },
  ];

  return (
    <>
      <SectionHeader title={t("finance.tabs.invoices")}>
        <UrlSearchField id="fatura-ara" urlKey={SEARCH_KEY} label={t("finance.field.search")} />
        {canPost && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("finance.action.newInvoice")}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar id="fatura-suzgec" config={config} client={list.state} />
      {cancel.isError && <ErrorState error={cancel.error} />}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          columns={columns}
          pagination={list.pagination}
          empty={empty}
        />
      )}
      {confirm.dialog}
      {adding && (
        <FormDialog
          title={t("finance.action.newInvoice")}
          fields={[
            {
              name: "accountId",
              label: t("finance.field.account"),
              type: "select",
              required: true,
              options: (accounts.data ?? [])
                .filter((a) => a.type === "SUPPLIER" || a.type === "CARRIER")
                .map((a) => ({ value: a.id, label: `${a.code} · ${a.name}` })),
            },
            {
              name: "branchId",
              label: t("finance.field.branch"),
              type: "select",
              required: true,
              options: optionsFor(),
            },
            { name: "number", label: t("finance.field.number"), required: true },
            {
              name: "invoiceDate",
              label: t("finance.field.invoiceDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "dueDate",
              label: t("finance.field.dueDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "net", label: t("finance.field.net"), type: "amount", required: true },
            { name: "vat", label: t("finance.field.vat"), type: "amount", required: true },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "TRY",
              options: (currencies.data ?? []).map((c) => ({ value: c.code, label: c.code })),
            },
            { name: "description", label: t("finance.field.description") },
            {
              name: "exchangeRate",
              label: t("finance.field.rate"),
              type: "amount",
              helperText: t("finance.field.rateHint"),
            },
          ]}
          onValuesChange={onValuesChange}
          notice={() =>
            gapRows.length > 0 ? (
              <Stack spacing={0.5}>
                {gapRows.map((gap) => (
                  <Alert
                    key={`${gap.side}-${gap.currency}-${gap.companyId ?? ""}`}
                    severity="warning"
                    variant="outlined"
                    role="note"
                    sx={{ py: 0, fontSize: 13 }}
                  >
                    {invoiceGapText(
                      gap,
                      (amount, currency) => `${formatAmount(amount)} ${currency}`,
                      translate,
                    )}{" "}
                    {t("finance.warning.invoiceEntryNote")}
                  </Alert>
                ))}
              </Stack>
            ) : null
          }
          onClose={() => {
            setAdding(false);
            setTarget(null);
          }}
          onSubmit={(values) =>
            apiRequest("POST", "/finance/purchase-invoices", {
              accountId: values.accountId,
              branchId: values.branchId,
              number: values.number,
              invoiceDate: values.invoiceDate,
              dueDate: values.dueDate,
              net: { amount: values.net, currency: values.currency },
              vat: { amount: values.vat, currency: values.currency },
              description: values.description || null,
              exchangeRate: values.exchangeRate || null,
            })
          }
          onSaved={() => {
            setAdding(false);
            setTarget(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
    </>
  );
}
