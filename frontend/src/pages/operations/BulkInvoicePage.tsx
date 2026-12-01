import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { activeCompanies, formDefaultCompanyId, useActiveCompanyId } from "../../auth/companyStore";
import { visuallyHidden } from "../../components/a11y";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ExportButtons } from "../../components/ExportButtons";
import { ErrorState } from "../../components/ErrorState";
import { PageHeader } from "../../components/PageHeader";
import { SectionBox } from "../../components/SectionBox";
import {
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  normalizeAmount,
  QueryState,
  shiftDays,
  today,
  useCan,
} from "../finance/common";
import { RiskLimitNotice } from "../finance/RiskLimitNotice";
import { hasRiskNotice, type RiskLimitSummary } from "../finance/riskLimitApi";
import { Money, Page } from "../finance/types";
import { formatDateTime, useShipmentOptions } from "./common";
import { FreightInvoice } from "./types";

/** Şema `UninvoicedShipmentResponse`: toplu faturaya aday sefer; tutarlar izin yoksa boş. */
export interface UninvoicedShipment {
  id: string;
  number: string;
  origin: string;
  destination: string;
  plannedPickup: string;
  plannedDelivery: string;
  branchId: string | null;
  branchName: string | null;
  plates: string | null;
  net: Money | null;
  vat: Money | null;
  withholding: Money | null;
  total: Money | null;
  /** P9-B2: faturaya ayrı kalem girecek bekleme + durak masrafları (KDV hariç). */
  charges?: Money | null;
}

/** Şema `UninvoicedRebillResponse`: müşteriden tahsil edilecek açık yansıtma payı. */
export interface UninvoicedRebill {
  shareId: string;
  tripCostId: string;
  shipmentId: string;
  shipmentNumber: string;
  kind: string;
  description: string | null;
  amount: Money | null;
  paidOn: string | null;
}

/** Şema `UninvoicedResponse`. */
export interface Uninvoiced {
  shipments: UninvoicedShipment[];
  rebills: UninvoicedRebill[];
}

const CURRENCIES = ["TRY", "EUR", "USD"];
const DEFAULT_DUE_DAYS = 30;
const FORM_ID = "toplu-fatura-form";

type Notice = { severity: "success" | "warning"; text: string };

const amountOf = (money: Money | null | undefined) => (money ? Number(money.amount) : 0);

function toggled(current: Set<string>, id: string, on: boolean) {
  const next = new Set(current);
  if (on) {
    next.add(id);
  } else {
    next.delete(id);
  }
  return next;
}

/** Kaydırılan tablo kabı (05 §6): bölge + erişilebilir ad + klavye odağı; dar ekranda yatay kayar. */
function ScrollTable({ labelId, children }: { labelId: string; children: ReactNode }) {
  return (
    <TableContainer role="region" aria-labelledby={labelId} tabIndex={0}>
      <Table size="small" aria-labelledby={labelId}>
        {children}
      </Table>
    </TableContainer>
  );
}

/**
 * Toplu fatura (P6-F1, DA-1 1.11, 1.23): müşteri + şirket + para birimine göre faturası kesilmemiş
 * teslim edilmiş seferler ve açık yansıtma kalemleri seçilir; seçili toplam anında güncellenir. Sağdaki
 * (dar ekranda alttaki) panelde fatura no, tarih, vade, belge ve önizleme; "Faturayı kes" tek fatura
 * keser. Belge yüklenmeden kesilen faturada sarı uyarı çıkar (işlem tamamlanır). Belge, faturadaki
 * her seferin belgelerine eklenir. Tutarlar `FINANCIAL_VIEW` yoksa sunucudan boş gelir ve çizilmez.
 */
