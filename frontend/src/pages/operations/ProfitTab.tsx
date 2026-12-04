import { Alert, Box, Button, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { formatAmount, QueryState, useCan } from "../finance/common";
import { TOURS_PATH, useTourSheet } from "../fleet/tour/tourApi";
import { TourDialog } from "../fleet/tour/TourDialog";
import {
  FixedSection,
  FuelCardSection,
  InputsSection,
  OutputsSection,
  PayableSection,
} from "../fleet/tour/TourSheetSections";
import type { VehicleTour } from "../fleet/tour/tourTypes";
import { ProfitOverview } from "./ProfitOverview";
import { legVehiclesOf, ShipmentFuelDialog } from "./ShipmentFuelDialog";
import type { Shipment } from "./types";

const P = "operations.profitTab";
const noop = () => undefined;

/**
 * Sefer kârlılığı sekmesi (2026-12-03; DA-22 2026-12-04 tek motor): {@link ProfitOverview} gelir,
 * gider (şoför hak edişi + turun sabit payları + sefer giderleri) ve marjı USD/TL gösterir; hak ediş
 * ile sabit pay paneli ve yalnız sefer giderleri tablosu ("Yakıt ekle" araç yakıt kaydı açar) oradadır.
 * Sefer bir tura bağlıysa turun "Sefer Hesabı" tablosu (salt okunur), değilse "Bu sefer için tur
 * aç" (çekici, dorse, şoför, tarihler seferden dolar). Mali izni olmayan yalnız bilgi notunu görür.
 */
export function ProfitTab({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canFinancial = useCan("FINANCIAL_VIEW");
  const canFleet = useCan("FLEET_VIEW");
  const canFleetEdit = useCan("FLEET_EDIT");
  const [fuel, setFuel] = useState(false);
  const [openTour, setOpenTour] = useState(false);
  // DA-20b P5: seferin etaplarındaki çekiciler (yakıt girişi sefere bağlı yazılır).
  const legVehicles = legVehiclesOf(shipment);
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
      {fuel && <ShipmentFuelDialog shipment={shipment} onClose={() => setFuel(false)} />}
      {openTour && (
        <TourDialog
          shipmentId={shipment.id}
          onClose={() => setOpenTour(false)}
          onSaved={() => {
            setOpenTour(false);
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
      <ProfitOverview
        shipmentId={shipment.id}
        tourNo={tour.data?.tourNo ?? null}
        operationActions={
          canFleetEdit && legVehicles.length > 0 ? (
            <Button size="small" variant="outlined" onClick={() => setFuel(true)}>
              {t(`${P}.addFuel`)}
            </Button>
          ) : undefined
        }
      />
      {canFleet && <QueryState isPending={tour.isPending} error={tour.error} />}
      {canFleet && tour.data && <TourBlock tour={tour.data} />}
      {canFleet && tour.isSuccess && !tour.data && (
        <Alert
          severity="info"
          action={
            canFleetEdit ? (
              <Button color="inherit" size="small" onClick={() => setOpenTour(true)}>
                {t(`${P}.openTourFromShipment`)}
              </Button>
            ) : undefined
          }
        >
          {t(`${P}.noTour`)}
        </Alert>
      )}
    </Stack>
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
