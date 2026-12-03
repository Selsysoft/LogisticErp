import { Alert, Button, Link, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiDownload } from "../../api/client";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { journalQuery, useCompanyChoice, useJournalSummary } from "./accountingApi";
import { kindLabel } from "./accountingKinds";
import { formatAmount, QueryState, SectionHeader, today } from "./common";

function monthStart() {
  return `${today().slice(0, 8)}01`;
}

/**
 * Yevmiye fişi aktarımı (DA 13.10): şirket + dönem seçilir, özet (fiş/satır/borç/alacak, dengeli mi,
 * eksik eşlemeler) görülür, nötr Excel/CSV indirilir. Uçlar FINANCE_MANAGE ister.
 */
export function JournalExportPage() {
  const { t } = useTranslation();
  const choice = useCompanyChoice();
  const [from, setFrom] = useState(monthStart());
  const [to, setTo] = useState(today());
  const [downloadError, setDownloadError] = useState<unknown>(null);
  const summary = useJournalSummary(choice.companyId, from, to);
  const data = summary.data;

  const download = (format: "xlsx" | "csv") => {
    setDownloadError(null);
    apiDownload(
      `/finance/accounting/journal/export?${journalQuery(choice.companyId, from, to)}&format=${format}&program=NEUTRAL`,
      `yevmiye.${format}`,
    ).catch(setDownloadError);
  };

  return (
    <Paper sx={{ p: 2 }}>
      <SectionHeader title={t("accounting.journal.title")}>
        <Button variant="outlined" disabled={!data} onClick={() => download("xlsx")}>
          {t("accounting.journal.downloadXlsx")}
        </Button>
        <Button variant="outlined" disabled={!data} onClick={() => download("csv")}>
          {t("accounting.journal.downloadCsv")}
        </Button>
      </SectionHeader>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        {t("accounting.journal.hint")}
      </Typography>
      <Stack direction="row" useFlexGap sx={{ flexWrap: "wrap", gap: 1.5, mb: 2 }}>
        {choice.multi && (
          <TextField
            select
            size="small"
            id="yevmiye-sirket"
            label={t("accounting.journal.company")}
            value={choice.companyId}
            onChange={(event) => choice.setCompanyId(event.target.value)}
            sx={{ minWidth: { xs: "100%", sm: 220 } }}
          >
            {choice.companies.map((company) => (
              <MenuItem key={company.id} value={company.id}>
                {company.shortName}
              </MenuItem>
            ))}
          </TextField>
        )}
        <DateField
          id="yevmiye-baslangic"
          size="small"
          label={t("accounting.journal.from")}
          value={from}
          onChange={setFrom}
        />
        <DateField
          id="yevmiye-bitis"
          size="small"
          label={t("accounting.journal.to")}
          value={to}
          onChange={setTo}
        />
      </Stack>
      {!summary.isFetching && !data && !summary.error && (
        <Typography color="text.secondary">{t("accounting.journal.pickPeriod")}</Typography>
      )}
      <QueryState isPending={summary.isFetching && !data} error={summary.error} />
      {downloadError != null && <ErrorState error={downloadError} />}
      {data && data.voucherCount === 0 && data.lineCount === 0 && (
        <EmptyState title={t("accounting.journal.empty")} dense />
      )}
      {data && (data.voucherCount > 0 || data.lineCount > 0) && (
        <Stack spacing={2}>
          <Stack
            direction="row"
            useFlexGap
            sx={{ flexWrap: "wrap", gap: 3 }}
            data-testid="journal-totals"
          >
            <Figure
              label={t("accounting.journal.voucherCount")}
              value={String(data.voucherCount)}
            />
            <Figure label={t("accounting.journal.lineCount")} value={String(data.lineCount)} />
            <Figure
              label={t("accounting.journal.debitTotal")}
              value={formatAmount(data.debitTotal)}
            />
            <Figure
              label={t("accounting.journal.creditTotal")}
              value={formatAmount(data.creditTotal)}
            />
          </Stack>
          <Alert severity={data.balanced ? "success" : "error"}>
            {data.balanced ? t("accounting.journal.balanced") : t("accounting.journal.unbalanced")}
          </Alert>
        </Stack>
      )}
      {data && data.missingKinds.length > 0 && (
        <Alert severity="warning" sx={{ mt: 2 }}>
          <Typography component="div" sx={{ fontWeight: 600 }}>
            {t("accounting.journal.missingTitle")}
          </Typography>
          <Typography component="div" variant="body2">
            {t("accounting.journal.missingText")}
          </Typography>
          <ul>
            {data.missingKinds.map((kind) => (
              <li key={kind}>{kindLabel(t, kind)}</li>
            ))}
          </ul>
          <Link component={RouterLink} to="/finance/definitions#muhasebe-esleme">
            {t("accounting.journal.missingLink")}
          </Link>
        </Alert>
      )}
      {data && data.warnings.length > 0 && (
        <Alert severity="info" sx={{ mt: 2 }}>
          <Typography component="div" sx={{ fontWeight: 600 }}>
            {t("accounting.journal.warnings")}
          </Typography>
          <ul>
            {data.warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        </Alert>
      )}
    </Paper>
  );
}

function Figure({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <Typography variant="caption" color="text.secondary" component="div">
        {label}
      </Typography>
      <Typography variant="h6" component="div" sx={{ fontVariantNumeric: "tabular-nums" }}>
        {value}
      </Typography>
    </div>
  );
}
