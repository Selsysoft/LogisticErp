import {
  Alert,
  Button,
  Chip,
  MenuItem,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { fundsOfCompany } from "../finance/branchOptions";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
} from "../finance/common";
import { useIntegrationOptions, useListEmpty } from "./common";
import { OpenTransaction, Reconciliation, StatementImportResult, StatementLine } from "./types";

const STATUS_COLORS = { UNMATCHED: "warning", MATCHED: "success", IGNORED: "default" } as const;

function MatchDialog({
  line,
  onClose,
  onSaved,
}: {
  line: StatementLine;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const candidates = useQuery({
    queryKey: ["integration", "bank", "candidates", line.id],
    queryFn: () => apiGet<OpenTransaction[]>(`/integration/bank/lines/${line.id}/candidates`),
  });
  if (!candidates.data) {
    return candidates.error ? <ErrorState error={candidates.error} /> : null;
  }
  return (
    <FormDialog
      title={`${t("integrations.action.match")} · ${formatAmount(line.amount)}`}
      fields={[
        {
          name: "transactionId",
          label: t("integrations.field.transaction"),
          type: "select",
          required: true,
          options: candidates.data.map((row) => ({
            value: row.id,
            label: `${formatDate(row.date)} · ${formatAmount(row.amount)} · ${row.description ?? ""}`,
          })),
        },
      ]}
      onClose={onClose}
      onSubmit={(values) => apiRequest("POST", `/integration/bank/lines/${line.id}/match`, values)}
      onSaved={onSaved}
    />
  );
}

const SEARCH_KEY = "ara";
const LINE_STATUSES = ["UNMATCHED", "MATCHED", "IGNORED"];

export function useBankLineFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("integrations.filter.status"),
    },
    cards: [],
    dateRange: {
      label: t("integrations.filter.date"),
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

/**
 * Banka mutabakatı (P4b-F6): aktif şirkette tek banka hesabı varsa kendiliğinden seçilir; hesap
 * yoksa ya da seçilmediyse boş durum yol gösterir; pasif "Ekstre yükle"nin nedeni yazılır. Ekstre
 * satırları durum, tarih ve aramayla süzülür; yok sayma ve eşleşme kaldırma onay ister.
 */
export function BankPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("FINANCE_MANAGE");
  const canOpenBanks = useCan("FINANCE_VIEW");
  const options = useIntegrationOptions();
  const activeCompanyId = useActiveCompanyId();
  const [picked, setPicked] = useState("");
  const [matching, setMatching] = useState<StatementLine | null>(null);
  const [result, setResult] = useState<StatementImportResult | null>(null);
  // Aktif şirketin banka hesapları (12.1 §3.13); konsolidede tümü.
  const accounts = fundsOfCompany(options.data?.bankAccounts, activeCompanyId);
  const fundId = accounts.some((a) => a.id === picked)
    ? picked
    : accounts.length === 1
      ? accounts[0].id
      : "";
  const refresh = () => client.invalidateQueries({ queryKey: ["integration", "bank"] });
  const lines = useQuery({
    queryKey: ["integration", "bank", "lines", fundId],
    queryFn: () => apiGet<StatementLine[]>(`/integration/bank/${fundId}/lines`),
    enabled: !!fundId,
  });
  const summary = useQuery({
    queryKey: ["integration", "bank", "summary", fundId],
    queryFn: () => apiGet<Reconciliation>(`/integration/bank/${fundId}/summary`),
    enabled: !!fundId,
  });
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append("file", file);
      return apiUpload<StatementImportResult>(`/integration/bank/${fundId}/statements`, form);
    },
    onSuccess: (data) => {
      setResult(data);
      void refresh();
    },
  });
  const act = useMutation({
    mutationFn: ({ id, action }: { id: string; action: "unmatch" | "ignore" }) =>
      apiRequest("POST", `/integration/bank/lines/${id}/${action}`),
    onSuccess: refresh,
  });
  const confirmIgnore = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.ignore"),
    cancel: t("integrations.confirm.cancel"),
  });
  const confirmUnmatch = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.unmatch"),
    cancel: t("integrations.confirm.cancel"),
  });
  const ask = async (line: StatementLine, action: "unmatch" | "ignore") => {
    const values = { date: formatDate(line.date), amount: formatAmount(line.amount) };
    const ok =
      action === "ignore"
        ? await confirmIgnore.ask(t("integrations.confirm.ignoreLine", values))
        : await confirmUnmatch.ask(t("integrations.confirm.unmatchLine", values));
    if (ok) act.mutate({ id: line.id, action });
  };
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (file) {
      upload.mutate(file);
    }
  };
  const config = useBankLineFilter();
  const filter = useClientFacets(lines.data, lines.data?.length, config, {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`integrations.rowLine.${v}`),
        options: LINE_STATUSES,
      },
    },
    date: (r) => r.date,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.description ?? ""} ${r.reference ?? ""} ${r.matchedDescription ?? ""}`,
    },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);
  const uploadBlocked = !fundId;

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("integrations.tabs.bank")}>
        <TextField
          id="banka-hesap"
          select
          size="small"
          label={t("integrations.field.bankAccount")}
          value={fundId}
          onChange={(event) => {
            setPicked(event.target.value);
            setResult(null);
          }}
          sx={{ minWidth: 200 }}
        >
          {accounts.map((account) => (
            <MenuItem key={account.id} value={account.id}>
              {account.label}
            </MenuItem>
          ))}
        </TextField>
        {fundId && (
          <UrlSearchField
            id="ekstre-ara"
            urlKey={SEARCH_KEY}
            label={t("integrations.filter.searchLines")}
          />
        )}
        {canManage && (
          <Tooltip title={uploadBlocked ? t("integrations.notice.pickAccountFirst") : ""}>
            {/* Pasif düğme olay almaz; ipucu sarmalayıcı span üzerinden gösterilir. */}
            <span>
              <Button
                variant="contained"
                component="label"
                disabled={uploadBlocked || upload.isPending}
              >
                {t("integrations.action.uploadStatement")}
                <input hidden type="file" accept=".csv,.txt" onChange={onPick} />
              </Button>
            </span>
          </Tooltip>
        )}
      </SectionHeader>
      <Alert severity="info">{t("integrations.notice.formatBank")}</Alert>
      {confirmIgnore.dialog}
      {confirmUnmatch.dialog}
      {upload.isError && <ErrorState error={upload.error} />}
      {act.isError && <ErrorState error={act.error} />}
      {result && (
        <Alert severity={result.errors.length > 0 ? "warning" : "success"}>
          {t("integrations.notice.statementResult", {
            imported: result.imported,
            matched: result.matched,
            duplicates: result.duplicates,
          })}
          {result.errors.map((error) => (
            <div key={error}>{error}</div>
          ))}
        </Alert>
      )}
      {options.data && accounts.length === 0 && (
        <EmptyState
          title={t("integrations.empty.noBankAccount")}
          description={t("integrations.empty.noBankAccountHint")}
          action={
            canOpenBanks && (
              <Button variant="contained" component={RouterLink} to="/zto-finans/bankalar">
                {t("integrations.empty.goToBanks")}
              </Button>
            )
          }
        />
      )}
      {accounts.length > 1 && !fundId && (
        <EmptyState
          title={t("integrations.empty.pickBankAccount")}
          description={t("integrations.empty.pickBankAccountHint")}
        />
      )}
      {summary.data && (
        <Typography variant="body2">
          {t("integrations.rowLine.MATCHED")}: {summary.data.matched} ·{" "}
          {t("integrations.rowLine.UNMATCHED")}: {summary.data.unmatched} (
          {formatAmount(summary.data.unmatchedTotal)}) · {t("integrations.rowLine.IGNORED")}:{" "}
          {summary.data.ignored}
        </Typography>
      )}
      {fundId && <FacetFilterBar id="ekstre-suzgec" config={config} client={filter.state} />}
      {fundId && <QueryState isPending={lines.isPending} error={lines.error} />}
      {fundId && lines.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          pagination={paging.pagination}
          empty={empty({
            title: t("integrations.empty.lines"),
            description: t("integrations.empty.linesHint"),
          })}
          columns={[
            { header: t("finance.field.date"), render: (r) => formatDate(r.date) },
            { header: t("finance.field.description"), render: (r) => r.description },
            { header: t("warehouse.field.reference"), render: (r) => r.reference },
            {
              header: t("finance.field.amount"),
              align: "right",
              render: (r) => formatAmount(r.amount),
            },
            {
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={STATUS_COLORS[r.status]}
                  label={t(`integrations.rowLine.${r.status}`)}
                />
              ),
            },
            { header: t("integrations.field.transaction"), render: (r) => r.matchedDescription },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canManage &&
                (r.status === "UNMATCHED" ? (
                  <>
                    <Button size="small" onClick={() => setMatching(r)}>
                      {t("integrations.action.match")}
                    </Button>
                    <Button size="small" color="error" onClick={() => void ask(r, "ignore")}>
                      {t("integrations.action.ignore")}
                    </Button>
                  </>
                ) : (
                  <Button size="small" onClick={() => void ask(r, "unmatch")}>
                    {t("integrations.action.unmatch")}
                  </Button>
                )),
            },
          ]}
        />
      )}
      {matching && (
        <MatchDialog
          line={matching}
          onClose={() => setMatching(null)}
          onSaved={() => {
            setMatching(null);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
