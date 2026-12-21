import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { FilePreviewDialog, type PreviewFileTarget } from "../../components/FilePreviewDialog";
import { TOKENS } from "../../theme";
import { formatDate, FormDialog, useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { useDocumentLabel } from "../selfservice/SelfDocumentsPage";
import type { DocumentSubmissionResponse } from "../selfservice/types";

type Action = "approve" | "reject";

export const DOCUMENT_SUBMISSIONS_KEY = ["document-submissions", "open"] as const;

/**
 * Şoför Masası evrak onay kuyruğu (sofor.md SFR-F08-005): incelemedeki başvurular. Filo Müdürü
 * (FLEET_EDIT; PATRON tüm izinlere sahip) belge no ve tarihleri düzenleyip onaylar ya da gerekçeyle
 * reddeder; onay belgenin yeni kaydını ekler, eskisi silinmez.
 */
export function DocumentSubmissionQueue() {
  const { t } = useTranslation();
  const label = useDocumentLabel();
  const canView = useCan("FLEET_VIEW");
  const canEdit = useCan("FLEET_EDIT");
  const client = useQueryClient();
  const [acting, setActing] = useState<{ row: DocumentSubmissionResponse; action: Action } | null>(
    null,
  );
  const [preview, setPreview] = useState<PreviewFileTarget | null>(null);
  const submissions = useQuery({
    queryKey: DOCUMENT_SUBMISSIONS_KEY,
    queryFn: () => apiGet<DocumentSubmissionResponse[]>("/fleet/document-submissions?open=true"),
    enabled: canView,
    refetchInterval: 60_000,
  });
  if (!canView || !submissions.data || submissions.data.length === 0) return null;

  return (
    <Paper
      variant="outlined"
      sx={{
        p: 2,
        borderRadius: 2,
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.warning}`,
        boxShadow: TOKENS.box.shadow,
        bgcolor: "#ffffff",
      }}
    >
      <Typography variant="h6" component="h2" sx={{ mb: 1.25 }}>
        {t("chat.desk.documents", { count: submissions.data.length })}
      </Typography>
      <Stack divider={<Divider flexItem />} spacing={1}>
        {submissions.data.map((row) => (
          <Stack
            key={row.id}
            direction={{ xs: "column", sm: "row" }}
            spacing={1}
            sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
            data-testid="document-submission"
          >
            <Stack
              spacing={0.25}
              sx={{
                minWidth: 0,
                ...(canEdit ? { cursor: "pointer" } : {}),
              }}
              onClick={canEdit ? () => setActing({ row, action: "approve" }) : undefined}
            >
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                <Typography sx={{ fontWeight: 600 }}>
                  {row.driverName} · {label(row)}
                </Typography>
                <Chip size="small" label={formatDateTime(row.createdAt)} />
              </Stack>
              <Typography variant="body2" color="text.secondary">
                {[
                  row.number && `${t("driverSelf.documents.number")}: ${row.number}`,
                  row.issuedOn &&
                    `${t("driverSelf.documents.issuedOn")}: ${formatDate(row.issuedOn)}`,
                  row.expiresOn &&
                    `${t("driverSelf.documents.expiresOn")}: ${formatDate(row.expiresOn)}`,
                ]
                  .filter(Boolean)
                  .join(" · ")}
              </Typography>
              {row.note && <Typography variant="body2">{row.note}</Typography>}
            </Stack>
            <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap", flexShrink: 0 }}>
              {row.fileIds.map((fileId, index) => (
                <Button
                  key={fileId}
                  size="small"
                  variant="outlined"
                  onClick={() =>
                    setPreview({
                      path: `/files/${fileId}/content`,
                      title: `${row.driverName ?? ""} · ${label(row)} · ${t("chat.desk.fileN", { n: index + 1 })}`,
                      fallbackName: `evrak-${index + 1}`,
                    })
                  }
                >
                  {t("chat.desk.fileN", { n: index + 1 })}
                </Button>
              ))}
              {canEdit && (
                <>
                  <Button
                    size="small"
                    variant="contained"
                    onClick={() => setActing({ row, action: "approve" })}
                  >
                    {t("chat.desk.approve")}
                  </Button>
                  <Button
                    size="small"
                    color="error"
                    onClick={() => setActing({ row, action: "reject" })}
                  >
                    {t("chat.desk.reject")}
                  </Button>
                </>
              )}
            </Stack>
          </Stack>
        ))}
      </Stack>
      {acting?.action === "approve" && (
        <DocumentApproveDialog
          row={acting.row}
          docLabel={`${acting.row.driverName ?? ""} · ${label(acting.row)}`}
          onClose={() => setActing(null)}
          onSaved={() => {
            setActing(null);
            void client.invalidateQueries({ queryKey: DOCUMENT_SUBMISSIONS_KEY });
          }}
        />
      )}
      {acting?.action === "reject" && (
        <FormDialog
          title={t("chat.desk.documentRejectTitle")}
          submitLabel={t("chat.desk.reject")}
          fields={[{ name: "note", label: t("chat.desk.note"), required: true }]}
          onClose={() => setActing(null)}
          onSaved={() => {
            setActing(null);
            void client.invalidateQueries({ queryKey: DOCUMENT_SUBMISSIONS_KEY });
          }}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/document-submissions/${acting.row.id}/reject`, {
              note: values.note || null,
            })
          }
        />
      )}
      <FilePreviewDialog file={preview} onClose={() => setPreview(null)} />
    </Paper>
  );
}

