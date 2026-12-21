import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { ContextChatButton } from "../chat/ContextChatButton";
import { formatDate } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { newClientId, useMyDocuments, useSubmitDocument, useSubmittableDocumentTypes } from "./api";
import { Section, SelfError } from "./parts";
import { SelfListFilterBar, SelfListPagination, useSelfListFilter } from "./SelfListControls";
import type { DocumentExpiryState, MyDocumentRow } from "./types";

const STATE_TONE: Record<DocumentExpiryState, "success" | "warning" | "error" | "default"> = {
  VALID: "success",
  EXPIRING: "warning",
  EXPIRED: "error",
  NO_EXPIRY: "success",
  MISSING: "default",
};

const COMPLIANCE_TYPES = ["LICENSE", "SRC", "PSYCHOTECHNIC", "DRIVER_ADR", "HEALTH"];
const MAX_FILES = 3;

/** Başvurunun hedefi: uygunluk belgesi türü (`C:LICENSE`) ya da personel evrakı türü (`P:<id>`). */
function targetOf(row: MyDocumentRow): string {
  return row.source === "COMPLIANCE" ? `C:${row.code}` : `P:${row.personnelTypeId}`;
}

export function useDocumentLabel() {
  const { t } = useTranslation();
  return (row: { source: string; code: string | null; name: string | null }) =>
    row.source === "COMPLIANCE" ? t(`fleet.docType.${row.code}`) : (row.name ?? row.code ?? "");
}

/**
 * Belge yükleme (SFR-F08-002): tür, numara, tarihler ve 1–3 dosya (JPEG/PNG/PDF). `target`
 * verilirse tür sabittir (satırdaki "Yükle/Yenile").
 */
