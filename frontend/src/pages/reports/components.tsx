import { Box, Button, Card, MenuItem, Stack, TextField, Typography } from "@mui/material";
import { useMutation } from "@tanstack/react-query";
import { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { useActiveCompanyId } from "../../auth/companyStore";
import { branchLabel } from "../finance/branchOptions";
import { shiftDays, today, useBranches, useMultiCompany } from "../finance/common";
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

export type PeriodPreset = "thisMonth" | "lastMonth" | "last30" | "thisYear";
const PRESETS: PeriodPreset[] = ["thisMonth", "lastMonth", "last30", "thisYear"];

/** Hazır dönemin başlangıç/bitişi (ISO; bitiş dahil). Ay sonu UTC ile hesaplanır (saat dilimi kaymaz). */
export function presetRange(preset: PeriodPreset, todayIso: string = today()) {
  const [year, month] = todayIso.split("-").map(Number);
  const iso = (date: Date) => date.toISOString().slice(0, 10);
  switch (preset) {
    case "thisMonth":
      return { from: `${todayIso.slice(0, 7)}-01`, to: todayIso };
    case "lastMonth":
      return {
        from: iso(new Date(Date.UTC(year, month - 2, 1))),
        to: iso(new Date(Date.UTC(year, month - 1, 0))),
      };
    case "last30":
      return { from: shiftDays(todayIso, -29), to: todayIso };
    case "thisYear":
      return { from: `${year}-01-01`, to: todayIso };
  }
}

/** Rapor sayfalarının varsayılan dönemi (P4b-F5): ay başından bugüne. */
export function defaultPeriod(todayIso: string = today()) {
  return presetRange("thisMonth", todayIso);
}

/** Seçili aralık hangi hazır döneme denk geliyor (yoksa ""). */
export function matchPreset(from: string, to: string, todayIso: string = today()) {
  return (
    PRESETS.find((preset) => {
      const range = presetRange(preset, todayIso);
      return range.from === from && range.to === to;
    }) ?? ""
  );
}

export function PeriodFilter({
  from,
  to,
  branchId,
  onFrom,
  onTo,
  onBranch,
}: {
  from: string;
  to: string;
  branchId?: string;
  onFrom: (value: string) => void;
  onTo: (value: string) => void;
  onBranch?: (value: string) => void;
}) {
  const { t } = useTranslation();
  const branches = useBranches();
  const companyId = useActiveCompanyId();
  const multiCompany = useMultiCompany();
  // Rapor süzgeci: aktif şirketin iş yerleri, pasifler dahil (geçmiş kayıtları vardır).
  const visible = (branches.data ?? []).filter(
    (branch) => !companyId || branch.companyId === companyId,
  );
  const preset = matchPreset(from, to);
  return (
    <>
      {/* P4b-F5: hazır dönemler; seçim iki tarih alanını birlikte doldurur. */}
      <TextField
        size="small"
        select
        label={t("reports.period.preset")}
        value={preset}
        onChange={(event) => {
          const range = presetRange(event.target.value as PeriodPreset);
          onFrom(range.from);
          onTo(range.to);
        }}
        sx={{ minWidth: 150 }}
        slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
      >
        <MenuItem value="" disabled>
          {t("reports.period.custom")}
        </MenuItem>
        {PRESETS.map((value) => (
          <MenuItem key={value} value={value}>
            {t(`reports.period.${value}`)}
          </MenuItem>
        ))}
      </TextField>
      {/* P4b-F0: GG.AA.YYYY (tarayıcı dilinden bağımsız), değer ISO. */}
      <DateField size="small" label={t("finance.field.from")} value={from} onChange={onFrom} />
      <DateField size="small" label={t("finance.field.to")} value={to} onChange={onTo} />
      {onBranch && (
        <TextField
          size="small"
          select
          label={t("reports.field.branch")}
          value={branchId ?? ""}
          onChange={(event) => onBranch(event.target.value)}
          sx={{ minWidth: 160 }}
          slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
        >
          <MenuItem value="">{t("reports.field.allBranches")}</MenuItem>
          {visible.map((branch) => (
            <MenuItem key={branch.id} value={branch.id}>
              {branchLabel(branch, multiCompany)}
            </MenuItem>
          ))}
        </TextField>
      )}
    </>
  );
}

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
