import { Button, Stack } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiDownload } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";

export type LedgerExportFormat = "XLSX" | "PDF";

/**
 * Sunucu tarafı Excel/PDF dışa aktarımı (P11-F2): ekrandaki süzgeçle aynı parametreler sunucuya
 * gider, dosya tüm satırları verir (sayfalama yok). `path` yalnız yol, sorgu `params`ten kurulur.
 */
export function LedgerExportButtons({
  path,
  params,
  fileBase,
  labelPrefix,
}: {
  path: string;
  params: Record<string, string | undefined>;
  fileBase: string;
  /** Çeviri ön eki; `<ön ek>.exportExcel` ve `<ön ek>.exportPdf` anahtarları beklenir. */
  labelPrefix: string;
}) {
  const { t } = useTranslation();
  const download = useMutation({
    mutationFn: (format: LedgerExportFormat) => {
      const query = new URLSearchParams();
      Object.entries({ ...params, format }).forEach(([key, value]) => {
        if (value) query.set(key, value);
      });
      return apiDownload(`${path}?${query.toString()}`, `${fileBase}.${format.toLowerCase()}`);
    },
  });
  return (
    <Stack spacing={1}>
      <Stack direction="row" spacing={1}>
        <Button
          size="small"
          variant="outlined"
          disabled={download.isPending}
          onClick={() => download.mutate("XLSX")}
        >
          {t(`${labelPrefix}.exportExcel`)}
        </Button>
        <Button
          size="small"
          variant="outlined"
          disabled={download.isPending}
          onClick={() => download.mutate("PDF")}
        >
          {t(`${labelPrefix}.exportPdf`)}
        </Button>
      </Stack>
      {download.isError && <ErrorState error={download.error} />}
    </Stack>
  );
}
