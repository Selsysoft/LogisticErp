import { Alert, Button, Chip, FormControlLabel, Stack, Switch, Typography } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { ChangeEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiUpload } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { DataTable, useCan } from "../../finance/common";

export type CrmImportKind = "customers" | "tariffs";
export type CrmImportRow = {
  line: number;
  key?: string | null;
  name?: string | null;
  action: "CREATE" | "UPDATE" | "SKIPPED" | "ERROR";
  message?: string | null;
};
export type CrmImportResult = {
  type: string;
  applied: boolean;
  updateExisting: boolean;
  created: number;
  updated: number;
  skipped: number;
  errors: number;
  rows: CrmImportRow[];
};

const K = "crmImport";
const COLORS = { CREATE: "success", UPDATE: "info", SKIPPED: "default", ERROR: "error" } as const;

/** Tek içe aktarma türü için şablon, önizleme ve yükleme akışı (P5-F6). */
export function CrmImportPanel({ kind }: { kind: CrmImportKind }) {
  const { t } = useTranslation();
  const inputId = useId();
  const canEdit = useCan("CRM_EDIT");
  const [file, setFile] = useState<File | null>(null);
  const [update, setUpdate] = useState(false);
  const [result, setResult] = useState<CrmImportResult | null>(null);

  const send = (step: "preview" | "commit") => {
    const form = new FormData();
    form.append("file", file!);
    return apiUpload<CrmImportResult>(`/crm/import/${kind}/${step}?updateExisting=${update}`, form);
  };
  const template = useMutation({
    mutationFn: () => apiDownload(`/crm/import/${kind}/template`, `${kind}-sablon.csv`),
  });
  const preview = useMutation({ mutationFn: () => send("preview"), onSuccess: setResult });
  const apply = useMutation({ mutationFn: () => send("commit"), onSuccess: setResult });

  const reset = () => {
    setResult(null);
    preview.reset();
    apply.reset();
  };
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    setFile(event.target.files?.[0] ?? null);
    event.target.value = "";
    reset();
  };

  if (!canEdit) return <Alert severity="info">{t(`${K}.noPermission`)}</Alert>;
  const canApply = !!file && !!result && result.errors === 0 && !result.applied;

  return (
    <Stack spacing={2} sx={{ p: 2 }}>
      <Typography variant="body2">{t(`${K}.intro.${kind}`)}</Typography>
      <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
        <Button variant="outlined" loading={template.isPending} onClick={() => template.mutate()}>
          {t(`${K}.template`)}
        </Button>
        <Button variant="outlined" component="label" htmlFor={inputId}>
          {t(`${K}.pick`)}
        </Button>
        <input
          id={inputId}
          hidden
          type="file"
          aria-label={t(`${K}.pick`)}
          accept=".csv,text/csv"
          onChange={onPick}
        />
        <Button
          variant="outlined"
          disabled={!file}
          loading={preview.isPending}
          onClick={() => preview.mutate()}
        >
          {t(`${K}.preview`)}
        </Button>
        <Button
          variant="contained"
          disabled={!canApply}
          loading={apply.isPending}
          onClick={() => apply.mutate()}
        >
          {t(`${K}.apply`)}
        </Button>
      </Stack>
      <FormControlLabel
        control={
          <Switch
            checked={update}
            onChange={(event) => {
              setUpdate(event.target.checked);
              reset();
            }}
          />
        }
        label={t(`${K}.updateExisting`)}
      />
      <Typography variant="body2" color="text.secondary">
        {file ? t(`${K}.fileLabel`, { name: file.name }) : t(`${K}.noFile`)}
      </Typography>
      {template.isError && <ErrorState error={template.error} />}
      {preview.isError && <ErrorState error={preview.error} />}
      {apply.isError && <ErrorState error={apply.error} />}
      <div role="status">
        {result?.applied && <Alert severity="success">{t(`${K}.applied`)}</Alert>}
        {result && !result.applied && (
          <Alert severity={result.errors === 0 ? "info" : "warning"}>
            {result.errors === 0 ? t(`${K}.ready`) : t(`${K}.invalid`, { count: result.errors })}
          </Alert>
        )}
      </div>
      {result && (
        <Typography variant="body2">
          {t(`${K}.summary`, {
            created: result.created,
            updated: result.updated,
            skipped: result.skipped,
            errors: result.errors,
          })}
        </Typography>
      )}
      {result && (
        <DataTable
          rows={result.rows}
          rowKey={(row) => `${row.line}`}
          empty={{ title: t(`${K}.noRows`) }}
          columns={[
            { id: "line", header: t(`${K}.column.line`), align: "right", render: (r) => r.line },
            { id: "key", header: t(`${K}.column.key`), render: (row) => row.key ?? "" },
            { id: "name", header: t(`${K}.column.name`), render: (row) => row.name ?? "" },
            {
              id: "action",
              header: t(`${K}.column.action`),
              render: (row) => (
                <Chip
                  size="small"
                  color={COLORS[row.action]}
                  label={t(`${K}.action.${row.action}`)}
                />
              ),
            },
            { id: "message", header: t(`${K}.column.message`), render: (row) => row.message ?? "" },
          ]}
        />
      )}
    </Stack>
  );
}
