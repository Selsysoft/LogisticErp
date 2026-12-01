import {
  Alert,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { useAuthStore } from "../../auth/authStore";
import { activeCompanies, formDefaultCompanyId, useActiveCompanyId } from "../../auth/companyStore";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, formatAmount, formatDate, QueryState, SectionHeader, useCan } from "./common";
import {
  canRespond,
  canSend,
  downloadReconciliationPdf,
  responseNoteMissing,
  useCreateReconciliation,
  useReconciliations,
  useRespondReconciliation,
  useSendReconciliation,
  type AccountReconciliation,
  type ReconciliationStatus,
} from "./reconciliationApi";

const STATUS_COLOR: Record<ReconciliationStatus, "default" | "info" | "success" | "error"> = {
  DRAFT: "default",
  SENT: "info",
  AGREED: "success",
  DISAGREED: "error",
};

/** Tarih-saat ISO'dan gün (GG.AA.YYYY). */
const dayOf = (iso: string) => formatDate(iso.slice(0, 10));

/**
 * Cari mutabakatı (K8): liste, yeni mutabakat, PDF, gönderim ve yanıt. Düğmeler izne göre gizlenir
 * (PDF FINANCE_VIEW+FINANCIAL_VIEW; oluşturma/gönderme FINANCE_PAYMENT_CREATE+FINANCIAL_VIEW; yanıt
 * FINANCE_PAYMENT_CREATE). Liste ucu FINANCE_VIEW ister; sayfanın kendisi bunu zaten gerektirir.
 */
export function ReconciliationSection({
  accountId,
  accountEmail,
}: {
  accountId: string;
  accountEmail?: string | null;
}) {
  const { t } = useTranslation();
  const canPost = useCan("FINANCE_PAYMENT_CREATE");
  const canMoney = useCan("FINANCIAL_VIEW");
  const canCreate = canPost && canMoney;
  const list = useReconciliations(accountId);
  const [creating, setCreating] = useState(false);
  const [sending, setSending] = useState<AccountReconciliation | null>(null);
  const [responding, setResponding] = useState<AccountReconciliation | null>(null);
  const [pdfError, setPdfError] = useState<unknown>(null);
  const rows = list.data ?? [];

  const addButton = canCreate ? (
    <Button variant="contained" onClick={() => setCreating(true)}>
      {t("finance.reconciliation.add")}
    </Button>
  ) : undefined;

  return (
    <section aria-label={t("finance.reconciliation.title")} data-testid="reconciliation-section">
      <SectionHeader title={t("finance.reconciliation.title")}>
        {rows.length > 0 && addButton}
      </SectionHeader>
      <QueryState isPending={list.isPending} error={list.error} />
      {pdfError !== null && <ErrorState error={pdfError} />}
      {list.data && (
        <DataTable
          rows={rows}
          rowKey={(row) => row.id}
          empty={{
            title: t("finance.reconciliation.empty"),
            description: t("finance.reconciliation.emptyDescription"),
            action: addButton,
          }}
          columns={[
            {
              id: "asOfDate",
              header: t("finance.reconciliation.column.date"),
              render: (row) => formatDate(row.asOfDate),
            },
            {
              id: "company",
              header: t("finance.reconciliation.column.company"),
              render: (row) => row.companyTitle,
            },
            {
              id: "currency",
              header: t("finance.reconciliation.column.currency"),
              render: (row) => row.currency,
            },
            {
              id: "balance",
              header: t("finance.reconciliation.column.balance"),
              align: "right",
              render: (row) =>
                row.balance === null
                  ? "—"
                  : `${formatAmount(row.balance)} ${row.currency} · ${t(
                      `finance.reconciliation.side.${row.balanceSide}`,
                    )}`,
            },
            {
              id: "status",
              header: t("finance.reconciliation.column.status"),
              render: (row) => (
                <Chip
                  size="small"
                  color={STATUS_COLOR[row.status]}
                  variant="outlined"
                  label={t(`finance.reconciliation.status.${row.status}`)}
                />
              ),
            },
            {
              id: "sent",
              header: t("finance.reconciliation.column.sent"),
              render: (row) =>
                row.sentAt
                  ? t("finance.reconciliation.sentAt", {
                      date: dayOf(row.sentAt),
                      to: row.sentTo ?? "",
                    })
                  : t("finance.reconciliation.notSent"),
            },
            {
              id: "response",
              header: t("finance.reconciliation.column.response"),
              render: (row) =>
                row.respondedAt ? (
                  <>
                    {t("finance.reconciliation.answeredBy", {
                      date: dayOf(row.respondedAt),
                      by: row.respondedBy ?? "",
                    })}
                    {row.responseNote && (
                      <Typography variant="caption" color="text.secondary" component="p">
                        {row.responseNote}
                      </Typography>
                    )}
                  </>
                ) : (
                  t("finance.reconciliation.notAnswered")
                ),
            },
            {
              id: "actions",
              header: t("finance.reconciliation.column.actions"),
              align: "right",
              render: (row) => {
                const name = { company: row.companyTitle, currency: row.currency };
                return (
                  <Stack direction="row" spacing={0.5} sx={{ justifyContent: "flex-end" }}>
                    {canMoney && (
                      <Button
                        size="small"
                        aria-label={t("finance.reconciliation.row.pdf", name)}
                        onClick={() => {
                          setPdfError(null);
                          downloadReconciliationPdf(row).catch(setPdfError);
                        }}
                      >
                        {t("finance.reconciliation.action.pdf")}
                      </Button>
                    )}
                    {canCreate && canSend(row) && (
                      <Button
                        size="small"
                        aria-label={t("finance.reconciliation.row.send", name)}
                        onClick={() => setSending(row)}
                      >
                        {t("finance.reconciliation.action.send")}
                      </Button>
                    )}
                    {canPost && canRespond(row) && (
                      <Button
                        size="small"
                        aria-label={t("finance.reconciliation.row.respond", name)}
                        onClick={() => setResponding(row)}
                      >
                        {t("finance.reconciliation.action.respond")}
                      </Button>
                    )}
                  </Stack>
                );
              },
            },
          ]}
        />
      )}
      {creating && <CreateDialog accountId={accountId} onClose={() => setCreating(false)} />}
      {sending && (
        <SendDialog
          accountId={accountId}
          row={sending}
          defaultEmail={accountEmail ?? ""}
          onClose={() => setSending(null)}
        />
      )}
      {responding && (
        <RespondDialog accountId={accountId} row={responding} onClose={() => setResponding(null)} />
      )}
    </section>
  );
}

