import {
  Alert,
  Box,
  Button,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { SectionBox } from "../../components/SectionBox";
import { formatAmount, formatMoney, QueryState, useCan } from "../finance/common";
import { ExpenseDialog } from "../fleet/ExpenseDialog";
import { TOURS_PATH, useTourSheet } from "../fleet/tour/tourApi";
import {
  FixedSection,
  FuelCardSection,
  InputsSection,
  OutputsSection,
  PayableSection,
} from "../fleet/tour/TourSheetSections";
import type { VehicleTour } from "../fleet/tour/tourTypes";
import type { Profit, Shipment, TripCost } from "./types";

const P = "operations.profitTab";
const noop = () => undefined;

/**
 * Sefer kârlılığı sekmesi (2026-12-03): kâr tabanının özeti (gelir, gider türleri — şoför hak edişi
 * dahil —, marj), bu sefere işlenen giderler (yakıt, AdBlue, ceza, araç masrafı …) ve sefer bir tura
 * bağlıysa turun "Sefer Hesabı" tablosu (girdiler, çıktılar, mazot kartı, sabit paylar, şoföre
 * ödenecek; salt okunur). Mali izni olmayan yalnız bilgi notunu görür.
 */
export function ProfitTab({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const canFinancial = useCan("FINANCIAL_VIEW");
  const canFleet = useCan("FLEET_VIEW");
  const canFleetEdit = useCan("FLEET_EDIT");
  const client = useQueryClient();
  const [fuel, setFuel] = useState(false);
  // DA-20b P5: seferin etaplarındaki çekiciler (yakıt girişi sefere bağlı yazılır).
  const legVehicles = (shipment.legs ?? [])
    .filter((leg) => leg.vehicleId)
    .map((leg) => ({ id: leg.vehicleId as string, plate: leg.vehiclePlate ?? "" }))
    .filter((v, i, all) => all.findIndex((x) => x.id === v.id) === i);
  const firstLeg = (shipment.legs ?? []).find((leg) => leg.vehicleId);
  const profit = useQuery({
    queryKey: ["shipment", "profit", shipment.id],
    queryFn: () => apiGet<Profit>(`/shipment/shipments/${shipment.id}/profit`),
    enabled: canFinancial,
  });
  const costs = useQuery({
    queryKey: ["shipment", "costs", shipment.id],
    queryFn: () => apiGet<TripCost[]>(`/shipment/shipments/${shipment.id}/costs`),
    enabled: canFinancial,
  });
  const tour = useQuery({
    queryKey: ["fleet", "tours", "by-shipment", shipment.id],
    // 204 (turda değil) → null; React Query tanımsız veriyi kabul etmez.
    queryFn: async () =>
      (await apiGet<VehicleTour | undefined>(`${TOURS_PATH}/by-shipment/${shipment.id}`)) ?? null,
    enabled: canFleet,
  });
  if (!canFinancial) {
    return <Alert severity="info">{t(`${P}.hidden`)}</Alert>;
  }
  return (
    <Stack spacing={3}>
      {fuel && (
        <ExpenseDialog
          kind="FUEL"
          vehicles={legVehicles}
          initial={{
            vehicleId: firstLeg?.vehicleId ?? undefined,
            driverId: firstLeg?.driverId ?? undefined,
            shipmentId: shipment.id,
          }}
          onClose={() => setFuel(false)}
          onSaved={() => {
            setFuel(false);
            void client.invalidateQueries({ queryKey: ["shipment"] });
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
      <QueryState isPending={profit.isPending} error={profit.error} />
      {profit.data && <ProfitSummary profit={profit.data} />}
      <SectionBox
        title={t(`${P}.costsTitle`)}
        actions={
          canFleetEdit && legVehicles.length > 0 ? (
            <Button size="small" variant="outlined" onClick={() => setFuel(true)}>
              {t(`${P}.addFuel`)}
            </Button>
          ) : undefined
        }
      >
        <QueryState isPending={costs.isPending} error={costs.error} />
        {costs.data && costs.data.length === 0 && (
          <Typography variant="body2" color="text.secondary">
            {t(`${P}.noCosts`)}
          </Typography>
        )}
        {costs.data && costs.data.length > 0 && (
          <Box sx={{ overflowX: "auto" }}>
            <Table size="small" aria-label={t(`${P}.costsTitle`)}>
              <TableHead>
                <TableRow>
                  <TableCell>{t("finance.field.date")}</TableCell>
                  <TableCell>{t("operations.field.costKind")}</TableCell>
                  <TableCell>{t("finance.field.description")}</TableCell>
                  <TableCell align="right">{t("finance.field.amount")}</TableCell>
                  <TableCell align="right">TL</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {costs.data.map((cost) => (
                  <TableRow key={cost.id}>
                    <TableCell>{cost.costDate ?? "—"}</TableCell>
                    <TableCell>
                      {t(`operations.costKind.${cost.kind}`, { defaultValue: cost.kind })}
                      {cost.vehicleExpenseId ? ` · ${t(`${P}.vehicleExpense`)}` : ""}
                    </TableCell>
                    <TableCell>{cost.description ?? cost.accountName ?? "—"}</TableCell>
                    <TableCell align="right">{formatMoney(cost.money)}</TableCell>
                    <TableCell align="right">{formatAmount(cost.tlAmount)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Box>
        )}
      </SectionBox>
      {canFleet && <QueryState isPending={tour.isPending} error={tour.error} />}
      {canFleet && tour.data && <TourBlock tour={tour.data} />}
      {canFleet && tour.isSuccess && !tour.data && (
        <Alert severity="info">{t(`${P}.noTour`)}</Alert>
      )}
    </Stack>
  );
}

function ProfitSummary({ profit }: { profit: Profit }) {
  const { t } = useTranslation();
  const rows: { label: string; value: number | null; strong?: boolean }[] = [
    {
      label: `${t("operations.field.revenue")}${profit.invoiced ? "" : ` (${t("operations.field.estimated")})`}`,
      value: profit.revenueTl,
      strong: true,
    },
    ...(profit.costBreakdown ?? []).map((share) => ({
      label: t(`operations.costKind.${share.kind}`, { defaultValue: share.kind }),
      value: -share.costTl,
    })),
    { label: t("operations.field.cost"), value: -profit.costTl, strong: true },
    { label: t("operations.field.margin"), value: profit.marginTl, strong: true },
  ];
  return (
    <SectionBox title={t(`${P}.summaryTitle`)} tone="primary">
      <Table size="small" aria-label={t(`${P}.summaryTitle`)} sx={{ maxWidth: 560 }}>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={row.label}>
              <TableCell sx={{ fontWeight: row.strong ? 600 : undefined }}>{row.label}</TableCell>
              <TableCell align="right" sx={{ fontWeight: row.strong ? 600 : undefined }}>
                {row.value === null ? "—" : `${formatAmount(row.value)} TL`}
              </TableCell>
            </TableRow>
          ))}
          {profit.marginPercent !== null && (
            <TableRow>
              <TableCell>{t("operations.field.marginPercent")}</TableCell>
              <TableCell align="right">%{formatAmount(profit.marginPercent)}</TableCell>
            </TableRow>
          )}
        </TableBody>
      </Table>
      <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
        {t(`${P}.basisNote`)}
      </Typography>
    </SectionBox>
  );
}

function TourBlock({ tour }: { tour: VehicleTour }) {
  const { t } = useTranslation();
  const sheet = useTourSheet(tour.id);
  const sh = sheet.data;
  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={2} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
        <Typography variant="h6" component="h3">
          {t(`${P}.tourTitle`, { no: tour.tourNo })}
        </Typography>
        <Button
          component={RouterLink}
          to={`/fleet/tours/${tour.id}`}
          variant="outlined"
          size="small"
        >
          {t(`${P}.openTour`)}
        </Button>
      </Stack>
      <QueryState isPending={sheet.isPending} error={sheet.error} />
      {sh && (
        <>
          <Alert severity="info">
            {t(`${P}.tourNet`, {
              net: sh.net === null ? "—" : formatAmount(sh.net),
              currency: sh.displayCurrency,
            })}
          </Alert>
          <Box
            sx={(theme) => ({
              display: "grid",
              gridTemplateColumns: "minmax(0, 1fr)",
              [theme.breakpoints.up("xl")]: { gridTemplateColumns: "repeat(2, minmax(0, 1fr))" },
              gap: 2,
              alignItems: "start",
            })}
          >
            <Stack spacing={2} sx={{ minWidth: 0 }}>
              <InputsSection sheet={sh} canEdit={false} locked onAdd={noop} onRemove={noop} />
              <OutputsSection
                sheet={sh}
                entitlements={[]}
                canEditFinance={false}
                locked
                onAdd={noop}
                onEdit={noop}
                onDelete={noop}
              />
              <FixedSection sheet={sh} canManage={false} />
            </Stack>
            <Stack spacing={2} sx={{ minWidth: 0 }}>
              <FuelCardSection sheet={sh} />
              <PayableSection sheet={sh} />
            </Stack>
          </Box>
        </>
      )}
    </Stack>
  );
}
