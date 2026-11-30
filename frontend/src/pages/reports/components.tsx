import { Box, Button, Card, Stack, Typography } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { reportQuery } from "./common";

export function StatTile({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Card variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
      <Typography variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography variant="h6" component="p" sx={{ fontWeight: 700, overflowWrap: "anywhere" }}>
        {value}
      </Typography>
      {hint && (
        <Typography variant="caption" color="text.secondary">
          {hint}
        </Typography>
      )}
    </Card>
  );
}

export function StatGrid({ children }: { children: ReactNode }) {
  return (
    <Box
      sx={{
        display: "grid",
        gap: 2,
        gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", lg: "repeat(4, 1fr)" },
      }}
    >
      {children}
    </Box>
  );
}

// P11-F1: dönem yardımcıları ve süzgeç çubuğu ortak bileşene taşındı (FE/components/filters).
export type { PeriodPreset } from "../../components/filters/reportPeriod";
export { defaultPeriod, matchPreset, presetRange } from "../../components/filters/reportPeriod";

export function ExportButtons({
  report,
  params,
  companyId,
}: {
  report: string;
  params?: Record<string, string | undefined>;
  /** 12.8 (§5.11): POSITION/FORECAST dışa aktarımının şirketi; null/yok = konsolide (parametre yok). */
  companyId?: string | null;
}) {
  const { t } = useTranslation();
  const download = useMutation({
    mutationFn: (format: "XLSX" | "PDF") =>
      apiDownload(
        `/reports/export${reportQuery({ report, format, ...params, companyId })}`,
        `rapor.${format.toLowerCase()}`,
      ),
  });
  return (
    <Stack spacing={1}>
      <Stack direction="row" spacing={1}>
        <Button
          variant="outlined"
          disabled={download.isPending}
          onClick={() => download.mutate("XLSX")}
        >
          {t("reports.action.excel")}
        </Button>
        <Button
          variant="outlined"
          disabled={download.isPending}
          onClick={() => download.mutate("PDF")}
        >
          {t("reports.action.pdf")}
        </Button>
      </Stack>
      {download.isError && <ErrorState error={download.error} />}
    </Stack>
  );
}
