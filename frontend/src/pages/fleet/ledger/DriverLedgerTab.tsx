import { Box, Link, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ExportButtons } from "../../../components/ExportButtons";
import {
  DataTable,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  useCan,
  usePaging,
} from "../../finance/common";

/** `LedgerEntryResponse.type` değerleri (sunucu LedgerEntryType). */
export const LEDGER_ENTRY_TYPES = [
  "TRIP",
  "FUEL",
  "MAINTENANCE",
  "REPAIR",
  "SPARE_PART",
  "TIRE",
  "TOLL",
  "FINE",
  "WASH",
  "PARKING",
  "INSPECTION",
  "CONSUMABLE",
  "ADBLUE",
  "EQUIPMENT",
  "OTHER",
  "TRIP_COST",
  "DRIVER_EXPENSE",
  "COST_SHARE",
  "DRIVER_ADVANCE",
  "PER_DIEM",
  "BONUS",
  "INCIDENT",
  "SERVICE_RECORD",
  "TYRE_MOUNT",
  "BREAKDOWN",
  "ASSET_ASSIGNMENT",
  "ASSET_LOSS",
  "GARNISHMENT",
  "DRIVER_DEDUCTION",
] as const;

/** `type` süzgecinin tüm gider türlerini kapsayan değeri. */
export const EXPENSE_FILTER = "EXPENSE";

/** `LedgerEntryResponse`. Mali alan (`amountTl`) FINANCIAL_VIEW yoksa sunucuda boştur. */
export interface LedgerEntry {
  id: string;
  date: string;
  type: (typeof LEDGER_ENTRY_TYPES)[number];
  description: string | null;
  reference: string | null;
  plate: string | null;
  vehicleId: string | null;
  driverId: string | null;
  driverName: string | null;
  shipmentId: string | null;
  km: number | null;
  liters: number | null;
  amountTl: number | null;
  expense: boolean;
  status: string | null;
}

/** `DriverLedgerSummaryResponse`. */
export interface DriverLedgerSummary {
  driverId: string;
  driverName: string;
  from: string;
  to: string;
  tripCount: number;
  totalKm: number | null;
  averageKmPerTrip: number | null;
  litersPer100Km: number | null;
  expenseTl: number | null;
  expensePerTripTl: number | null;
}

/** `DriverLedgerResponse`: başlık özeti + sayfalı satırlar. */
export interface DriverLedger {
  summary: DriverLedgerSummary;
  content: LedgerEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

const L = "vehicleLedger.driver";

export function driverLedgerPath(
  driverId: string,
  filters: { type?: string; from?: string; to?: string; page?: number; size?: number },
) {
  const params = new URLSearchParams();
  if (filters.type) params.set("type", filters.type);
  if (filters.from) params.set("from", filters.from);
  if (filters.to) params.set("to", filters.to);
  params.set("page", String(filters.page ?? 0));
  params.set("size", String(filters.size ?? 10));
  return `/fleet/drivers/${driverId}/ledger?${params.toString()}`;
}

/** Sürücü başına özet (liste sütunları aynı uçtan, tek satırlık sayfayla beslenir). */
export function useDriverLedgerSummary(driverId: string) {
  return useQuery({
    queryKey: ["fleet", "drivers", "ledger-summary", driverId],
    queryFn: () => apiGet<DriverLedger>(driverLedgerPath(driverId, { size: 1 })),
    select: (ledger) => ledger.summary,
    staleTime: 60_000,
  });
}

function money(value: number | null | undefined) {
  return value == null ? "—" : `${formatAmount(value)} TL`;
}

function plain(value: number | null | undefined) {
  return value == null ? "—" : formatAmount(value);
}

function Stat({ label, children }: { label: string; children: ReactNode }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography component="dd" variant="subtitle1" sx={{ m: 0 }}>
        {children}
      </Typography>
    </Box>
  );
}

/**
 * Sürücü "Döküm" sekmesi (P7-F3): sefer, masraf, avans, harcırah ve prim tek tabloda. Başlıkta dönem
 * özeti (sefer, km, tüketim, masraf); tür ve tarih süzgeci sunucuya gider. Mali alanlar
 * FINANCIAL_VIEW yoksa sunucuda boştur; ilgili sütun ve özet kutuları da gizlenir.
 */