function CreateDialog({ accountId, onClose }: { accountId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const companies = activeCompanies(useAuthStore((state) => state.me?.companies));
  const initial = formDefaultCompanyId(useActiveCompanyId(), companies) ?? "";
  const [companyId, setCompanyId] = useState(initial);
  const [asOfDate, setAsOfDate] = useState("");
  const [currency, setCurrency] = useState("");
  const [companyError, setCompanyError] = useState(false);
  const create = useCreateReconciliation(accountId);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!companyId) {
      setCompanyError(true);
      document.getElementById("mutabakat-sirket")?.focus();
      return;
    }
    create.mutate(
      {
        companyId,
        asOfDate: asOfDate || undefined,
        currency: currency.trim().toUpperCase() || undefined,
      },
      { onSuccess: onClose },
    );
  };
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby="mutabakat-yeni-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="mutabakat-yeni-baslik">
          {t("finance.reconciliation.create.title")}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {create.isError && <ErrorState error={create.error} />}
            <TextField
              id="mutabakat-sirket"
              select
              required
              size="small"
              label={t("finance.reconciliation.create.company")}
              value={companyId}
              onChange={(event) => {
                setCompanyId(event.target.value);
                setCompanyError(false);
              }}
              error={companyError || companies.length === 0}
              helperText={
                companies.length === 0
                  ? t("finance.reconciliation.create.noCompany")
                  : companyError
                    ? t("finance.reconciliation.create.companyRequired")
                    : undefined
              }
            >
              {companies.map((company) => (
                <MenuItem key={company.id} value={company.id}>
                  {company.shortName}
                </MenuItem>
              ))}
            </TextField>
            <DateField
              id="mutabakat-tarih"
              size="small"
              label={t("finance.reconciliation.create.asOfDate")}
              helperText={t("finance.reconciliation.create.asOfDateHelp")}
              value={asOfDate}
              onChange={setAsOfDate}
            />
            <TextField
              id="mutabakat-para-birimi"
              size="small"
              label={t("finance.reconciliation.create.currency")}
              helperText={t("finance.reconciliation.create.currencyHelp")}
              value={currency}
              onChange={(event) => setCurrency(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 3, spellCheck: false } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={create.isPending}>
            {t("finance.reconciliation.create.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function SendDialog({
  accountId,
  row,
  defaultEmail,
  onClose,
}: {
  accountId: string;
  row: AccountReconciliation;
  defaultEmail: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const [email, setEmail] = useState(defaultEmail);
  const send = useSendReconciliation(accountId);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    send.mutate({ id: row.id, email: email.trim() || undefined }, { onSuccess: onClose });
  };
  return (
    <Dialog
      open
      fullWidth
      maxWidth="xs"
      onClose={onClose}
      aria-labelledby="mutabakat-gonder-baslik"
    >
      <form noValidate onSubmit={submit}>
        <DialogTitle id="mutabakat-gonder-baslik">
          {t("finance.reconciliation.send.title")}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {send.isError && <ErrorState error={send.error} />}
            <Typography variant="body2" color="text.secondary">
              {row.companyTitle} · {row.currency} · {formatDate(row.asOfDate)}
            </Typography>
            <TextField
              id="mutabakat-eposta"
              type="email"
              size="small"
              label={t("finance.reconciliation.send.email")}
              helperText={t("finance.reconciliation.send.emailHelp")}
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              slotProps={{ htmlInput: { spellCheck: false } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={send.isPending}>
            {t("finance.reconciliation.send.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function RespondDialog({
  accountId,
  row,
  onClose,
}: {
  accountId: string;
  row: AccountReconciliation;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const [status, setStatus] = useState<"AGREED" | "DISAGREED">("AGREED");
  const [note, setNote] = useState("");
  const [noteError, setNoteError] = useState(false);
  const respond = useRespondReconciliation(accountId);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (responseNoteMissing(status, note)) {
      setNoteError(true);
      document.getElementById("mutabakat-not")?.focus();
      return;
    }
    respond.mutate({ id: row.id, status, note: note.trim() || undefined }, { onSuccess: onClose });
  };
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby="mutabakat-yanit-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="mutabakat-yanit-baslik">
          {t("finance.reconciliation.respond.title")}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {respond.isError && <ErrorState error={respond.error} />}
            <Alert severity="info" icon={false}>
              {row.companyTitle} · {row.currency} · {formatDate(row.asOfDate)}
            </Alert>
            <FormControl>
              <FormLabel id="mutabakat-yanit-sonuc">
                {t("finance.reconciliation.respond.result")}
              </FormLabel>
              <RadioGroup
                aria-labelledby="mutabakat-yanit-sonuc"
                value={status}
                onChange={(event) => {
                  setStatus(event.target.value as "AGREED" | "DISAGREED");
                  setNoteError(false);
                }}
              >
                <FormControlLabel
                  value="AGREED"
                  control={<Radio />}
                  label={t("finance.reconciliation.respond.AGREED")}
                />
                <FormControlLabel
                  value="DISAGREED"
                  control={<Radio />}
                  label={t("finance.reconciliation.respond.DISAGREED")}
                />
              </RadioGroup>
            </FormControl>
            <TextField
              id="mutabakat-not"
              multiline
              minRows={2}
              size="small"
              required={status === "DISAGREED"}
              label={t("finance.reconciliation.respond.note")}
              value={note}
              onChange={(event) => {
                setNote(event.target.value);
                if (noteError && event.target.value.trim()) setNoteError(false);
              }}
              error={noteError}
              helperText={noteError ? t("finance.reconciliation.respond.noteRequired") : undefined}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={respond.isPending}>
            {t("finance.reconciliation.respond.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