function DocumentApproveDialog({
  row,
  docLabel,
  onClose,
  onSaved,
}: {
  row: DocumentSubmissionResponse;
  docLabel: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const hasExpiry = row.hasExpiry !== false;
  const [number, setNumber] = useState(row.number ?? "");
  const [issuedOn, setIssuedOn] = useState(row.issuedOn ?? "");
  const [expiresOn, setExpiresOn] = useState(hasExpiry ? (row.expiresOn ?? "") : "");
  const [note, setNote] = useState("");
  const [validationError, setValidationError] = useState<string | null>(null);

  const approve = useMutation({
    mutationFn: () => {
      const origNumber = row.number ?? "";
      const origIssued = row.issuedOn ?? "";
      const origExpires = row.expiresOn ?? "";
      const cleanNumber = number.trim();
      const changed =
        cleanNumber !== origNumber ||
        issuedOn !== origIssued ||
        (hasExpiry && expiresOn !== origExpires) ||
        (!hasExpiry && Boolean(origExpires));
      const payload: Record<string, unknown> = { note: note.trim() || null };
      if (changed) {
        if (cleanNumber !== origNumber) payload.number = cleanNumber;
        if (issuedOn !== origIssued) {
          if (issuedOn) payload.issuedOn = issuedOn;
          else payload.clearIssuedOn = true;
        }
        if (!hasExpiry) {
          payload.clearExpiresOn = true;
        } else if (expiresOn !== origExpires) {
          if (expiresOn) payload.expiresOn = expiresOn;
          else payload.clearExpiresOn = true;
        }
      }
      return apiRequest("POST", `/fleet/document-submissions/${row.id}/approve`, payload);
    },
    onSuccess: onSaved,
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (hasExpiry && !expiresOn) {
      setValidationError(t("chat.desk.documentExpiryMissing"));
      return;
    }
    setValidationError(null);
    approve.mutate();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t("chat.desk.documentApproveTitle")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            <Typography variant="subtitle2" color="text.secondary">
              {docLabel}
            </Typography>
            <Alert severity="info">{t("chat.desk.documentApproveHint")}</Alert>
            {!hasExpiry && <Alert severity="warning">{t("chat.desk.documentOpenEndedHint")}</Alert>}
            {validationError && <Alert severity="error">{validationError}</Alert>}
            {approve.isError && <ErrorState error={approve.error} />}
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
                  required
                  fullWidth
                />
              )}
            </Stack>
            <TextField
              label={t("chat.desk.note")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={approve.isPending}>
            {t("chat.desk.approve")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
