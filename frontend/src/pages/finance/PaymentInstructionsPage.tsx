import { Alert, Button, Chip, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, formatAmount, formatDate, QueryState, SectionHeader, useFunds } from "./common";
import {
  instructionQuery,
  type PaymentInstructionLine,
  usePaymentInstructions,
} from "./paymentInstructionApi";

/**
 * Ödeme talimat listesi (DA 13.9): onaylanmış ödemeler seçilen banka hesabından toplu talimat olarak
 * dışa aktarılır. Yalnız banka hesapları seçilir (kasa yok); IBAN ön izlemede sunucuda maskelidir.
 * Uç FINANCE_APPROVE ister; sekme ve sayfa izinsiz kullanıcıya görünmez.
 */
export function PaymentInstructionsPage() {
  const { t } = useTranslation();
  const funds = useFunds();
  const banks = (funds.data ?? []).filter((fund) => fund.kind === "BANK" && fund.active);
  const [bankId, setBankId] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [downloadError, setDownloadError] = useState<unknown>(null);
  const preview = usePaymentInstructions(bankId, from, to);
  const batch = preview.data;

  const download = (format: "xlsx" | "csv") => {
    setDownloadError(null);
    const params = instructionQuery(bankId, from, to);
    params.set("format", format);
    params.set("layout", "NEUTRAL");
    apiDownload(`/finance/payment-instructions/export?${params}`, `odeme-talimati.${format}`).catch(
      setDownloadError,
    );
  };

  const columns = [
    {
      id: "payee",
      header: t("paymentInstructions.payee"),
      render: (line: PaymentInstructionLine) => (
        <>
          {line.payeeName ?? "—"}
          {line.holder && line.holder !== line.payeeName && (
            <Typography variant="caption" color="text.secondary" component="div">
              {line.holder}
            </Typography>
          )}
          {line.self && <Chip size="small" label={t("paymentInstructions.self")} sx={{ ml: 1 }} />}
        </>
      ),
    },
    {
      id: "iban",
      header: t("paymentInstructions.iban"),
      render: (line: PaymentInstructionLine) =>
        line.iban ? (
          line.iban
        ) : (
          <Chip size="small" color="warning" label={t("paymentInstructions.ibanMissing")} />
        ),
    },
    {
      id: "amount",
      header: t("paymentInstructions.amount"),
      align: "right" as const,
      render: (line: PaymentInstructionLine) => `${formatAmount(line.amount)} ${line.currency}`,
    },
    {
      id: "dueDate",
      header: t("paymentInstructions.dueDate"),
      render: (line: PaymentInstructionLine) => (line.dueDate ? formatDate(line.dueDate) : "—"),
    },
    {
      id: "description",
      header: t("paymentInstructions.description"),
      render: (line: PaymentInstructionLine) => line.description ?? "",
    },
    {
      id: "source",
      header: t("paymentInstructions.source"),
      render: (line: PaymentInstructionLine) =>
        t(`paymentInstructions.sourceType.${line.sourceType}`),
    },
    {
      id: "status",
      header: t("paymentInstructions.status"),
      render: (line: PaymentInstructionLine) => (
        <Chip size="small" label={t(`paymentInstructions.statusLabel.${line.status}`)} />
      ),
    },
  ];

  return (
    <Paper sx={{ p: 2 }}>
      <SectionHeader title={t("paymentInstructions.title")}>
        <Button
          variant="outlined"
          disabled={!batch || batch.lines.length === 0}
          onClick={() => download("xlsx")}
        >
          {t("paymentInstructions.downloadXlsx")}
        </Button>
        <Button
          variant="outlined"
          disabled={!batch || batch.lines.length === 0}
          onClick={() => download("csv")}
        >
          {t("paymentInstructions.downloadCsv")}
        </Button>
      </SectionHeader>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        {t("paymentInstructions.hint")}
      </Typography>
      <Stack direction="row" useFlexGap sx={{ flexWrap: "wrap", gap: 1.5, mb: 2 }}>
        <TextField
          select
          size="small"
          id="talimat-banka"
          label={t("paymentInstructions.bank")}
          value={bankId}
          onChange={(event) => setBankId(event.target.value)}
          sx={{ minWidth: { xs: "100%", sm: 260 } }}
        >
          {banks.map((bank) => (
            <MenuItem key={bank.id} value={bank.id}>
              {bank.name} ({bank.currency})
            </MenuItem>
          ))}
        </TextField>
        <DateField
          id="talimat-baslangic"
          size="small"
          label={t("paymentInstructions.from")}
          value={from}
          onChange={setFrom}
        />
        <DateField
          id="talimat-bitis"
          size="small"
          label={t("paymentInstructions.to")}
          value={to}
          onChange={setTo}
        />
      </Stack>
      {funds.isSuccess && banks.length === 0 && (
        <Alert severity="info">{t("paymentInstructions.noBankHint")}</Alert>
      )}
      {bankId === "" && banks.length > 0 && (
        <Typography color="text.secondary">{t("paymentInstructions.pickBank")}</Typography>
      )}
      {bankId !== "" && <QueryState isPending={preview.isPending} error={preview.error} />}
      {downloadError != null && <ErrorState error={downloadError} />}
      {batch && (
        <>
          {batch.missingIbanCount > 0 && (
            <Alert severity="warning" sx={{ mb: 2 }}>
              {t("paymentInstructions.missingIban", { count: batch.missingIbanCount })}
            </Alert>
          )}
          {batch.debitIban && (
            <Typography variant="body2" sx={{ mb: 1 }}>
              {t("paymentInstructions.debitIban")}: {batch.debitIban}
            </Typography>
          )}
          <DataTable
            rows={batch.lines}
            rowKey={(line) => `${line.sourceType}:${line.sourceId}`}
            columns={columns}
            empty={{
              title: t("paymentInstructions.empty"),
              description: t("paymentInstructions.emptyHint"),
            }}
            totals={
              batch.lines.length > 0
                ? [
                    t("paymentInstructions.total"),
                    "",
                    `${formatAmount(batch.total)} ${batch.currency}`,
                    "",
                    t("paymentInstructions.lineCount", { count: batch.lines.length }),
                    "",
                    "",
                  ]
                : undefined
            }
          />
        </>
      )}
    </Paper>
  );
}
