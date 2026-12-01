import {
  Alert,
  Button,
  Chip,
  FormControlLabel,
  Link,
  Stack,
  Switch,
  Typography,
} from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { ChangeEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiDownload, apiUpload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, SectionHeader } from "../finance/common";
import { FleetImportResult } from "./importTypes";
import { FleetBox } from "./VehiclesPage";

const K = "fleet.bulkImport";
const TEMPLATE_NAME = "filo-ice-aktarma-sablonu.xlsx";

/**
 * Araç, dorse ve sürücü toplu içe aktarma (DA-2 2.6). Şablon indirilir, doldurulan .xlsx önce
 * önizlenir (satır bazlı hatalar); kayıt yalnız hatasız önizlemeden sonra açılır ve sunucuda tek
 * işlemdir (hatalı satır varsa hiçbiri yazılmaz).
 */
export function FleetImportPage() {
  const { t } = useTranslation();
  const inputId = useId();
  const [file, setFile] = useState<File | null>(null);
  const [result, setResult] = useState<FleetImportResult | null>(null);
  const [onlyErrors, setOnlyErrors] = useState(false);
  const [updateExisting, setUpdateExisting] = useState(false);

  const send = (path: string) => {
    const form = new FormData();
    form.append("file", file!);
    const query = updateExisting ? "?updateExisting=true" : "";
    return apiUpload<FleetImportResult>(`/fleet/import${path}${query}`, form);
  };
  const template = useMutation({
    mutationFn: () => apiDownload("/fleet/import/template", TEMPLATE_NAME),
  });
  const preview = useMutation({ mutationFn: () => send("/preview"), onSuccess: setResult });
  const apply = useMutation({ mutationFn: () => send(""), onSuccess: setResult });

  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    setFile(event.target.files?.[0] ?? null);
    event.target.value = "";
    setResult(null);
    preview.reset();
    apply.reset();
  };

  const errorCount = result?.rows.filter((row) => row.status === "ERROR").length ?? 0;
  const warningCount =
    result?.rows.filter((row) => row.status === "READY" && row.warning).length ?? 0;
  const rows = (result?.rows ?? []).filter((row) => !onlyErrors || row.status === "ERROR");
  const canApply = !!file && !!result && result.valid && !result.applied;

  return (
    <Stack spacing={2}>
      <SectionHeader title={t(`${K}.title`)}>
        <Link component={RouterLink} to="/fleet/vehicles">
          {t(`${K}.back`)}
        </Link>
      </SectionHeader>
      <FleetBox>
        <Stack spacing={2}>
          <Typography variant="body2">{t(`${K}.intro`)}</Typography>
          <Typography variant="body2" color="text.secondary">
            {t(`${K}.aliasHint`)}
          </Typography>
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <Button
              variant="outlined"
              loading={template.isPending}
              onClick={() => template.mutate()}
            >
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
              accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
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
                checked={updateExisting}
                onChange={(event) => {
                  setUpdateExisting(event.target.checked);
                  setResult(null);
                  preview.reset();
                  apply.reset();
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
              <Alert severity={result.valid ? "info" : "warning"}>
                {result.valid ? t(`${K}.ready`) : t(`${K}.invalid`, { count: errorCount })}
              </Alert>
            )}
            {result && !result.applied && warningCount > 0 && (
              <Alert severity="warning">{t(`${K}.warnings`, { count: warningCount })}</Alert>
            )}
          </div>
          {result && (
            <Typography variant="body2">
              {result.updated > 0 && t(`${K}.updatedCount`, { count: result.updated }) + " "}
              {t(`${K}.summary`, {
                vehicles: result.vehicles,
                drivers: result.drivers,
                documents: result.documents,
                odometerReadings: result.odometerReadings,
                assignments: result.assignments,
              })}
            </Typography>
          )}
        </Stack>
      </FleetBox>
      {result && (
        <FleetBox tone={result.valid ? "success" : "warning"}>
          <SectionHeader title={t(`${K}.rowsTitle`)}>
            <FormControlLabel
              control={
                <Switch
                  checked={onlyErrors}
                  onChange={(event) => setOnlyErrors(event.target.checked)}
                />
              }
              label={t(`${K}.onlyErrors`)}
            />
          </SectionHeader>
          <DataTable
            rows={rows}
            rowKey={(row) => `${row.sheet}-${row.line}`}
            columns={[
              {
                id: "sheet",
                header: t(`${K}.column.sheet`),
                render: (row) => t(`${K}.sheet.${row.sheet}`),
              },
              { id: "line", header: t(`${K}.column.line`), align: "right", render: (r) => r.line },
              {
                id: "action",
                header: t(`${K}.column.action`),
                render: (row) => t(`${K}.action.${row.action ?? "CREATE"}`),
              },
              { id: "key", header: t(`${K}.column.key`), render: (row) => row.key ?? "" },
              { id: "name", header: t(`${K}.column.name`), render: (row) => row.name ?? "" },
              {
                id: "status",
                header: t(`${K}.column.status`),
                render: (row) => (
                  <Chip
                    size="small"
                    color={row.status === "ERROR" ? "error" : row.warning ? "warning" : "success"}
                    label={
                      row.status === "READY" && row.warning
                        ? t(`${K}.status.WARNING`)
                        : t(`${K}.status.${row.status}`)
                    }
                  />
                ),
              },
              {
                id: "error",
                header: t(`${K}.column.error`),
                render: (row) => row.error ?? row.warning ?? "",
              },
            ]}
          />
        </FleetBox>
      )}
    </Stack>
  );
}
