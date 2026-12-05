import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  ListSubheader,
  MenuItem,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiBlobUrl, apiDownload, apiGet, apiRequest, apiUpload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, QueryState, SectionHeader, useCan } from "../finance/common";
import { formatDateTime } from "./common";
import { FieldGrid } from "../../components/FieldGrid";

/** Şema `ShipmentFileTypeResponse`. */
export interface ShipmentFileType {
  id: string;
  code: string;
  name: string;
  builtin: boolean;
  active: boolean;
}

/** Şema `ShipmentFileResponse` (P6-B2). Türsüz eski dosyada tür alanları boştur. */
export interface ShipmentFile {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  previewable: boolean;
  documentTypeId: string | null;
  documentTypeCode: string | null;
  documentTypeName: string | null;
  documentNo: string | null;
  description: string | null;
  createdBy: string;
  createdByName: string | null;
  createdAt: string;
}

const KILOBYTE = 1024;

export function UploadDialog({
  shipmentId,
  onClose,
  onSaved,
  presetTypeCode,
}: {
  shipmentId: string;
  onClose: () => void;
  onSaved: () => void;
  /** Dosya türü kodu (ör. DAMAGE_PHOTO): tür listesi gelince kodla seçilir. */
  presetTypeCode?: string;
}) {
  const { t } = useTranslation();
  const types = useQuery({
    queryKey: ["shipment", "file-types", "active"],
    queryFn: () => apiGet<ShipmentFileType[]>("/shipment/file-types?activeOnly=true"),
  });
  const [pickedTypeId, setTypeId] = useState("");
  const presetId = presetTypeCode
    ? (types.data ?? []).find((type) => type.code === presetTypeCode)?.id
    : undefined;
  const typeId = pickedTypeId || presetId || "";
  const [documentNo, setDocumentNo] = useState("");
  const [description, setDescription] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [submitted, setSubmitted] = useState(false);
  const upload = useMutation({
    mutationFn: () => {
      const form = new FormData();
      form.append("file", file as File);
      const params = new URLSearchParams({ documentTypeId: typeId });
      if (documentNo.trim()) params.set("documentNo", documentNo.trim());
      if (description.trim()) params.set("description", description.trim());
      return apiUpload(`/shipment/shipments/${shipmentId}/files?${params.toString()}`, form);
    },
    onSuccess: onSaved,
  });
  const builtin = (types.data ?? []).filter((type) => type.builtin);
  const company = (types.data ?? []).filter((type) => !type.builtin);

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    setSubmitted(true);
    if (typeId && file) upload.mutate();
  };
  const onPick = (event: ChangeEvent<HTMLInputElement>) => setFile(event.target.files?.[0] ?? null);

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby="belge-yukle-baslik">
      <form onSubmit={onSubmit} noValidate>
        <DialogTitle id="belge-yukle-baslik">
          {t("shipmentMovements.files.dialogTitle")}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            <TextField
              select
              required
              id="belge-turu"
              label={t("shipmentMovements.files.type")}
              value={typeId}
              onChange={(event) => setTypeId(event.target.value)}
              error={submitted && !typeId}
              helperText={submitted && !typeId ? t("shipmentMovements.files.required") : undefined}
            >
              {builtin.length > 0 && (
                <ListSubheader>{t("shipmentMovements.files.typeGroupBuiltin")}</ListSubheader>
              )}
              {builtin.map((type) => (
                <MenuItem key={type.id} value={type.id}>
                  {type.name}
                </MenuItem>
              ))}
              {company.length > 0 && (
                <ListSubheader>{t("shipmentMovements.files.typeGroupCompany")}</ListSubheader>
              )}
              {company.map((type) => (
                <MenuItem key={type.id} value={type.id}>
                  {type.name}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="belge-no"
              label={t("shipmentMovements.files.documentNo")}
              value={documentNo}
              onChange={(event) => setDocumentNo(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100 } }}
            />
            <TextField
              id="belge-aciklama"
              label={t("shipmentMovements.files.description")}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <Box>
              <Button variant="outlined" component="label">
                {t("shipmentMovements.files.file")}
                <input
                  hidden
                  type="file"
                  aria-label={t("shipmentMovements.files.file")}
                  accept=".pdf,.png,.jpg,.jpeg,.xlsx,.docx,.txt"
                  onChange={onPick}
                />
              </Button>
              <Typography
                variant="body2"
                color={submitted && !file ? "error" : "text.secondary"}
                sx={{ mt: 0.5 }}
                role={submitted && !file ? "alert" : undefined}
              >
                {file
                  ? file.name
                  : submitted
                    ? t("shipmentMovements.files.required")
                    : t("shipmentMovements.files.noFile")}
              </Typography>
            </Box>
            {upload.isError && <ErrorState error={upload.error} />}
            {types.isError && <ErrorState error={types.error} />}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("shipmentMovements.files.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={upload.isPending}>
            {t("shipmentMovements.files.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function PreviewDialog({ file, onClose }: { file: ShipmentFile; onClose: () => void }) {
  const { t } = useTranslation();
  const [url, setUrl] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let created: string | null = null;
    let active = true;
    apiBlobUrl(`/files/${file.id}/preview`)
      .then((value) => {
        if (active) {
          created = value;
          setUrl(value);
        } else {
          URL.revokeObjectURL(value);
        }
      })
      .catch(() => {
        if (active) setFailed(true);
      });
    return () => {
      active = false;
      if (created) URL.revokeObjectURL(created);
    };
  }, [file.id]);
  const isPdf = file.contentType === "application/pdf";
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md" aria-labelledby="belge-onizleme-baslik">
      <DialogTitle id="belge-onizleme-baslik">
        {t("shipmentMovements.files.previewTitle")} · {file.fileName}
      </DialogTitle>
      <DialogContent>
        {failed && (
          <Typography role="alert">{t("shipmentMovements.files.previewFailed")}</Typography>
        )}
        {!url && !failed && <Typography>{t("common.loading")}</Typography>}
        {url &&
          (isPdf ? (
            <Box
              component="iframe"
              src={url}
              title={file.fileName}
              sx={{ width: "100%", height: "70vh", border: 0 }}
            />
          ) : (
            <Box
              component="img"
              src={url}
              alt={file.fileName}
              sx={{ maxWidth: "100%", display: "block", mx: "auto" }}
            />
          ))}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("shipmentMovements.files.close")}</Button>
      </DialogActions>
    </Dialog>
  );
}

