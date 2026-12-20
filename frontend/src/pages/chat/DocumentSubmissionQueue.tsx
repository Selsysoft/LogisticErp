import { Alert, Button, Chip, Divider, Paper, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiBlobUrl, apiGet, apiRequest } from "../../api/client";
import { TOKENS } from "../../theme";
import { formatDate, FormDialog, useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { useDocumentLabel } from "../selfservice/SelfDocumentsPage";
import type { DocumentSubmissionResponse } from "../selfservice/types";

type Action = "approve" | "reject";

export const DOCUMENT_SUBMISSIONS_KEY = ["document-submissions", "open"] as const;

/**
 * Şoför Masası evrak onay kuyruğu (sofor.md SFR-F08-005): incelemedeki başvurular. Filo Müdürü
 * (FLEET_EDIT; PATRON tüm izinlere sahip) onaylar ya da gerekçeyle reddeder; onay belgenin yeni
 * kaydını ekler, eskisi silinmez.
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
  const submissions = useQuery({
    queryKey: DOCUMENT_SUBMISSIONS_KEY,
    queryFn: () => apiGet<DocumentSubmissionResponse[]>("/fleet/document-submissions?open=true"),
    enabled: canView,
    refetchInterval: 60_000,
  });
  if (!canView || !submissions.data || submissions.data.length === 0) return null;

  const openFile = async (fileId: string) => {
    window.open(await apiBlobUrl(`/files/${fileId}/content`), "_blank", "noopener");
  };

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
            <Stack spacing={0.25} sx={{ minWidth: 0 }}>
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
                  onClick={() => openFile(fileId)}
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
      {acting && (
        <FormDialog
          title={t(`chat.desk.document${acting.action === "approve" ? "Approve" : "Reject"}Title`)}
          submitLabel={t(`chat.desk.${acting.action}`)}
          notice={() =>
            acting.action === "approve" ? (
              <Alert severity="info">{t("chat.desk.documentApproveHint")}</Alert>
            ) : null
          }
          fields={[
            { name: "note", label: t("chat.desk.note"), required: acting.action === "reject" },
          ]}
          onClose={() => setActing(null)}
          onSaved={() => {
            setActing(null);
            void client.invalidateQueries({ queryKey: DOCUMENT_SUBMISSIONS_KEY });
          }}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/document-submissions/${acting.row.id}/${acting.action}`, {
              note: values.note || null,
            })
          }
        />
      )}
    </Paper>
  );
}
