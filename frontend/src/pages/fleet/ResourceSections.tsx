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
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet, apiRequest, apiUpload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DateField } from "../../components/DateField";
import { orNull } from "../crm/common";
import { StoredFile } from "../crm/types";
import {
  DataTable,
  FormDialog,
  formatDate,
  QueryState,
  SectionHeader,
  today,
  useCan,
} from "../finance/common";
import { ComplianceDocument, FleetSettings, ResourceBlock } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

type Subject = "VEHICLE" | "DRIVER";

const DOC_TYPES: Record<Subject, string[]> = {
  VEHICLE: [
    "INSPECTION",
    "TRAFFIC_INSURANCE",
    "KASKO",
    "K_CERTIFICATE",
    "U_ETT",
    "EXHAUST",
    "VEHICLE_ADR",
    "REGISTRATION",
    "CMR_INSURANCE",
  ],
  DRIVER: ["LICENSE", "SRC", "PSYCHOTECHNIC", "DRIVER_ADR", "HEALTH"],
};
export const VEHICLE_DOC_TYPES = DOC_TYPES.VEHICLE;
/** P4-B1b: bitiş tarihi boş bırakılabilen (süresiz) belgeler (sunucu `OPEN_ENDED_DOCUMENTS`). */
export const OPEN_ENDED_DOCUMENTS = new Set(["REGISTRATION"]);

/** Bitişe bu kadar gün (ve daha az) kala belge sarı uyarıyla gösterilir. */
export const DOCUMENT_WARN_DAYS = 30;
const DAY_MS = 86_400_000;
/** Belge eki için dosya sahibi tipi (sunucu `FleetFilePolicies`). */
const DOCUMENT_OWNER = "COMPLIANCE_DOCUMENT";

/** `expiresOn` ile bugün arasındaki gün farkı (bugün biten belge 0, dünkü −1). */
export function daysLeft(expiresOn: string, now: string) {
  return Math.round((Date.parse(expiresOn) - Date.parse(now)) / DAY_MS);
}

function ExpiryChip({ expiresOn }: { expiresOn: string | null }) {
  const { t } = useTranslation();
  if (expiresOn === null) {
    return <Chip size="small" color="success" label={t("fleet.openEnded.noExpiry")} />;
  }
  const days = daysLeft(expiresOn, today());
  if (days < 0) {
    return (
      <Chip
        size="small"
        color="error"
        label={t("fleet.card.expiredAgo", { count: Math.abs(days) })}
      />
    );
  }
  return (
    <Chip
      size="small"
      color={days <= DOCUMENT_WARN_DAYS ? "warning" : "success"}
      label={days === 0 ? t("fleet.card.expiresToday") : t("fleet.card.daysLeft", { count: days })}
    />
  );
}

const filesKey = (documentId: string) => ["crm", "files", DOCUMENT_OWNER, documentId];
const uploadPath = (documentId: string) =>
  `/files?ownerType=${DOCUMENT_OWNER}&ownerId=${documentId}`;

function uploadForm(file: File) {
  const form = new FormData();
  form.append("file", file);
  return form;
}

/** Belgenin ekleri: dosya adı (indir) + yeni dosya yükleme. */
function DocumentFiles({ document }: { document: ComplianceDocument }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const files = useQuery({
    queryKey: filesKey(document.id),
    queryFn: () => apiGet<StoredFile[]>(uploadPath(document.id)),
  });
  const upload = useMutation({
    mutationFn: (file: File) => apiUpload(uploadPath(document.id), uploadForm(file)),
    // Ruhsat görseli eksiği (P5-F4) giderilince liste/çekmece ikonu da yenilensin.
    onSuccess: () =>
      Promise.all([
        client.invalidateQueries({ queryKey: filesKey(document.id) }),
        client.invalidateQueries({ queryKey: ["fleet"] }),
        client.invalidateQueries({ queryKey: ["reports", "completeness"] }),
      ]),
  });
  const download = useMutation({
    mutationFn: (file: StoredFile) => apiDownload(`/files/${file.id}/content`, file.fileName),
  });
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (file) upload.mutate(file);
  };
  const typeName = t(`fleet.docType.${document.docType}`);
  return (
    <Stack spacing={0.5} sx={{ alignItems: "flex-start" }}>
      {(files.data ?? []).map((file) => (
        <Button
          key={file.id}
          size="small"
          sx={{ p: 0, minWidth: 0, textTransform: "none" }}
          onClick={() => download.mutate(file)}
        >
          {file.fileName}
        </Button>
      ))}
      {canEdit && (
        <Button
          size="small"
          component="label"
          disabled={upload.isPending}
          aria-label={t("fleet.card.uploadFor", { name: typeName })}
        >
          {t("fleet.card.upload")}
          <input hidden type="file" accept=".pdf,.png,.jpg,.jpeg" onChange={onPick} />
        </Button>
      )}
      {(upload.isError || download.isError) && (
        <ErrorState error={upload.error ?? download.error} />
      )}
    </Stack>
  );
}