/**
 * Seferin belgeleri (P6-F2, 1.22): tür + belge no + açıklama ile yükleme (firma türleri dahil),
 * görsel/PDF önizleme. Yükleme SHIPMENT_DISPATCH ile; eksik ikonu için `["shipment"]` yenilenir.
 */
export function ShipmentFilesSection({ shipmentId }: { shipmentId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("SHIPMENT_DISPATCH");
  const [uploading, setUploading] = useState(false);
  const [previewing, setPreviewing] = useState<ShipmentFile | null>(null);
  const key = ["shipment", "files", shipmentId];
  const files = useQuery({
    queryKey: key,
    queryFn: () => apiGet<ShipmentFile[]>(`/shipment/shipments/${shipmentId}/files`),
  });
  const refresh = () =>
    Promise.all([
      client.invalidateQueries({ queryKey: ["shipment"] }),
      client.invalidateQueries({ queryKey: ["crm", "files", "SHIPMENT", shipmentId] }),
      client.invalidateQueries({ queryKey: ["reports", "completeness"] }),
    ]);
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/files/${id}`),
    onSuccess: refresh,
  });
  const download = useMutation({
    mutationFn: (file: ShipmentFile) => apiDownload(`/files/${file.id}/content`, file.fileName),
  });
  return (
    <Box>
      <SectionHeader title={t("shipmentMovements.files.title")}>
        {canEdit && (
          <Button variant="outlined" onClick={() => setUploading(true)}>
            {t("shipmentMovements.files.upload")}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      {download.isError && <ErrorState error={download.error} />}
      <QueryState isPending={files.isPending} error={files.error} />
      {files.data && (
        <DataTable
          rows={files.data}
          rowKey={(file) => file.id}
          empty={{
            title: t("shipmentMovements.files.empty"),
            action: canEdit ? (
              <Button variant="outlined" onClick={() => setUploading(true)}>
                {t("shipmentMovements.files.upload")}
              </Button>
            ) : undefined,
          }}
          columns={[
            {
              id: "file",
              header: t("shipmentMovements.files.column.file"),
              render: (f) => `${f.fileName} (${Math.ceil(f.sizeBytes / KILOBYTE)} KB)`,
            },
            {
              id: "type",
              header: t("shipmentMovements.files.column.type"),
              render: (f) => f.documentTypeName ?? t("shipmentMovements.files.untyped"),
            },
            {
              id: "documentNo",
              header: t("shipmentMovements.files.column.documentNo"),
              render: (f) => f.documentNo ?? "",
            },
            {
              id: "description",
              header: t("shipmentMovements.files.column.description"),
              render: (f) => f.description ?? "",
            },
            {
              id: "createdBy",
              header: t("shipmentMovements.files.column.createdBy"),
              render: (f) => f.createdByName ?? f.createdBy,
            },
            {
              id: "createdAt",
              header: t("shipmentMovements.files.column.createdAt"),
              render: (f) => formatDateTime(f.createdAt),
            },
            {
              id: "actions",
              header: t("shipmentMovements.files.column.actions"),
              align: "right",
              render: (f) => (
                <>
                  {f.previewable && (
                    <Button
                      size="small"
                      aria-label={t("shipmentMovements.files.previewFor", { name: f.fileName })}
                      onClick={() => setPreviewing(f)}
                    >
                      {t("shipmentMovements.files.preview")}
                    </Button>
                  )}
                  <Button
                    size="small"
                    aria-label={t("shipmentMovements.files.downloadFor", { name: f.fileName })}
                    onClick={() => download.mutate(f)}
                  >
                    {t("shipmentMovements.files.download")}
                  </Button>
                  {canEdit && (
                    <Button
                      size="small"
                      color="error"
                      aria-label={`${t("common.delete")} ${f.fileName}`}
                      onClick={() => remove.mutate(f.id)}
                    >
                      {t("common.delete")}
                    </Button>
                  )}
                </>
              ),
            },
          ]}
        />
      )}
      {uploading && (
        <UploadDialog
          shipmentId={shipmentId}
          onClose={() => setUploading(false)}
          onSaved={() => {
            setUploading(false);
            void refresh();
            void client.invalidateQueries({ queryKey: key });
          }}
        />
      )}
      {previewing && <PreviewDialog file={previewing} onClose={() => setPreviewing(null)} />}
    </Box>
  );
}
