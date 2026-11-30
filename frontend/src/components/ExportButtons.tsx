import { Button, Stack } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiDownload } from "../api/client";
import { ErrorState } from "./ErrorState";

export type ExportFormat = "XLSX" | "PDF";

/** Sorgu parametreleri: adres süzgeci (çoklu değer) ya da tek değerli kayıt. */
export type ExportParams = URLSearchParams | Record<string, string | undefined>;

/** `params` kopyalanır, boş değerler atlanır, `format` eklenir. */
export function exportQuery(params: ExportParams, format: ExportFormat): string {
  const query = new URLSearchParams();
  const entries =
    params instanceof URLSearchParams ? [...params.entries()] : Object.entries(params);
  for (const [key, value] of entries) {
    if (value && value.trim() !== "") query.append(key, value);
  }
  query.set("format", format);
  return query.toString();
}

/**
 * Sunucu tarafı Excel/PDF dışa aktarımı (DA-12 D-27): ekrandaki süzgeçle aynı parametreler
 * sunucuya gider, dosya tüm satırları verir (sayfalama yok). Mali sütunları sunucu yetkiye göre
 * atar; düğme her kullanıcıda görünür. `path` yalnız yol, sorgu `params`ten kurulur.
 *
 * Süzgeci istemcide çalışan listelerde ekran süzülmüşse `rowIds` (ekrandaki satırların kimlikleri)
 * verilir: istek POST olur, dosya yalnız bu satırları içerir (sunucu kapsamı yine uygular).
 */
export function ExportButtons({
  path,
  params,
  fileBase,
  labelPrefix = "common",
  rowIds,
}: {
  path: string;
  params: ExportParams;
  fileBase: string;
  /** Çeviri ön eki; `<ön ek>.exportExcel` ve `<ön ek>.exportPdf` anahtarları beklenir. */
  labelPrefix?: string;
  /** Ekranda süzülmüş satırların kimlikleri; yoksa `params` süzgeciyle tüm satırlar. */
  rowIds?: readonly string[];
}) {
  const { t } = useTranslation();
  const download = useMutation({
    mutationFn: (format: ExportFormat) =>
      apiDownload(
        `${path}?${exportQuery(params, format)}`,
        `${fileBase}.${format.toLowerCase()}`,
        rowIds === undefined ? undefined : { ids: rowIds },
      ),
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