/**
 * Yeni belge: tür + no + düzenlenme/bitiş tarihi + isteğe bağlı dosya. Belge kaydı önce yazılır,
 * dosya ardından belgeye eklenir (`COMPLIANCE_DOCUMENT` sahibi). Dosya yüklenemezse belge kalır ve
 * hata gösterilir; dosya tablodaki "Dosya yükle" ile yeniden eklenebilir.
 */
function DocumentDialog({
  subject,
  id,
  onClose,
  onSaved,
}: {
  subject: Subject;
  id: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const [values, setValues] = useState({ docType: "", number: "", issuedOn: "", expiresOn: "" });
  const [file, setFile] = useState<File | null>(null);
  const [touched, setTouched] = useState(false);
  const save = useMutation({
    mutationFn: async () => {
      const document = await apiRequest<ComplianceDocument>(
        "POST",
        `/fleet/${subject}/${id}/documents`,
        {
          docType: values.docType,
          number: orNull(values.number),
          issuedOn: orNull(values.issuedOn),
          expiresOn: orNull(values.expiresOn),
        },
      );
      if (file && document?.id) {
        await apiUpload(uploadPath(document.id), uploadForm(file));
      }
    },
    onSuccess: onSaved,
  });
  const set = (name: keyof typeof values) => (event: { target: { value: string } }) =>
    setValues((current) => ({ ...current, [name]: event.target.value }));
  const openEnded = OPEN_ENDED_DOCUMENTS.has(values.docType);
  const missing = (name: "docType" | "expiresOn") =>
    touched && values[name] === "" && !(name === "expiresOn" && openEnded);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (values.docType && (values.expiresOn || openEnded)) save.mutate();
  };
  const required = t("common.required");
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose}>
      <form noValidate onSubmit={submit}>
        <DialogTitle>{t("fleet.action.addDocument")}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              select
              required
              label={t("fleet.field.docType")}
              value={values.docType}
              onChange={set("docType")}
              error={missing("docType")}
              helperText={missing("docType") ? required : undefined}
            >
              {DOC_TYPES[subject].map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`fleet.docType.${value}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              label={t("finance.field.number")}
              value={values.number}
              onChange={set("number")}
            />
            <DateField
              label={t("fleet.field.issuedOn")}
              value={values.issuedOn}
              onChange={(iso) => set("issuedOn")({ target: { value: iso } })}
            />
            <DateField
              required={!openEnded}
              label={t("fleet.field.expiresOn")}
              value={values.expiresOn}
              onChange={(iso) => set("expiresOn")({ target: { value: iso } })}
              error={missing("expiresOn")}
              helperText={
                missing("expiresOn")
                  ? required
                  : openEnded
                    ? t("fleet.openEnded.expiryOptional")
                    : undefined
              }
            />
            <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
              <Button variant="outlined" component="label">
                {t("fleet.card.chooseFile")}
                <input
                  hidden
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg"
                  aria-label={t("fleet.card.chooseFile")}
                  onChange={(event) => setFile(event.target.files?.[0] ?? null)}
                />
              </Button>
              <Typography variant="body2" color="text.secondary">
                {file?.name ?? t("fleet.card.noFile")}
              </Typography>
            </Stack>
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/** Uyum belgeleri (araç/sürücü): tür, bitiş, kalan gün ve ekli dosya (P4-UI1b). */
export function DocumentsSection({
  subject,
  id,
  trailer = false,
}: {
  subject: Subject;
  id: string;
  /** Paket 15 K3: dorsede zorunlu küme `requiredTrailerDocuments`. */
  trailer?: boolean;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [adding, setAdding] = useState(false);
  const key = ["fleet", "documents", subject, id];

  const documents = useQuery({
    queryKey: key,
    queryFn: () => apiGet<ComplianceDocument[]>(`/fleet/${subject}/${id}/documents`),
  });
  const settings = useQuery({
    queryKey: ["fleet", "settings"],
    queryFn: () => apiGet<FleetSettings>("/fleet/settings"),
  });
  const required =
    (subject === "DRIVER"
      ? settings.data?.requiredDriverDocuments
      : trailer
        ? settings.data?.requiredTrailerDocuments
        : settings.data?.requiredVehicleDocuments) ?? [];
  const present = new Set((documents.data ?? []).map((row) => row.docType));
  const missingRequired = documents.data ? required.filter((type) => !present.has(type)) : [];
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const remove = useMutation({
    mutationFn: (documentId: string) => apiRequest("DELETE", `/fleet/documents/${documentId}`),
    onSuccess: refresh,
  });

  return (
    <Box>
      <SectionHeader title={t("fleet.sections.documents")}>
        {canEdit && (
          <Button variant="outlined" onClick={() => setAdding(true)}>
            {t("fleet.action.addDocument")}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      {missingRequired.length > 0 && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          {t("fleet.card.missingRequired", {
            list: missingRequired.map((type) => t(`fleet.docType.${type}`)).join(", "),
          })}
        </Alert>
      )}
      <QueryState isPending={documents.isPending} error={documents.error} />
      {documents.data && (
        <DataTable
          rows={documents.data}
          rowKey={(row) => row.id}
          columns={[
            {
              id: "docType",
              header: t("fleet.field.docType"),
              render: (r) => t(`fleet.docType.${r.docType}`),
            },
            { id: "number", header: t("finance.field.number"), render: (r) => r.number },
            {
              id: "expiresOn",
              header: t("fleet.field.expiresOn"),
              render: (r) =>
                r.expiresOn ? formatDate(r.expiresOn) : t("fleet.openEnded.noExpiry"),
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => <ExpiryChip expiresOn={r.expiresOn} />,
            },
            {
              id: "files",
              header: t("fleet.card.file"),
              render: (r) => <DocumentFiles document={r} />,
            },
            {
              id: "actions",
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit && (
                  <Button
                    size="small"
                    color="error"
                    aria-label={`${t(`fleet.docType.${r.docType}`)} ${t("common.delete")}`}
                    onClick={() => remove.mutate(r.id)}
                  >
                    {t("common.delete")}
                  </Button>
                ),
            },
          ]}
        />
      )}
      {adding && (
        <DocumentDialog
          subject={subject}
          id={id}
          onClose={() => setAdding(false)}
          onSaved={() => {
            setAdding(false);
            void refresh();
            void client.invalidateQueries({ queryKey: ["crm", "files", DOCUMENT_OWNER] });
          }}
        />
      )}
    </Box>
  );
}

export function BlocksSection({ subject, id }: { subject: Subject; id: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [adding, setAdding] = useState(false);

  const blocks = useQuery({
    queryKey: ["fleet", "blocks", subject, id],
    queryFn: () => apiGet<ResourceBlock[]>(`/fleet/${subject}/${id}/blocks`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const remove = useMutation({
    mutationFn: (blockId: string) => apiRequest("DELETE", `/fleet/blocks/${blockId}`),
    onSuccess: refresh,
  });

  return (
    <Box>
      <SectionHeader title={t("fleet.sections.blocks")}>
        {canEdit && (
          <Button variant="outlined" onClick={() => setAdding(true)}>
            {t("fleet.action.addBlock")}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      <QueryState isPending={blocks.isPending} error={blocks.error} />
      {blocks.data && (
        <DataTable
          rows={blocks.data}
          rowKey={(row) => row.id}
          columns={[
            { header: t("finance.field.from"), render: (r) => formatDate(r.startDate) },
            { header: t("finance.field.to"), render: (r) => formatDate(r.endDate) },
            { header: t("finance.field.description"), render: (r) => r.reason },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit && (
                  <Button size="small" color="error" onClick={() => remove.mutate(r.id)}>
                    {t("common.delete")}
                  </Button>
                ),
            },
          ]}
        />
      )}
      {adding && (
        <FormDialog
          title={t("fleet.action.addBlock")}
          fields={[
            {
              name: "startDate",
              label: t("finance.field.from"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "endDate",
              label: t("finance.field.to"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "reason", label: t("finance.field.description") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/${subject}/${id}/blocks`, {
              startDate: values.startDate,
              endDate: values.endDate,
              reason: orNull(values.reason),
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
    </Box>
  );
}