export function BulkInvoicePage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canFinancial = useCan("FINANCIAL_VIEW");
  const options = useShipmentOptions();
  const companiesOfMe = useAuthStore((state) => state.me?.companies);
  const companies = activeCompanies(companiesOfMe);
  const defaultCompanyId = formDefaultCompanyId(useActiveCompanyId(), companiesOfMe) ?? "";

  const [criteria, setCriteria] = useState({
    accountId: null as string | null,
    companyId: "",
    currency: "TRY",
    from: "",
    to: "",
  });
  const companyId = criteria.companyId || defaultCompanyId;
  const [search, setSearch] = useState("");
  const [pickedShipments, setPickedShipments] = useState<Set<string>>(new Set());
  const [pickedRebills, setPickedRebills] = useState<Set<string>>(new Set());
  const [form, setForm] = useState({
    number: "",
    invoiceDate: today(),
    dueDate: shiftDays(today(), DEFAULT_DUE_DAYS),
    exchangeRate: "",
    rebillTaxRateId: "",
  });
  const [numberError, setNumberError] = useState<string | null>(null);
  const [selectionError, setSelectionError] = useState<string | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  // K7: kesimden dönen risk limiti uyarısı (aşım ya da kur eksiği).
  const [riskWarning, setRiskWarning] = useState<RiskLimitSummary | null>(null);
  const [issuedStatus, setIssuedStatus] = useState<"" | FreightInvoice["status"]>("");
  const [cancelling, setCancelling] = useState<FreightInvoice | null>(null);

  const ready = criteria.accountId !== null && companyId !== "";
  const candidates = useQuery({
    queryKey: [
      "shipment",
      "uninvoiced",
      criteria.accountId,
      companyId,
      criteria.currency,
      criteria.from,
      criteria.to,
    ],
    queryFn: () => {
      const params = new URLSearchParams({
        accountId: criteria.accountId ?? "",
        companyId,
        currency: criteria.currency,
      });
      if (criteria.from) params.set("from", criteria.from);
      if (criteria.to) params.set("to", criteria.to);
      return apiGet<Uninvoiced>(`/shipment/shipments/uninvoiced?${params}`);
    },
    enabled: ready,
    placeholderData: keepPreviousData,
  });

  // Kesilmiş toplu faturalar sunucudan (kalıcı liste): şirket + seçiliyse müşteri + durum süzgeci.
  const issuedQuery = useQuery({
    queryKey: ["shipment", "freight-invoices", "BULK", companyId, criteria.accountId, issuedStatus],
    queryFn: () => {
      const params = new URLSearchParams({ kind: "BULK", size: "50" });
      if (companyId) params.set("companyId", companyId);
      if (criteria.accountId) params.set("accountId", criteria.accountId);
      if (issuedStatus) params.set("status", issuedStatus);
      return apiGet<Page<FreightInvoice>>(`/shipment/freight-invoices?${params}`);
    },
    enabled: companyId !== "",
    placeholderData: keepPreviousData,
  });
  const issued = issuedQuery.data?.content ?? [];

  const shipments = candidates.data?.shipments ?? [];
  const rebills = candidates.data?.rebills ?? [];
  // Seçim yalnız listede olan satırlar için geçerlidir (faturalanan/ölçüt dışı kalan düşer).
  const chosenShipments = shipments.filter((row) => pickedShipments.has(row.id));
  const chosenRebills = rebills.filter((row) => pickedRebills.has(row.shareId));
  const chosenCount = chosenShipments.length + chosenRebills.length;
  const shipmentsTotal = chosenShipments.reduce((sum, row) => sum + amountOf(row.total), 0);
  // Bekleme ve durak kalemleri (KDV hariç) faturada ayrı satırdır; seçili toplama girer.
  const chargesTotal = chosenShipments.reduce((sum, row) => sum + amountOf(row.charges), 0);
  const rebillsTotal = chosenRebills.reduce((sum, row) => sum + amountOf(row.amount), 0);
  const withCurrency = (value: number) => `${formatAmount(value)} ${criteria.currency}`;

  const needle = search.trim().toLocaleLowerCase("tr");
  const visibleShipments = needle
    ? shipments.filter((row) =>
        [row.number, row.origin, row.destination, row.plates, row.branchName]
          .filter(Boolean)
          .some((value) => value!.toLocaleLowerCase("tr").includes(needle)),
      )
    : shipments;
  const allVisibleChosen =
    visibleShipments.length > 0 && visibleShipments.every((row) => pickedShipments.has(row.id));
  const someVisibleChosen = visibleShipments.some((row) => pickedShipments.has(row.id));
  const allRebillsChosen = rebills.length > 0 && rebills.every((r) => pickedRebills.has(r.shareId));

  const kindLabel = (kind: string) => t(`operations.costKind.${kind}`, { defaultValue: kind });
  const setCriterion = (patch: Partial<typeof criteria>) => {
    setCriteria((current) => ({ ...current, ...patch }));
    setPickedShipments(new Set());
    setPickedRebills(new Set());
  };

  const issue = useMutation({
    mutationFn: async () => {
      const invoice = await apiRequest<FreightInvoice>("POST", "/shipment/freight-invoices/bulk", {
        accountId: criteria.accountId,
        companyId,
        currency: criteria.currency,
        number: form.number.trim(),
        invoiceDate: form.invoiceDate,
        dueDate: form.dueDate,
        exchangeRate: form.exchangeRate ? normalizeAmount(form.exchangeRate) : null,
        shipmentIds: chosenShipments.map((row) => row.id),
        rebillShareIds: chosenRebills.map((row) => row.shareId),
        rebillTaxRateId: form.rebillTaxRateId || null,
      });
      if (!file) {
        return {
          invoice,
          notice: {
            severity: "warning",
            text: t("bulkInvoice.noDocument", { number: invoice.number }),
          } as Notice,
        };
      }
      // Fatura belgesi faturadaki her seferin belgelerine eklenir (fatura sahipli dosya türü yok).
      const owners = [
        ...new Set([
          ...chosenShipments.map((row) => row.id),
          ...chosenRebills.map((row) => row.shipmentId),
        ]),
      ];
      try {
        for (const owner of owners) {
          const body = new FormData();
          body.append("file", file);
          await apiUpload(`/files?ownerType=SHIPMENT&ownerId=${encodeURIComponent(owner)}`, body);
        }
      } catch (error) {
        return {
          invoice,
          notice: {
            severity: "warning",
            text: t("bulkInvoice.uploadFailed", {
              number: invoice.number,
              message: error instanceof Error ? error.message : String(error),
            }),
          } as Notice,
        };
      }
      return {
        invoice,
        notice: {
          severity: "success",
          text: t("bulkInvoice.issued", { number: invoice.number }),
        } as Notice,
      };
    },
    onSuccess: ({ invoice, notice: result }) => {
      setNotice(result);
      setRiskWarning(
        invoice.riskWarning && hasRiskNotice(invoice.riskWarning) ? invoice.riskWarning : null,
      );
      setPickedShipments(new Set());
      setPickedRebills(new Set());
      setFile(null);
      setForm((current) => ({ ...current, number: "" }));
      client.invalidateQueries({ queryKey: ["shipment"] });
      client.invalidateQueries({ queryKey: ["finance"] });
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setNotice(null);
    setRiskWarning(null);
    const missingNumber = form.number.trim() === "";
    setNumberError(missingNumber ? t("bulkInvoice.numberRequired") : null);
    setSelectionError(chosenCount === 0 ? t("bulkInvoice.selectionRequired") : null);
    if (missingNumber) {
      document.getElementById("toplu-fatura-no")?.focus();
      return;
    }
    if (chosenCount === 0) {
      return;
    }
    issue.mutate();
  };

  const customers = options.data?.customers ?? [];
  const customer = customers.find((option) => option.id === criteria.accountId) ?? null;
  const shipmentsTitle = "toplu-seferler-baslik";
  const rebillsTitle = "toplu-yansitma-baslik";
  const issuedTitle = "toplu-kesilen-baslik";
  const previewTitle = "toplu-onizleme-baslik";

  const criteriaBox = (
    <SectionBox title={t("bulkInvoice.criteria")}>
      <Box
        sx={{
          display: "grid",
          gap: 2,
          gridTemplateColumns: { xs: "minmax(0, 1fr)", sm: "repeat(2, minmax(0, 1fr))" },
        }}
      >
        <Autocomplete
          id="toplu-musteri"
          options={customers}
          value={customer}
          loading={options.isPending}
          getOptionLabel={(option) => option.label}
          isOptionEqualToValue={(option, value) => option.id === value.id}
          onChange={(_, value) => setCriterion({ accountId: value?.id ?? null })}
          renderInput={(params) => (
            <TextField {...params} required size="small" label={t("bulkInvoice.customer")} />
          )}
        />
        <TextField
          id="toplu-sirket"
          select
          required
          size="small"
          label={t("bulkInvoice.company")}
          value={companyId}
          onChange={(event) => setCriterion({ companyId: event.target.value })}
          error={companies.length === 0}
          helperText={companies.length === 0 ? t("bulkInvoice.noCompany") : undefined}
        >
          {companies.map((company) => (
            <MenuItem key={company.id} value={company.id}>
              {company.shortName}
            </MenuItem>
          ))}
        </TextField>
        <TextField
          id="toplu-para-birimi"
          select
          required
          size="small"
          label={t("bulkInvoice.currency")}
          value={criteria.currency}
          onChange={(event) => setCriterion({ currency: event.target.value })}
        >
          {CURRENCIES.map((code) => (
            <MenuItem key={code} value={code}>
              {code}
            </MenuItem>
          ))}
        </TextField>
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: "repeat(2, minmax(0, 1fr))" }}>
          <DateField
            id="toplu-baslangic"
            size="small"
            label={t("bulkInvoice.from")}
            value={criteria.from}
            max={criteria.to || undefined}
            onChange={(iso) => setCriterion({ from: iso })}
          />
          <DateField
            id="toplu-bitis"
            size="small"
            label={t("bulkInvoice.to")}
            value={criteria.to}
            min={criteria.from || undefined}
            onChange={(iso) => setCriterion({ to: iso })}
          />
        </Box>
      </Box>
    </SectionBox>
  );

  const shipmentsBox = (
    <SectionBox
      title={t("bulkInvoice.shipments")}
      titleId={shipmentsTitle}
      disablePadding
      actions={
        <Typography variant="body2" color="text.secondary">
          {t("bulkInvoice.selected", { count: chosenCount })}
        </Typography>
      }
    >
      <Box sx={{ px: 2, pb: 1.5 }}>
        <TextField
          id="toplu-ara"
          size="small"
          label={t("bulkInvoice.search")}
          placeholder={t("bulkInvoice.searchHint")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          slotProps={{ inputLabel: { shrink: true }, htmlInput: { spellCheck: false } }}
          sx={{ width: { xs: "100%", sm: 320 } }}
        />
      </Box>
      {shipments.length === 0 ? (
        <EmptyState dense title={t("bulkInvoice.empty")} description={t("bulkInvoice.emptyHint")} />
      ) : (
        <ScrollTable labelId={shipmentsTitle}>
          <TableHead>
            <TableRow sx={{ "& th": { whiteSpace: "nowrap" } }}>
              <TableCell padding="checkbox" data-column-id="select">
                <Checkbox
                  checked={allVisibleChosen}
                  indeterminate={someVisibleChosen && !allVisibleChosen}
                  disabled={visibleShipments.length === 0}
                  inputProps={{ "aria-label": t("bulkInvoice.selectAll") }}
                  onChange={(event) => {
                    const on = event.target.checked;
                    setPickedShipments((current) => {
                      let next = current;
                      for (const row of visibleShipments) next = toggled(next, row.id, on);
                      return next;
                    });
                  }}
                />
              </TableCell>
              <TableCell data-column-id="number">{t("bulkInvoice.col.number")}</TableCell>
              <TableCell data-column-id="route">{t("bulkInvoice.col.route")}</TableCell>
              <TableCell data-column-id="delivery">{t("bulkInvoice.col.delivery")}</TableCell>
              <TableCell data-column-id="plates">{t("bulkInvoice.col.plates")}</TableCell>
              <TableCell data-column-id="branch">{t("bulkInvoice.col.branch")}</TableCell>
              {canFinancial && (
                <>
                  <TableCell data-column-id="net" align="right">
                    {t("bulkInvoice.col.net")}
                  </TableCell>
                  <TableCell data-column-id="charges" align="right">
                    {t("bulkInvoice.col.charges")}
                  </TableCell>
                  <TableCell data-column-id="vat" align="right">
                    {t("bulkInvoice.col.vat")}
                  </TableCell>
                  <TableCell data-column-id="total" align="right">
                    {t("bulkInvoice.col.total")}
                  </TableCell>
                </>
              )}
            </TableRow>
          </TableHead>
          <TableBody>
            {visibleShipments.length === 0 && (
              <TableRow>
                <TableCell colSpan={canFinancial ? 10 : 6}>
                  {t("bulkInvoice.searchEmpty")}
                </TableCell>
              </TableRow>
            )}
            {visibleShipments.map((row) => {
              const on = pickedShipments.has(row.id);
              return (
                <TableRow
                  key={row.id}
                  hover
                  selected={on}
                  onClick={() => setPickedShipments((current) => toggled(current, row.id, !on))}
                  sx={{ cursor: "pointer" }}
                >
                  <TableCell padding="checkbox" onClick={(event) => event.stopPropagation()}>
                    <Checkbox
                      checked={on}
                      inputProps={{
                        "aria-label": t("bulkInvoice.selectShipment", { number: row.number }),
                      }}
                      onChange={(event) =>
                        setPickedShipments((current) =>
                          toggled(current, row.id, event.target.checked),
                        )
                      }
                    />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: "nowrap" }}>{row.number}</TableCell>
                  <TableCell>{`${row.origin} → ${row.destination}`}</TableCell>
                  <TableCell sx={{ whiteSpace: "nowrap" }}>
                    {row.plannedDelivery ? formatDateTime(row.plannedDelivery) : "—"}
                  </TableCell>
                  <TableCell>{row.plates || "—"}</TableCell>
                  <TableCell>{row.branchName || "—"}</TableCell>
                  {canFinancial && (
                    <>
                      <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                        {row.net ? formatMoney(row.net) : "—"}
                      </TableCell>
                      <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                        {row.charges && Number(row.charges.amount) > 0
                          ? formatMoney(row.charges)
                          : "—"}
                      </TableCell>
                      <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                        {row.vat ? formatMoney(row.vat) : "—"}
                      </TableCell>
                      <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                        {row.total ? formatMoney(row.total) : "—"}
                      </TableCell>
                    </>
                  )}
                </TableRow>
              );
            })}
          </TableBody>
        </ScrollTable>
      )}
    </SectionBox>
  );

  const rebillsBox = (
    <SectionBox title={t("bulkInvoice.rebills")} titleId={rebillsTitle} disablePadding>
      <Typography variant="body2" color="text.secondary" sx={{ px: 2, pb: 1 }}>
        {t("bulkInvoice.rebillsHint")}
      </Typography>
      {rebills.length === 0 ? (
        <Typography variant="body2" sx={{ px: 2, pb: 2 }}>
          {t("bulkInvoice.rebillsEmpty")}
        </Typography>
      ) : (
        <ScrollTable labelId={rebillsTitle}>
          <TableHead>
            <TableRow sx={{ "& th": { whiteSpace: "nowrap" } }}>
              <TableCell padding="checkbox" data-column-id="select">
                <Checkbox
                  checked={allRebillsChosen}
                  inputProps={{ "aria-label": t("bulkInvoice.selectAllRebills") }}
                  onChange={(event) =>
                    setPickedRebills(
                      event.target.checked ? new Set(rebills.map((r) => r.shareId)) : new Set(),
                    )
                  }
                />
              </TableCell>
              <TableCell data-column-id="shipment">{t("bulkInvoice.col.number")}</TableCell>
              <TableCell data-column-id="kind">{t("bulkInvoice.col.kind")}</TableCell>
              <TableCell data-column-id="description">{t("bulkInvoice.col.description")}</TableCell>
              <TableCell data-column-id="paidOn">{t("bulkInvoice.col.paidOn")}</TableCell>
              {canFinancial && (
                <TableCell data-column-id="amount" align="right">
                  {t("bulkInvoice.col.amount")}
                </TableCell>
              )}
            </TableRow>
          </TableHead>
          <TableBody>
            {rebills.map((row) => {
              const on = pickedRebills.has(row.shareId);
              return (
                <TableRow key={row.shareId} hover selected={on}>
                  <TableCell padding="checkbox">
                    <Checkbox
                      checked={on}
                      inputProps={{
                        "aria-label": t("bulkInvoice.selectRebill", {
                          number: row.shipmentNumber,
                          kind: kindLabel(row.kind),
                        }),
                      }}
                      onChange={(event) =>
                        setPickedRebills((current) =>
                          toggled(current, row.shareId, event.target.checked),
                        )
                      }
                    />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: "nowrap" }}>{row.shipmentNumber}</TableCell>
                  <TableCell>{kindLabel(row.kind)}</TableCell>
                  <TableCell>{row.description || "—"}</TableCell>
                  <TableCell sx={{ whiteSpace: "nowrap" }}>
                    {row.paidOn ? formatDate(row.paidOn) : "—"}
                  </TableCell>
                  {canFinancial && (
                    <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                      {row.amount ? formatMoney(row.amount) : "—"}
                    </TableCell>
                  )}
                </TableRow>
              );
            })}
          </TableBody>
        </ScrollTable>
      )}
    </SectionBox>
  );

  const previewLines = [
    ...chosenShipments.map((row) => ({
      key: row.id,
      label: `${row.number} · ${row.origin} → ${row.destination}`,
      amount: row.total,
    })),
    ...chosenRebills.map((row) => ({
      key: row.shareId,
      label: t("bulkInvoice.rebillLine", {
        number: row.shipmentNumber,
        kind: kindLabel(row.kind),
      }),
      amount: row.amount,
    })),
  ];

  const invoicePanel = (
    <SectionBox title={t("bulkInvoice.invoice")} tone="primary">
      <form id={FORM_ID} noValidate onSubmit={submit}>
        <Stack spacing={2}>
          {issue.isError && <ErrorState error={issue.error} />}
          {notice && (
            <Alert severity={notice.severity} role="status" onClose={() => setNotice(null)}>
              {notice.text}
            </Alert>
          )}
          {riskWarning && <RiskLimitNotice summary={riskWarning} />}
          <TextField
            id="toplu-fatura-no"
            required
            size="small"
            label={t("bulkInvoice.number")}
            value={form.number}
            error={numberError !== null}
            helperText={numberError ?? undefined}
            onChange={(event) => {
              setForm((current) => ({ ...current, number: event.target.value }));
              if (event.target.value.trim()) setNumberError(null);
            }}
            slotProps={{ htmlInput: { maxLength: 30, spellCheck: false } }}
          />
          <DateField
            id="toplu-fatura-tarih"
            required
            size="small"
            label={t("bulkInvoice.invoiceDate")}
            value={form.invoiceDate}
            onChange={(iso) => setForm((current) => ({ ...current, invoiceDate: iso }))}
          />
          <DateField
            id="toplu-fatura-vade"
            required
            size="small"
            label={t("bulkInvoice.dueDate")}
            value={form.dueDate}
            min={form.invoiceDate || undefined}
            onChange={(iso) => setForm((current) => ({ ...current, dueDate: iso }))}
          />
          {criteria.currency !== "TRY" && (
            <TextField
              id="toplu-fatura-kur"
              size="small"
              label={t("bulkInvoice.exchangeRate")}
              helperText={t("bulkInvoice.exchangeRateHelp")}
              value={form.exchangeRate}
              onChange={(event) =>
                setForm((current) => ({ ...current, exchangeRate: event.target.value }))
              }
              slotProps={{ htmlInput: { inputMode: "decimal" } }}
            />
          )}
          {chosenRebills.length > 0 && (
            <TextField
              id="toplu-fatura-kdv"
              select
              size="small"
              label={t("bulkInvoice.taxRate")}
              helperText={t("bulkInvoice.taxRateHelp")}
              value={form.rebillTaxRateId}
              onChange={(event) =>
                setForm((current) => ({ ...current, rebillTaxRateId: event.target.value }))
              }
            >
              <MenuItem value="">—</MenuItem>
              {(options.data?.taxRates ?? []).map((rate) => (
                <MenuItem key={rate.id} value={rate.id}>
                  {rate.label}
                </MenuItem>
              ))}
            </TextField>
          )}
          <Box role="group" aria-labelledby="toplu-belge-baslik">
            <Typography id="toplu-belge-baslik" variant="subtitle2" component="p">
              {t("bulkInvoice.document")}
            </Typography>
            <Stack direction="row" spacing={1} alignItems="center" sx={{ flexWrap: "wrap" }}>
              <Button component="label" variant="outlined" size="small">
                {t("bulkInvoice.chooseFile")}
                <input
                  hidden
                  type="file"
                  data-testid="toplu-belge"
                  accept="application/pdf,image/*"
                  onChange={(event) => setFile(event.target.files?.[0] ?? null)}
                />
              </Button>
              <Typography variant="body2" sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
                {file ? file.name : t("bulkInvoice.noFile")}
              </Typography>
              {file && (
                <Button size="small" onClick={() => setFile(null)}>
                  {t("bulkInvoice.removeFile")}
                </Button>
              )}
            </Stack>
          </Box>
          <Box component="section" role="region" aria-labelledby={previewTitle}>
            <Typography id={previewTitle} variant="subtitle2" component="h3" sx={{ mb: 0.5 }}>
              {t("bulkInvoice.preview")}
            </Typography>
            {previewLines.length === 0 ? (
              <Typography variant="body2" color="text.secondary">
                {t("bulkInvoice.previewEmpty")}
              </Typography>
            ) : (
              <Box component="ul" sx={{ m: 0, pl: 0, listStyle: "none" }}>
                {previewLines.map((line) => (
                  <Box
                    component="li"
                    key={line.key}
                    sx={{
                      display: "flex",
                      justifyContent: "space-between",
                      gap: 1,
                      py: 0.25,
                      borderBottom: 1,
                      borderColor: "divider",
                    }}
                  >
                    <Typography variant="body2" sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
                      {line.label}
                    </Typography>
                    {canFinancial && line.amount && (
                      <Typography variant="body2" sx={{ whiteSpace: "nowrap" }}>
                        {formatMoney(line.amount)}
                      </Typography>
                    )}
                  </Box>
                ))}
              </Box>
            )}
            {canFinancial ? (
              <Box sx={{ mt: 1, display: "grid", gap: 0.25 }}>
                <Typography variant="body2">
                  {t("bulkInvoice.shipmentsTotal")}: {withCurrency(shipmentsTotal)}
                </Typography>
                {chargesTotal > 0 && (
                  <Typography variant="body2">
                    {t("bulkInvoice.chargesTotal")}: {withCurrency(chargesTotal)}
                  </Typography>
                )}
                <Typography variant="body2">
                  {t("bulkInvoice.rebillsTotal")}: {withCurrency(rebillsTotal)}
                </Typography>
                <Typography
                  variant="body2"
                  data-testid="toplu-secili-toplam"
                  sx={{ fontWeight: 600, fontVariantNumeric: "tabular-nums" }}
                >
                  {t("bulkInvoice.selectedTotal", {
                    amount: withCurrency(shipmentsTotal + chargesTotal + rebillsTotal),
                  })}
                </Typography>
                {(chosenRebills.length > 0 || chargesTotal > 0) && (
                  <Typography variant="caption" color="text.secondary">
                    {t("bulkInvoice.vatNote")}
                  </Typography>
                )}
              </Box>
            ) : (
              <Typography variant="caption" color="text.secondary" component="p" sx={{ mt: 1 }}>
                {t("bulkInvoice.amountsHidden")}
              </Typography>
            )}
            <Typography variant="body2" sx={{ mt: 0.5 }}>
              {t("bulkInvoice.selected", { count: chosenCount })}
            </Typography>
          </Box>
          {selectionError && chosenCount === 0 && (
            <Alert severity="error" role="alert">
              {selectionError}
            </Alert>
          )}
          <Button type="submit" variant="contained" disabled={issue.isPending || !ready} fullWidth>
            {t("bulkInvoice.issue")}
          </Button>
        </Stack>
      </form>
    </SectionBox>
  );

  const issuedBox = companyId !== "" && (
    <SectionBox title={t("bulkInvoice.issuedList")} titleId={issuedTitle} disablePadding>
      <Stack
        direction={{ xs: "column", sm: "row" }}
        spacing={2}
        sx={{ px: 2, pb: 1, alignItems: { sm: "center" }, justifyContent: "space-between" }}
      >
        <Typography variant="body2" color="text.secondary">
          {t("bulkInvoice.issuedListHint")}
        </Typography>
        <ExportButtons
          path="/shipment/freight-invoices/export"
          params={{
            kind: "BULK",
            companyId: companyId || undefined,
            accountId: criteria.accountId ?? undefined,
            status: issuedStatus || undefined,
          }}
          fileBase="navlun-faturalari"
        />
        <TextField
          id="toplu-kesilen-durum"
          select
          size="small"
          label={t("finance.field.status")}
          value={issuedStatus}
          onChange={(event) => setIssuedStatus(event.target.value as typeof issuedStatus)}
          sx={{ minWidth: 160 }}
        >
          <MenuItem value="">{t("bulkInvoice.statusAll")}</MenuItem>
          <MenuItem value="ISSUED">{t("bulkInvoice.status.ISSUED")}</MenuItem>
          <MenuItem value="CANCELLED">{t("bulkInvoice.status.CANCELLED")}</MenuItem>
        </TextField>
      </Stack>
      {issuedQuery.error ? (
        <QueryState isPending={false} error={issuedQuery.error} />
      ) : issued.length === 0 ? (
        <EmptyState
          dense
          title={issuedQuery.isPending ? t("common.loading") : t("bulkInvoice.issuedEmpty")}
        />
      ) : (
        <ScrollTable labelId={issuedTitle}>
          <TableHead>
            <TableRow sx={{ "& th": { whiteSpace: "nowrap" } }}>
              <TableCell data-column-id="number">{t("bulkInvoice.number")}</TableCell>
              <TableCell data-column-id="customer">{t("bulkInvoice.customer")}</TableCell>
              <TableCell data-column-id="invoiceDate">{t("bulkInvoice.invoiceDate")}</TableCell>
              {canFinancial && (
                <TableCell data-column-id="total" align="right">
                  {t("bulkInvoice.col.total")}
                </TableCell>
              )}
              <TableCell data-column-id="status">{t("finance.field.status")}</TableCell>
              <TableCell data-column-id="actions">
                <Box component="span" sx={visuallyHidden}>
                  {t("common.actions")}
                </Box>
              </TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {issued.map((invoice) => (
              <TableRow key={invoice.id}>
                <TableCell sx={{ whiteSpace: "nowrap" }}>{invoice.number}</TableCell>
                <TableCell>
                  {customers.find((option) => option.id === invoice.accountId)?.label ?? "—"}
                </TableCell>
                <TableCell sx={{ whiteSpace: "nowrap" }}>
                  {invoice.invoiceDate ? formatDate(invoice.invoiceDate) : "—"}
                </TableCell>
                {canFinancial && (
                  <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                    {invoice.total ? formatMoney(invoice.total) : "—"}
                  </TableCell>
                )}
                <TableCell>
                  <Chip
                    size="small"
                    color={invoice.status === "CANCELLED" ? "error" : "success"}
                    label={t(`bulkInvoice.status.${invoice.status}`)}
                  />
                </TableCell>
                <TableCell>
                  {invoice.status === "ISSUED" && (
                    <Button
                      size="small"
                      color="error"
                      aria-label={t("bulkInvoice.cancelRow", { number: invoice.number })}
                      onClick={() => setCancelling(invoice)}
                    >
                      {t("bulkInvoice.cancel")}
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </ScrollTable>
      )}
    </SectionBox>
  );

  return (
    <>
      <PageHeader
        title={t("bulkInvoice.title")}
        subtitle={t("bulkInvoice.subtitle")}
        module={t("nav.operations")}
        trail={[{ label: t("bulkInvoice.title") }]}
      />
      <Box
        sx={{
          display: "grid",
          gap: 2,
          alignItems: "start",
          gridTemplateColumns: { xs: "minmax(0, 1fr)", lg: "minmax(0, 2fr) minmax(0, 1fr)" },
        }}
      >
        <Stack spacing={2} sx={{ minWidth: 0 }}>
          {criteriaBox}
          {!ready ? (
            <SectionBox>
              <EmptyState
                dense
                title={t("bulkInvoice.pickCustomer")}
                description={t("bulkInvoice.pickCustomerHint")}
              />
            </SectionBox>
          ) : candidates.data ? (
            <>
              {shipmentsBox}
              {rebillsBox}
            </>
          ) : (
            <QueryState isPending={candidates.isPending} error={candidates.error} />
          )}
          {issuedBox}
        </Stack>
        <Box sx={{ minWidth: 0, position: { lg: "sticky" }, top: { lg: 16 } }}>{invoicePanel}</Box>
      </Box>
      {cancelling && (
        <FormDialog
          title={t("bulkInvoice.cancelTitle", { number: cancelling.number })}
          submitLabel={t("bulkInvoice.cancel")}
          fields={[
            {
              name: "date",
              label: t("bulkInvoice.cancelDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          onClose={() => setCancelling(null)}
          onSubmit={async (values) => {
            await apiRequest<FreightInvoice>("POST", `/shipment/invoices/${cancelling.id}/cancel`, {
              date: values.date,
            });
          }}
          onSaved={() => {
            setCancelling(null);
            client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
    </>
  );
}