export function SubmitDocumentDialog({
  target,
  onClose,
}: {
  target: MyDocumentRow | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const label = useDocumentLabel();
  const titleId = useId();
  const personnelTypes = useSubmittableDocumentTypes(target === null);
  const [choice, setChoice] = useState(target ? targetOf(target) : "");
  const [number, setNumber] = useState("");
  const [issuedOn, setIssuedOn] = useState("");
  const [expiresOn, setExpiresOn] = useState("");
  const [note, setNote] = useState("");
  const [files, setFiles] = useState<File[]>([]);
  const [clientId] = useState(newClientId);
  const submit = useSubmitDocument();

  const options = [
    ...COMPLIANCE_TYPES.map((code) => ({
      value: `C:${code}`,
      label: label({ source: "COMPLIANCE", code, name: null }),
      hasExpiry: true,
    })),
    ...(personnelTypes.data ?? []).map((row) => ({
      value: targetOf(row),
      label: label(row),
      hasExpiry: row.hasExpiry,
    })),
  ];
  const hasExpiry = target
    ? target.hasExpiry
    : (options.find((option) => option.value === choice)?.hasExpiry ?? true);

  const send = (event: FormEvent) => {
    event.preventDefault();
    if (!choice || files.length === 0) return;
    const [kind, value] = [choice.slice(0, 1), choice.slice(2)];
    submit.mutate(
      {
        clientId,
        complianceType: kind === "C" ? value : null,
        personnelTypeId: kind === "P" ? value : null,
        number,
        issuedOn,
        expiresOn: hasExpiry ? expiresOn : "",
        note,
        files,
      },
      { onSuccess: onClose },
    );
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" noValidate onSubmit={send}>
        <DialogTitle id={titleId}>
          {target
            ? t("driverSelf.documents.uploadFor", { name: label(target) })
            : t("driverSelf.documents.uploadOther")}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {!target && (
              <TextField
                select
                required
                label={t("driverSelf.documents.type")}
                value={choice}
                onChange={(event) => setChoice(event.target.value)}
              >
                {options.map((option) => (
                  <MenuItem key={option.value} value={option.value}>
                    {option.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField
              label={t("driverSelf.documents.number")}
              value={number}
              onChange={(event) => setNumber(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateField
                label={t("driverSelf.documents.issuedOn")}
                value={issuedOn}
                onChange={setIssuedOn}
                fullWidth
              />
              {hasExpiry && (
                <DateField
                  label={t("driverSelf.documents.expiresOn")}
                  value={expiresOn}
                  onChange={setExpiresOn}
                  fullWidth
                />
              )}
            </Stack>
            <TextField
              label={t("driverSelf.documents.note")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            {files.map((file, index) => (
              <Stack key={`${file.name}-${index}`} direction="row" sx={{ alignItems: "center" }}>
                <Typography variant="body2" sx={{ flex: 1 }}>
                  {file.name}
                </Typography>
                <Button size="small" onClick={() => setFiles(files.filter((_, i) => i !== index))}>
                  {t("driverSelf.documents.removeFile")}
                </Button>
              </Stack>
            ))}
            {files.length < MAX_FILES && (
              <Button variant="outlined" component="label">
                {t("driverSelf.documents.addFile", { count: files.length })}
                <input
                  hidden
                  multiple
                  type="file"
                  accept="image/jpeg,image/png,application/pdf"
                  data-testid="document-files"
                  onChange={(event) => {
                    const picked = Array.from(event.target.files ?? []);
                    setFiles([...files, ...picked].slice(0, MAX_FILES));
                    event.target.value = "";
                  }}
                />
              </Button>
            )}
            <Typography variant="body2" color="text.secondary">
              {t("driverSelf.documents.reviewHint")}
            </Typography>
            {submit.error && <ErrorState error={submit.error} />}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("driverSelf.keep")}</Button>
          <Button
            type="submit"
            variant="contained"
            disabled={!choice || files.length === 0 || submit.isPending}
          >
            {t("driverSelf.documents.send")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/** Hesabım › Evraklarım (SFR-050…052): iki belge sisteminin tek listesi ve yükleme. */
export function SelfDocumentsPage() {
  const { t } = useTranslation();
  const label = useDocumentLabel();
  const documents = useMyDocuments();
  const [uploading, setUploading] = useState<MyDocumentRow | null | undefined>(undefined);
  const rows = documents.data;
  const list = useSelfListFilter(rows, {
    dateOf: (row) => row.expiresOn ?? row.issuedOn ?? row.latest?.createdAt,
    searchOf: (row) => [label(row), row.number, row.code].filter(Boolean).join(" "),
  });

  return (
    <Stack spacing={2}>
      <SelfError error={documents.error} />
      <Box>
        <Button variant="outlined" onClick={() => setUploading(null)}>
          {t("driverSelf.documents.uploadOther")}
        </Button>
      </Box>
      {rows && rows.length === 0 && <EmptyState dense title={t("driverSelf.documents.empty")} />}
      {rows && rows.length > 0 && (
        <SelfListFilterBar
          from={list.from}
          onFromChange={list.setFrom}
          to={list.to}
          onToChange={list.setTo}
          query={list.query}
          onQueryChange={list.setQuery}
          pageSize={list.pageSize}
          onPageSizeChange={list.setPageSize}
          hasFilter={list.hasFilter}
          onClear={list.clear}
        />
      )}
      {list.pageItems.map((row) => {
        const latest = row.latest;
        const pending = latest?.status === "SUBMITTED";
        return (
          <Section
            key={targetOf(row)}
            title={label(row)}
            action={
              <Chip
                size="small"
                color={STATE_TONE[row.state]}
                label={t(`driverSelf.documents.state.${row.state}`)}
              />
            }
          >
            {row.documentId && (
              <Typography variant="body2" color="text.secondary">
                {[
                  row.number && `${t("driverSelf.documents.number")}: ${row.number}`,
                  row.expiresOn && row.state !== "NO_EXPIRY"
                    ? t("driverSelf.documents.until", { date: formatDate(row.expiresOn) })
                    : t("driverSelf.documents.noExpiry"),
                ]
                  .filter(Boolean)
                  .join(" · ")}
              </Typography>
            )}
            {latest && (
              <Stack spacing={0.5} sx={{ mt: 1 }}>
                <Typography variant="body2">
                  {t(`driverSelf.documents.submission.${latest.status}`)} ·{" "}
                  {formatDateTime(latest.createdAt)}
                </Typography>
                {latest.status === "REJECTED" && latest.decisionNote && (
                  <Alert severity="error">{latest.decisionNote}</Alert>
                )}
                <ContextChatButton
                  title={`${t("chat.context")} · ${label(row)}`}
                  scope={{ side: "driver", contextType: "DRIVER_DOCUMENT", contextId: latest.id }}
                />
              </Stack>
            )}
            {!pending && (
              <Button sx={{ mt: 1, px: 0 }} onClick={() => setUploading(row)}>
                {row.documentId
                  ? t("driverSelf.documents.renew")
                  : t("driverSelf.documents.upload")}
              </Button>
            )}
          </Section>
        );
      })}
      {rows && rows.length > 0 && (
        <SelfListPagination
          total={list.total}
          start={list.start}
          end={list.end}
          page={list.page}
          totalPages={list.totalPages}
          onPageChange={list.setPage}
          hasFilter={list.hasFilter}
        />
      )}
      {uploading !== undefined && (
        <SubmitDocumentDialog target={uploading} onClose={() => setUploading(undefined)} />
      )}
    </Stack>
  );
}
