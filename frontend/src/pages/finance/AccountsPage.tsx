import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Link,
  MenuItem,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import ErrorOutline from "@mui/icons-material/ErrorOutline";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { ExportButtons } from "../../components/ExportButtons";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { DateField } from "../../components/DateField";
import { RecordTrail } from "../../components/RecordTrail";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { cancelDocument, useAccountBalances } from "./accountApi";
import { useAuthStore } from "../../auth/authStore";
import { useActiveCompanyId } from "../../auth/companyStore";
import { defaultBranchValue } from "./branchOptions";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useBranchOptions,
  useCan,
  useCompanyName,
  useCurrencies,
  useMultiCompany,
  usePaging,
} from "./common";
import { useInvoiceGaps } from "./fundApi";
import { displayGaps, missingByAccount } from "./settlementWarnings";
import { OpeningBalanceDialog } from "./OpeningBalanceDialog";
import { withCompany } from "./companyQuery";
import { OpeningInvoiceDialog } from "./OpeningInvoiceDialog";
import { ReconciliationSection } from "./ReconciliationSection";
import { convertibleCurrencies, isFxConversionLine, reverseFxConversion } from "./fxConversionApi";
import { FxConversionDialog } from "./FxConversionDialog";
import { Account, CurrencyAmount, Page, Statement, StatementLine } from "./types";

const ACCOUNT_TYPES = ["CUSTOMER", "CARRIER", "SUPPLIER", "EMPLOYEE", "BANK"];
const REVERSIBLE = ["MANUAL", "OPENING", "OPENING_INVOICE"];

/**
 * Yeni cari kartı tür seçenekleri (12.1 §5.13): personel carisi yalnız FINANCE_EMPLOYEE_VIEW ile
 * (yoksa sunucu 403 ACCOUNT_EMPLOYEE_FORBIDDEN döner).
 */
export function accountTypeOptions(canSeeEmployees: boolean): string[] {
  return ACCOUNT_TYPES.filter((type) => canSeeEmployees || type !== "EMPLOYEE");
}

/** Borç/Alacak belgesinin satırı ekstreden iptal edilebilir mi (iptal ters kayıt üretir). */
export function isCancellableDocumentLine(line: StatementLine): boolean {
  return line.sourceType === "ACCOUNT_DOCUMENT" && line.reversed !== true && line.reversal !== true;
}

/** "50,00 TRY, 10,00 USD" (eksik fatura ipucu). */
export function missingText(amounts: readonly CurrencyAmount[]): string {
  return amounts.map((item) => `${formatAmount(item.amount)} ${item.currency}`).join(", ");
}

const SEARCH_KEY = "ara";

/**
 * Cari listesi süzgeci: tür, alt grup, iş yeri, durum; arama her zaman sunucuda. ≤ 200 kayıtta süzgeç
 * istemcide (P4-UI1a); fazlasında süzgeç de `/finance/accounts` ucuna gider (`accountApiParams`).
 */
function useAccountFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: { field: "type", urlKey: "tur", apiParam: "types", label: t("finance.field.type") },
    cards: [
      {
        field: "subGroup",
        urlKey: "altgrup",
        apiParam: "subGroups",
        label: t("finance.listFilters.subGroup"),
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchIds",
        label: t("finance.field.branch"),
      },
      {
        field: "active",
        urlKey: "durum",
        apiParam: "active",
        label: t("finance.definitions.status"),
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Durum kartı değerlerini (`active`/`passive`) ucun `active` mantıksal parametresine çevirir; iki
 * durum birden seçiliyse süzgeç uygulanmaz.
 */
export function accountApiParams(params: URLSearchParams): URLSearchParams {
  const next = new URLSearchParams(params);
  const states = next.getAll("active");
  next.delete("active");
  if (states.length === 1) {
    next.set("active", states[0] === "passive" ? "false" : "true");
  }
  return next;
}

/** Alt grup kodu → adı (satırdaki `subGroupName`; bilinmiyorsa kodun kendisi). */
export function subGroupLabel(rows: readonly Account[] | undefined) {
  return (code: string) => rows?.find((row) => row.subGroup === code)?.subGroupName || code;
}

export function AccountsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("FINANCE_MANAGE");
  const canSeeEmployees = useCan("FINANCE_EMPLOYEE_VIEW");
  const [params] = useSearchParams();
  // Serbest arama her zaman sunucuda (ad, kod, vergi no); diğer süzgeçler `useHybridList` kipinde.
  const search = params.get(SEARCH_KEY) ?? "";
  const { branches } = useBranchOptions();
  const [adding, setAdding] = useState(false);
  const [importing, setImporting] = useState(false);
  const [importingInvoices, setImportingInvoices] = useState(false);
  // Kart listesi ortaktır; bakiyeler aktif şirketin hareketlerinden (konsolidede tümü).
  const companyId = useActiveCompanyId();

  const config = useAccountFilter();
  const accessors = (loaded: readonly Account[] | undefined): ClientFacetAccessors<Account> => ({
    fields: {
      type: {
        value: (r) => r.type,
        label: (v) => t(`finance.accountType.${v}`),
        options: accountTypeOptions(canSeeEmployees),
      },
      subGroup: { value: (r) => r.subGroup, label: subGroupLabel(loaded) },
      branch: {
        value: (r) => r.branchId,
        label: (v) => branches.data?.find((b) => b.id === v)?.name ?? "—",
      },
      active: {
        value: (r) => (r.active === false ? "passive" : "active"),
        label: (v) => t(`finance.definitions.${v}`),
        options: ["active", "passive"],
      },
    },
  });
  const list = useHybridList({
    queryKey: ["finance", "accounts", "all", companyId],
    fetchPage: (query) =>
      apiGet<Page<Account>>(withCompany(`/finance/accounts?${query}`, companyId)),
    sort: "name",
    baseParams: new URLSearchParams({ search }),
    config,
    accessors,
    toApiParams: accountApiParams,
  });
  // Dosya çıktısı ekrandaki süzgeçle aynı parametreleri (ve aktif şirketi) taşır.
  const exportParams = accountApiParams(filterApiParams(params, config));
  if (companyId) exportParams.set("companyId", companyId);
  // Eksik faturalı cariler (K-12.2-4 "cari listesi"): aktif şirket için tek istek.
  const gaps = useInvoiceGaps({});
  const missing = missingByAccount(gaps.data ?? []);

  return (
    <>
      <SectionHeader title={t("finance.tabs.accounts")}>
        <UrlSearchField id="cari-ara" urlKey={SEARCH_KEY} label={t("finance.field.search")} />
        <ExportButtons
          path="/finance/accounts/export"
          params={exportParams}
          fileBase="cari-kartlar"
        />
        {canManage && (
          <Button variant="outlined" onClick={() => setImporting(true)}>
            {t("finance.opening.open")}
          </Button>
        )}
        {canManage && (
          <Button variant="outlined" onClick={() => setImportingInvoices(true)}>
            {t("finance.openingInvoice.open")}
          </Button>
        )}
        {canManage && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("finance.action.newAccount")}
          </Button>
        )}
      </SectionHeader>
      {importingInvoices && (
        <OpeningInvoiceDialog
          onClose={() => setImportingInvoices(false)}
          onImported={() => void client.invalidateQueries({ queryKey: ["finance"] })}
        />
      )}
      {importing && (
        <OpeningBalanceDialog
          onClose={() => setImporting(false)}
          onImported={() => void client.invalidateQueries({ queryKey: ["finance"] })}
        />
      )}
      <FacetFilterBar id="cari-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(account) => account.id}
          columns={[
            { header: t("finance.field.code"), render: (account) => account.code },
            {
              header: t("finance.field.name"),
              render: (account) => (
                <>
                  <Link component={RouterLink} to={`/finance/accounts/${account.id}`}>
                    {account.name}
                  </Link>
                  {account.active === false && (
                    <Chip
                      size="small"
                      label={t("finance.definitions.passive")}
                      sx={{ ml: 1 }}
                      variant="outlined"
                    />
                  )}
                </>
              ),
            },
            {
              header: t("finance.field.type"),
              render: (account) => t(`finance.accountType.${account.type}`),
            },
            {
              header: t("finance.field.balance"),
              align: "right",
              render: (account) => {
                const amounts = missing.get(account.id);
                const label = amounts
                  ? t("finance.warning.missingChip", { amount: missingText(amounts) })
                  : "";
                return (
                  <>
                    {/* P4b-F5: hareketsiz caride boş hücre yerine "—". */}
                    {account.balances.length === 0 && !amounts && "—"}
                    {account.balances.map((balance) => (
                      <div key={balance.currency}>
                        {formatAmount(balance.balance)} {balance.currency}
                      </div>
                    ))}
                    {amounts && (
                      <Tooltip title={label}>
                        <Box
                          component="span"
                          tabIndex={0}
                          role="img"
                          aria-label={label}
                          sx={{ display: "inline-flex", color: "error.main", ml: 0.5 }}
                        >
                          <ErrorOutline fontSize="small" />
                        </Box>
                      </Tooltip>
                    )}
                  </>
                );
              },
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {adding && (
        <FormDialog
          title={t("finance.action.newAccount")}
          fields={[
            {
              name: "code",
              label: t("finance.field.code"),
              helperText: t("finance.definitions.codeOptional"),
            },
            { name: "name", label: t("finance.field.name"), required: true },
            {
              name: "type",
              label: t("finance.field.type"),
              type: "select",
              required: true,
              defaultValue: "CUSTOMER",
              options: accountTypeOptions(canSeeEmployees).map((value) => ({
                value,
                label: t(`finance.accountType.${value}`),
              })),
            },
            { name: "taxNumber", label: t("finance.field.taxNumber") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/finance/accounts", {
              ...values,
              // Boş kod sunucuda gruba göre üretilir (12.1 §4.1).
              code: values.code.trim() || undefined,
              taxNumber: values.taxNumber || null,
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["finance", "accounts"] });
          }}
        />
      )}
    </>
  );
}

export function AccountDetailPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const client = useQueryClient();
  const canPost = useCan("FINANCE_PAYMENT_CREATE");
  const { optionsFor, companyId } = useBranchOptions();
  const multiCompany = useMultiCompany();
  const companyName = useCompanyName();
  const defaultBranchId = useAuthStore((state) => state.me?.defaultBranchId);
  const currencies = useCurrencies();
  const [currency, setCurrency] = useState("TRY");
  const [from, setFrom] = useState(shiftDays(today(), -90));
  const [to, setTo] = useState(today());
  const [adding, setAdding] = useState(false);
  const [reversing, setReversing] = useState<StatementLine | null>(null);
  const [cancelling, setCancelling] = useState<StatementLine | null>(null);
  // P9-B7: döviz çevirme (değer = istek anahtarı; çift gönderim tek belge) ve çevirme iptali.
  const [converting, setConverting] = useState<string | null>(null);
  const [reversingFx, setReversingFx] = useState<StatementLine | null>(null);
  const paging = usePaging(50);

  const account = useQuery({
    queryKey: ["finance", "accounts", "detail", id, companyId],
    queryFn: () => apiGet<Account>(withCompany(`/finance/accounts/${id}`, companyId)),
  });
  // Eksik fatura çipleri (K-12.2-4 "cari kartı"): şirket başına (`/balances` invoiceGaps).
  const balances = useAccountBalances(id, { groupBy: "CURRENCY" });
  const gapChips = displayGaps(balances.data?.invoiceGaps, companyId, multiCompany);
  const statement = useQuery({
    queryKey: ["finance", "statement", id, currency, from, to, paging.page, paging.size, companyId],
    queryFn: () =>
      apiGet<Statement>(
        withCompany(
          `/finance/accounts/${id}/statement?currency=${currency}&from=${from}&to=${to}&page=${paging.page}&size=${paging.size}`,
          companyId,
        ),
      ),
    enabled: !!from && !!to,
  });

  return (
    <>
      <QueryState isPending={account.isPending} error={account.error} />
      {account.data && (
        <>
          <SectionHeader title={`${account.data.code} · ${account.data.name}`}>
            {account.data.taxNumber && (
              // TCKN izinsiz kullanıcıya maskeli gelir (taxNumberMasked); olduğu gibi gösterilir.
              <Typography variant="body2" color="text.secondary">
                {t("finance.field.taxNumber")}: {account.data.taxNumber}
              </Typography>
            )}
            {account.data.active === false && (
              <Chip size="small" label={t("finance.definitions.passive")} variant="outlined" />
            )}
            {gapChips.map((gap) => (
              <Chip
                key={`${gap.companyId ?? "all"}-${gap.side}-${gap.currency}`}
                size="small"
                color="error"
                label={
                  (gap.companyId && multiCompany ? `${companyName(gap.companyId)}: ` : "") +
                  t("finance.warning.missingChip", {
                    amount: `${formatAmount(gap.missing)} ${gap.currency}`,
                  })
                }
              />
            ))}
            {canPost && convertibleCurrencies(account.data.balances).length > 0 && (
              <Button variant="outlined" onClick={() => setConverting(crypto.randomUUID())}>
                {t("finance.fxConversion.open")}
              </Button>
            )}
            {canPost && (
              <Button variant="contained" onClick={() => setAdding(true)}>
                {t("finance.action.manualTx")}
              </Button>
            )}
          </SectionHeader>
          <Box
            sx={{
              display: "grid",
              gap: 2,
              mb: 3,
              gridTemplateColumns: { xs: "1fr", sm: "repeat(auto-fill, minmax(220px, 1fr))" },
            }}
          >
            {account.data.balances.map((balance) => (
              <Card key={balance.currency} variant="outlined">
                <CardContent>
                  <Typography variant="h6">
                    {formatAmount(balance.balance)} {balance.currency}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {t("finance.field.tlBalance")}: {formatAmount(balance.tlBalance)} TRY
                  </Typography>
                </CardContent>
              </Card>
            ))}
          </Box>
          <RecordTrail
            createdByName={account.data.createdByName ?? account.data.createdBy}
            createdAt={account.data.createdAt}
            updatedByName={account.data.updatedByName ?? account.data.updatedBy}
            updatedAt={account.data.updatedAt}
          />
        </>
      )}
      <SectionHeader title={t("finance.action.statement")}>
        <TextField
          select
          size="small"
          label={t("finance.field.currency")}
          value={currency}
          onChange={(event) => {
            setCurrency(event.target.value);
            paging.setPage(0);
          }}
          sx={{ minWidth: 110 }}
        >
          {(currencies.data ?? [{ code: "TRY", name: "" }]).map((item) => (
            <MenuItem key={item.code} value={item.code}>
              {item.code}
            </MenuItem>
          ))}
        </TextField>
        <DateField size="small" label={t("finance.field.from")} value={from} onChange={setFrom} />
        <DateField size="small" label={t("finance.field.to")} value={to} onChange={setTo} />
      </SectionHeader>
      <QueryState isPending={statement.isPending} error={statement.error} />
      {statement.data && (
        <Stack spacing={1}>
          <Alert severity="info" icon={false}>
            {t("finance.openingBalance")}: {formatAmount(statement.data.openingBalance)}{" "}
            {statement.data.currency}
          </Alert>
          <DataTable
            rows={statement.data.lines}
            rowKey={(line) => line.id}
            columns={[
              { header: t("finance.field.date"), render: (line) => formatDate(line.date) },
              {
                header: t("finance.field.source"),
                render: (line) => t(`finance.source.${line.sourceType}`),
              },
              { header: t("finance.field.description"), render: (line) => line.description },
              {
                header: t("finance.field.debit"),
                align: "right",
                render: (line) => (line.direction === "DEBIT" ? formatAmount(line.amount) : ""),
              },
              {
                header: t("finance.field.credit"),
                align: "right",
                render: (line) => (line.direction === "CREDIT" ? formatAmount(line.amount) : ""),
              },
              {
                header: t("finance.field.balance"),
                align: "right",
                render: (line) => formatAmount(line.balance),
              },
              {
                header: t("common.actions"),
                align: "right",
                // Belgeye bağlı hareket belgesinden iptal edilir; elle ve açılış hareketi buradan.
                render: (line) =>
                  canPost &&
                  (REVERSIBLE.includes(line.sourceType) ? (
                    <Button size="small" color="error" onClick={() => setReversing(line)}>
                      {t("finance.action.reverse")}
                    </Button>
                  ) : isCancellableDocumentLine(line) ? (
                    // Borç/Alacak belgesi belgeden iptal edilir (12.1 §4.3; ters kayıt belge servisinde).
                    <Button size="small" color="error" onClick={() => setCancelling(line)}>
                      {t("finance.action.cancel")}
                    </Button>
                  ) : isFxConversionLine(line) ? (
                    // Döviz çevirme iki bacağıyla belgeden iptal edilir (P9-B7).
                    <Button size="small" color="error" onClick={() => setReversingFx(line)}>
                      {t("finance.action.cancel")}
                    </Button>
                  ) : null),
              },
            ]}
            pagination={{
              count: statement.data.totalElements,
              page: paging.page,
              size: paging.size,
              onPage: paging.setPage,
              onSize: paging.setSize,
            }}
          />
        </Stack>
      )}
      {id && account.data && (
        <Box sx={{ mt: 4 }}>
          <ReconciliationSection accountId={id} accountEmail={account.data.email} />
        </Box>
      )}
      {reversing && (
        <FormDialog
          title={`${t("finance.action.reverse")} · ${formatAmount(reversing.amount)} ${currency}`}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "description", label: t("finance.field.description") },
          ]}
          submitLabel={t("finance.action.reverse")}
          onClose={() => setReversing(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/finance/accounts/transactions/${reversing.id}/reverse`, {
              date: values.date,
              description: values.description || null,
            })
          }
          onSaved={() => {
            setReversing(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
      {cancelling && (
        <FormDialog
          title={`${t("finance.action.cancel")} · ${formatAmount(cancelling.amount)} ${currency}`}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "description", label: t("finance.field.description") },
          ]}
          submitLabel={t("finance.action.cancel")}
          onClose={() => setCancelling(null)}
          onSubmit={(values) =>
            cancelDocument(cancelling.sourceId, {
              date: values.date,
              reason: values.description || undefined,
            })
          }
          onSaved={() => {
            setCancelling(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
      {converting && account.data && (
        <FxConversionDialog
          accountId={account.data.id}
          balances={account.data.balances}
          idempotencyKey={converting}
          branchOptions={optionsFor()}
          defaultBranchId={defaultBranchId}
          currencies={(currencies.data ?? []).map((c) => c.code)}
          onClose={() => setConverting(null)}
          onSaved={() => {
            setConverting(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
      {reversingFx && (
        <FormDialog
          title={`${t("finance.fxConversion.reverse")} · ${formatAmount(reversingFx.amount)} ${reversingFx.currency}`}
          fields={[
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
              helperText: t("finance.fxConversion.reverseHint"),
            },
            { name: "description", label: t("finance.field.description") },
          ]}
          submitLabel={t("finance.action.cancel")}
          onClose={() => setReversingFx(null)}
          onSubmit={(values) =>
            reverseFxConversion(reversingFx.sourceId, {
              date: values.date,
              reason: values.description || null,
            })
          }
          onSaved={() => {
            setReversingFx(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
      {adding && (
        <FormDialog
          title={t("finance.action.manualTx")}
          fields={[
            {
              name: "branchId",
              label: t("finance.field.branch"),
              type: "select",
              required: true,
              options: optionsFor(),
              defaultValue: defaultBranchValue(optionsFor(), defaultBranchId),
            },
            {
              name: "direction",
              label: t("finance.field.direction"),
              type: "select",
              required: true,
              defaultValue: "DEBIT",
              options: ["DEBIT", "CREDIT"].map((value) => ({
                value,
                label: t(`finance.direction.${value}`),
              })),
            },
            {
              name: "amount",
              label: t("finance.field.amount"),
              type: "amount",
              required: true,
            },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "TRY",
              options: (currencies.data ?? []).map((c) => ({ value: c.code, label: c.code })),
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
              name: "exchangeRate",
              label: t("finance.field.rate"),
              type: "amount",
              helperText: t("finance.field.rateHint"),
            },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/finance/accounts/${id}/transactions`, {
              branchId: values.branchId,
              direction: values.direction,
              money: { amount: values.amount, currency: values.currency },
              date: values.date,
              description: values.description || null,
              exchangeRate: values.exchangeRate || null,
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
    </>
  );
}