export function DriverLedgerTab({
  driverId,
  initialType = "",
}: {
  driverId: string;
  /** Özet kartından gelen tür süzgeci (P8-F4); boşsa tümü. */
  initialType?: string;
}) {
  const { t } = useTranslation();
  const canFinancial = useCan("FINANCIAL_VIEW");
  const paging = usePaging(10);
  const [type, setType] = useState(initialType);
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const ledger = useQuery({
    queryKey: ["fleet", "drivers", "ledger", driverId, type, from, to, paging.page, paging.size],
    queryFn: () =>
      apiGet<DriverLedger>(
        driverLedgerPath(driverId, { type, from, to, page: paging.page, size: paging.size }),
      ),
    placeholderData: keepPreviousData,
  });
  const summary = ledger.data?.summary;
  const narrowed = !!type || !!from || !!to;
  const firstPage =
    <T,>(set: (value: T) => void) =>
    (value: T) => {
      set(value);
      paging.setPage(0);
    };
  return (
    <Stack spacing={2}>
      <SectionHeader title={t(`${L}.title`)}>
        <TextField
          select
          size="small"
          id={`surucu-dokum-tur-${driverId}`}
          label={t(`${L}.typeFilter`)}
          value={type}
          onChange={(event) => firstPage(setType)(event.target.value)}
          sx={{ minWidth: 170 }}
          slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
        >
          <MenuItem value="">{t(`${L}.allTypes`)}</MenuItem>
          <MenuItem value={EXPENSE_FILTER}>{t(`${L}.type.EXPENSE`)}</MenuItem>
          {LEDGER_ENTRY_TYPES.map((value) => (
            <MenuItem key={value} value={value}>
              {t(`${L}.type.${value}`)}
            </MenuItem>
          ))}
        </TextField>
        <DateField
          label={t("finance.field.from")}
          value={from}
          onChange={firstPage(setFrom)}
          size="small"
        />
        <DateField
          label={t("finance.field.to")}
          value={to}
          onChange={firstPage(setTo)}
          size="small"
        />
        <ExportButtons
          path="/reports/fleet/export"
          params={{
            report: "DRIVER_LEDGER",
            driverId,
            type: type || undefined,
            from: from || undefined,
            to: to || undefined,
          }}
          fileBase="surucu-dokumu"
        />
      </SectionHeader>
      <QueryState isPending={ledger.isPending} error={ledger.error} />
      {summary && (
        <Paper variant="outlined" sx={{ p: 2 }}>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
            {t(`${L}.period`, { from: formatDate(summary.from), to: formatDate(summary.to) })}
          </Typography>
          <Box
            component="dl"
            aria-label={t(`${L}.summary`)}
            sx={{
              m: 0,
              display: "grid",
              gap: 1.5,
              gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(3, 1fr)" },
            }}
          >
            <Stat label={t(`${L}.tripCount`)}>{summary.tripCount}</Stat>
            <Stat label={t(`${L}.totalKm`)}>{plain(summary.totalKm)}</Stat>
            <Stat label={t(`${L}.averageKmPerTrip`)}>{plain(summary.averageKmPerTrip)}</Stat>
            <Stat label={t(`${L}.litersPer100Km`)}>{plain(summary.litersPer100Km)}</Stat>
            {canFinancial && <Stat label={t(`${L}.expense`)}>{money(summary.expenseTl)}</Stat>}
            {canFinancial && (
              <Stat label={t(`${L}.expensePerTrip`)}>{money(summary.expensePerTripTl)}</Stat>
            )}
          </Box>
        </Paper>
      )}
      {ledger.data && (
        <DataTable
          rows={ledger.data.content}
          rowKey={(row) => `${row.type}-${row.id}`}
          empty={
            narrowed
              ? { title: t(`${L}.emptyFiltered`), description: t(`${L}.emptyFilteredHelp`) }
              : { title: t(`${L}.empty`), description: t(`${L}.emptyHelp`) }
          }
          columns={[
            { id: "date", header: t(`${L}.col.date`), render: (r) => formatDate(r.date) },
            { id: "type", header: t(`${L}.col.type`), render: (r) => t(`${L}.type.${r.type}`) },
            {
              id: "description",
              header: t(`${L}.col.description`),
              render: (r) =>
                r.shipmentId ? (
                  <Link component={RouterLink} to={`/operations?sefer=${r.shipmentId}`}>
                    {r.description || r.reference || "—"}
                  </Link>
                ) : (
                  r.description || r.reference || "—"
                ),
            },
            { id: "plate", header: t("fleet.card.vehicle"), render: (r) => r.plate || "—" },
            { id: "km", header: t(`${L}.col.km`), align: "right", render: (r) => plain(r.km) },
            {
              id: "liters",
              header: t(`${L}.col.liters`),
              align: "right",
              render: (r) => plain(r.liters),
            },
            ...(canFinancial
              ? [
                  {
                    id: "amount",
                    header: t(`${L}.col.amount`),
                    align: "right" as const,
                    render: (r: LedgerEntry) => money(r.amountTl),
                  },
                ]
              : []),
            { id: "status", header: t(`${L}.col.status`), render: (r) => r.status || "—" },
          ]}
          pagination={{
            count: ledger.data.totalElements,
            page: paging.page,
            size: paging.size,
            onPage: paging.setPage,
            onSize: (size) => {
              paging.setSize(size);
              paging.setPage(0);
            },
          }}
        />
      )}
    </Stack>
  );
}
