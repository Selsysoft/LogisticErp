import {
  Box,
  Chip,
  MenuItem,
  Paper,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import {
  Column,
  DataTable,
  formatAmount,
  formatDate,
  QueryState,
  useCan,
} from "../../finance/common";
import { ExportButtons } from "../../../components/ExportButtons";
import type {
  FuelAllocation,
  FuelTrip,
  VehicleDriverBreakdown,
  VehicleLedger,
  VehicleLedgerEntry,
} from "./vehicleLedgerTypes";
import { LABEL_SX, VALUE_SX } from "../../../theme";

const P = "vehicleLedger.vehicle";
const TYPES = [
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
] as const;
const PAGE_SIZE = 20;

type View = "ledger" | "expenses";

const num = (value: number | null | undefined) =>
  value === null || value === undefined ? "" : formatAmount(value);

function rangeQuery(from: string, to: string) {
  const params = new URLSearchParams();
  if (from) params.set("from", from);
  if (to) params.set("to", to);
  return params;
}

function SummaryCell({ label, value }: { label: string; value: string }) {
  return (
    <Paper
      variant="outlined"
      sx={{ p: 1.5, minWidth: 130, flex: "1 1 130px", borderTop: 3, borderTopColor: "divider" }}
    >
      <Typography component="p" sx={LABEL_SX}>
        {label}
      </Typography>
      <Typography variant="h6" component="p" sx={VALUE_SX}>
        {value || "—"}
      </Typography>
    </Paper>
  );
}

/**
 * Araç çekmecesi "Döküm" sekmesi (P7-F2, 7.1/7.2/7.4/7.5/1.40): başlık özeti, tür ve tarih süzgeci,
 * Döküm/Giderler görünümü (masraf payları dahil), sefer başına tüketim ve araç × sürücü kırılımı.
 * Mali sütunlar ve özet kutuları `FINANCIAL_VIEW` yoksa çizilmez (sunucu da null döner).
 */
export function VehicleLedgerTab({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const canFinancial = useCan("FINANCIAL_VIEW");
  const [view, setView] = useState<View>("ledger");
  const [type, setType] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [page, setPage] = useState(0);

  const effectiveType = view === "expenses" ? "EXPENSE" : type;
  const ledgerParams = rangeQuery(from, to);
  if (effectiveType) ledgerParams.set("type", effectiveType);
  ledgerParams.set("page", String(page));
  ledgerParams.set("size", String(PAGE_SIZE));
  const ledger = useQuery({
    queryKey: ["fleet", "vehicle-ledger", vehicleId, effectiveType, from, to, page],
    queryFn: () =>
      apiGet<VehicleLedger>(`/fleet/vehicles/${vehicleId}/ledger?${ledgerParams.toString()}`),
    placeholderData: keepPreviousData,
  });
  const rangeString = rangeQuery(from, to).toString();
  const rangeSuffix = rangeString ? `?${rangeString}` : "";
  const breakdown = useQuery({
    queryKey: ["fleet", "vehicle-breakdown", vehicleId, from, to],
    queryFn: () =>
      apiGet<VehicleDriverBreakdown[]>(
        `/fleet/vehicles/${vehicleId}/driver-breakdown${rangeSuffix}`,
      ),
  });
  const fuel = useQuery({
    queryKey: ["fleet", "vehicle-fuel-allocation", vehicleId, from, to],
    queryFn: () =>
      apiGet<FuelAllocation>(`/fleet/vehicles/${vehicleId}/fuel-allocation${rangeSuffix}`),
  });

  const summary = ledger.data?.summary;
  const typeLabel = (key: string) => (TYPES.some((x) => x === key) ? t(`${P}.types.${key}`) : key);

  const entryColumns: Column<VehicleLedgerEntry>[] = [
    { id: "date", header: t(`${P}.col.date`), render: (r) => formatDate(r.date) },
    {
      id: "type",
      header: t(`${P}.col.type`),
      render: (r) => <Chip size="small" label={typeLabel(r.type)} />,
    },
    { id: "description", header: t(`${P}.col.description`), render: (r) => r.description ?? "" },
    { id: "driver", header: t(`${P}.col.driver`), render: (r) => r.driverName ?? "" },
    { id: "km", header: t(`${P}.col.km`), align: "right", render: (r) => num(r.km) },
    { id: "liters", header: t(`${P}.col.liters`), align: "right", render: (r) => num(r.liters) },
    ...(canFinancial
      ? [
          {
            id: "amount",
            header: t(`${P}.col.amount`),
            align: "right" as const,
            render: (r: VehicleLedgerEntry) => num(r.amountTl),
          },
        ]
      : []),
    { id: "status", header: t(`${P}.col.status`), render: (r) => r.status ?? "" },
  ];

  const tripColumns: Column<FuelTrip>[] = [
    { id: "shipment", header: t(`${P}.trips.shipment`), render: (r) => r.shipmentNumber ?? "" },
    { id: "driver", header: t(`${P}.trips.driver`), render: (r) => r.driverName ?? "" },
    { id: "km", header: t(`${P}.trips.km`), align: "right", render: (r) => num(r.km) },
    { id: "liters", header: t(`${P}.trips.liters`), align: "right", render: (r) => num(r.liters) },
    {
      id: "average",
      header: t(`${P}.trips.average`),
      align: "right",
      render: (r) => num(r.litersPer100Km),
    },
    {
      id: "driverAverage",
      header: t(`${P}.trips.driverAverage`),
      align: "right",
      render: (r) => num(r.driverLitersPer100Km),
    },
    ...(canFinancial
      ? [
          {
            id: "amount",
            header: t(`${P}.trips.amount`),
            align: "right" as const,
            render: (r: FuelTrip) => num(r.amountTl),
          },
          {
            id: "tlPerKm",
            header: t(`${P}.trips.tlPerKm`),
            align: "right" as const,
            render: (r: FuelTrip) => num(r.tlPerKm),
          },
        ]
      : []),
  ];

  const breakdownColumns: Column<VehicleDriverBreakdown>[] = [
    { id: "driver", header: t(`${P}.col.driver`), render: (r) => r.driverName ?? "" },
    {
      id: "trips",
      header: t(`${P}.breakdown.trips`),
      align: "right",
      render: (r) => String(r.tripCount),
    },
    { id: "km", header: t(`${P}.col.km`), align: "right", render: (r) => num(r.km) },
    { id: "liters", header: t(`${P}.col.liters`), align: "right", render: (r) => num(r.liters) },
    {
      id: "average",
      header: t(`${P}.summary.litersPer100Km`),
      align: "right",
      render: (r) => num(r.litersPer100Km),
    },
    ...(canFinancial
      ? [
          {
            id: "fuel",
            header: t(`${P}.breakdown.fuel`),
            align: "right" as const,
            render: (r: VehicleDriverBreakdown) => num(r.fuelAmountTl),
          },
          {
            id: "expense",
            header: t(`${P}.breakdown.expense`),
            align: "right" as const,
            render: (r: VehicleDriverBreakdown) => num(r.driverExpenseTl),
          },
        ]
      : []),
  ];

  const reset = (apply: () => void) => {
    apply();
    setPage(0);
  };
  const filtered = !!(type || from || to) || view === "expenses";

  return (
    <Box>
      <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", mb: 2 }}>
        <SummaryCell
          label={t(`${P}.summary.trips`)}
          value={summary ? String(summary.tripCount) : ""}
        />
        <SummaryCell label={t(`${P}.summary.km`)} value={num(summary?.totalKm)} />
        <SummaryCell label={t(`${P}.summary.liters`)} value={num(summary?.totalLiters)} />
        <SummaryCell
          label={t(`${P}.summary.litersPer100Km`)}
          value={num(summary?.litersPer100Km)}
        />
        {canFinancial && (
          <>
            <SummaryCell label={t(`${P}.summary.costPerKm`)} value={num(summary?.costPerKm)} />
            <SummaryCell label={t(`${P}.summary.fuelTlPerKm`)} value={num(summary?.fuelTlPerKm)} />
            <SummaryCell label={t(`${P}.summary.revenue`)} value={num(summary?.revenueTl)} />
            <SummaryCell label={t(`${P}.summary.expense`)} value={num(summary?.expenseTl)} />
            <SummaryCell label={t(`${P}.summary.netProfit`)} value={num(summary?.netProfitTl)} />
          </>
        )}
      </Stack>

      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ flexWrap: "wrap", alignItems: "center", mb: 2 }}
      >
        <ToggleButtonGroup
          exclusive
          size="small"
          value={view}
          aria-label={t(`${P}.view`)}
          onChange={(_, next: View | null) => next && reset(() => setView(next))}
        >
          <ToggleButton value="ledger">{t(`${P}.viewLedger`)}</ToggleButton>
          <ToggleButton value="expenses">{t(`${P}.viewExpenses`)}</ToggleButton>
        </ToggleButtonGroup>
        {view === "ledger" && (
          <TextField
            select
            size="small"
            id="arac-dokum-tur"
            label={t(`${P}.type`)}
            value={type}
            onChange={(event) => reset(() => setType(event.target.value))}
            sx={{ minWidth: 170 }}
            slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
          >
            <MenuItem value="">{t(`${P}.allTypes`)}</MenuItem>
            {TYPES.map((key) => (
              <MenuItem key={key} value={key}>
                {t(`${P}.types.${key}`)}
              </MenuItem>
            ))}
          </TextField>
        )}
        <DateField
          id="arac-dokum-baslangic"
          label={t(`${P}.from`)}
          size="small"
          value={from}
          max={to || undefined}
          onChange={(iso) => reset(() => setFrom(iso))}
        />
        <DateField
          id="arac-dokum-bitis"
          label={t(`${P}.to`)}
          size="small"
          value={to}
          min={from || undefined}
          onChange={(iso) => reset(() => setTo(iso))}
        />
        <ExportButtons
          path="/reports/fleet/export"
          params={{
            report: "VEHICLE_LEDGER",
            vehicleId,
            type: effectiveType || undefined,
            from: from || undefined,
            to: to || undefined,
          }}
          fileBase="arac-dokumu"
          labelPrefix={P}
        />
      </Stack>

      <QueryState isPending={ledger.isPending} error={ledger.error} />
      {ledger.data && (
        <Box role="region" aria-label={t(`${P}.tableLabel`)}>
          <DataTable
            rows={ledger.data.content}
            rowKey={(row) => `${row.type}-${row.id}`}
            columns={entryColumns}
            empty={{ title: t(filtered ? `${P}.emptyFiltered` : "vehicleLedger.empty") }}
            pagination={{
              count: ledger.data.totalElements,
              page,
              size: PAGE_SIZE,
              onPage: setPage,
              onSize: () => undefined,
            }}
          />
        </Box>
      )}

      <Typography variant="h6" component="h3" sx={{ mt: 3, mb: 1 }}>
        {t(`${P}.trips.title`)}
      </Typography>
      <QueryState isPending={fuel.isPending} error={fuel.error} />
      {fuel.data && (
        <Box role="region" aria-label={t(`${P}.trips.tableLabel`)}>
          <DataTable
            rows={fuel.data.trips}
            rowKey={(row) => row.legId}
            columns={tripColumns}
            empty={{ title: t(`${P}.trips.empty`) }}
          />
        </Box>
      )}

      <Typography variant="h6" component="h3" sx={{ mt: 3, mb: 1 }}>
        {t(`${P}.breakdown.title`)}
      </Typography>
      <QueryState isPending={breakdown.isPending} error={breakdown.error} />
      {breakdown.data && (
        <Box role="region" aria-label={t(`${P}.breakdown.tableLabel`)}>
          <DataTable
            rows={breakdown.data}
            rowKey={(row) => row.driverId ?? "none"}
            columns={breakdownColumns}
            empty={{ title: t(`${P}.breakdown.empty`) }}
          />
        </Box>
      )}
    </Box>
  );
}
