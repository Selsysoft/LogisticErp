import { Alert, Box, Button, Chip, Stack, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate, useParams } from "react-router-dom";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { ExportButtons } from "../../../components/ExportButtons";
import { PageHeader } from "../../../components/PageHeader";
import { SectionBox } from "../../../components/SectionBox";
import { TOKENS } from "../../../theme";
import { formatDate, QueryState, useCan, useConfirm } from "../../finance/common";
import {
  CandidatesDialog,
  EntitlementDialog,
  FuelChargeDialog,
  FuelReverseDialog,
} from "./TourActionDialogs";
import { NewShipmentDialog } from "../../operations/NewShipmentDialog";
import { DriverCollectionDialog } from "../DriverCollectionDialog";
import { TourDialog } from "./TourDialog";
import {
  FixedSection,
  FuelCardSection,
  FuelCheckSection,
  InputsSection,
  OutputsSection,
  PayableSection,
  TankSection,
  WarningsSection,
} from "./TourSheetSections";
import {
  money,
  TOURS_KEY,
  TOURS_PATH,
  useTour,
  useTourEntitlements,
  useTourSheet,
} from "./tourApi";
import type { VehicleTourEntitlement } from "./tourTypes";
import { platesOf, TOUR_STATUS_COLOR } from "./ToursPage";

const S = "tours";

type Open =
  | { kind: "edit" }
  | { kind: "candidates" }
  | { kind: "entitlement"; entitlement?: VehicleTourEntitlement }
  | { kind: "charge" }
  | { kind: "reverse" }
  | { kind: "newShipment" }
  | { kind: "collection" };

/**
 * Tur detayı — "Sefer Hesabı" (K12; 14 §5.8): müşterinin tablo düzenine yakın bölümler. Geniş
 * ekranda iki sütun, dar ekranda (390 px) alt alta; tablolar kendi kutusunda yatay kayar. Kapalı
 * turda düzenleme düğmeleri pasif ve nedeni yazılı; mali alanlar FINANCIAL_VIEW yoksa gizli.
 */
export function TourDetailPage() {
  const { id = "" } = useParams();
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const canFinance = useCan("FINANCIAL_VIEW");
  const canEditFinance = canEdit && canFinance;
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canCollect = canEdit || canPay || canDispatch;
  const tour = useTour(id);
  const sheet = useTourSheet(id);
  const entitlements = useTourEntitlements(id);
  const [open, setOpen] = useState<Open | null>(null);
  const confirm = useConfirm({
    title: t(`${S}.detail.delete`),
    confirm: t("common.delete", { defaultValue: "Sil" }),
    cancel: t("common.cancel"),
  });
  const action = useMutation({
    mutationFn: ({ method, path }: { method: "POST" | "DELETE"; path: string }) =>
      apiRequest(method, path),
    onSuccess: () => void client.invalidateQueries({ queryKey: TOURS_KEY }),
  });
  const run = (method: "POST" | "DELETE", path: string, then?: () => void) =>
    action.mutate({ method, path }, { onSuccess: then });

  const data = tour.data;
  const sh = sheet.data;
  const locked = (data?.status ?? sh?.status) === "CLOSED";
  const close = () => setOpen(null);

  const removeTour = async () => {
    if (await confirm.ask(t(`${S}.detail.deleteConfirm`))) {
      run("DELETE", `${TOURS_PATH}/${id}`, () => navigate("/fleet/tours"));
    }
  };
  const removeEntitlement = async (entitlement: VehicleTourEntitlement) => {
    if (await confirm.ask(t(`${S}.outputs.deleteConfirm`))) {
      run("DELETE", `${TOURS_PATH}/${id}/entitlements/${entitlement.id}`);
    }
  };

  return (
    <>
      <PageHeader
        title={data?.tourNo ?? sh?.tourNo ?? t(`${S}.tab`)}
        module={t("nav.fleet")}
        trail={[{ label: t(`${S}.tab`), to: "/fleet/tours" }, { label: data?.tourNo ?? "…" }]}
      />
      <QueryState isPending={tour.isPending || sheet.isPending} error={tour.error ?? sheet.error} />
      {action.isError && <ErrorState error={action.error} />}
      {data && sh && (
        <Stack spacing={2}>
          <SectionBox tone="primary">
            <Stack
              direction={{ xs: "column", md: "row" }}
              spacing={2}
              sx={{ justifyContent: "space-between" }}
            >
              <Box
                component="dl"
                sx={{
                  m: 0,
                  display: "grid",
                  gridTemplateColumns: "auto minmax(0, 1fr)",
                  columnGap: 2,
                  rowGap: 0.5,
                }}
              >
                <Typography component="dt" color="text.secondary">
                  {t(`${S}.detail.driver`)}
                </Typography>
                <Typography component="dd" sx={{ m: 0, fontWeight: 600 }}>
                  {sh.driverName ?? t(`${S}.noDriver`)}
                </Typography>
                <Typography component="dt" color="text.secondary">
                  {t(`${S}.detail.plates`)}
                </Typography>
                <Typography component="dd" sx={{ m: 0, fontWeight: 600 }}>
                  {platesOf(sh.tractorPlate, sh.trailerPlate)}
                </Typography>
                <Typography component="dt" color="text.secondary">
                  {t(`${S}.detail.dates`)}
                </Typography>
                <Typography component="dd" sx={{ m: 0 }}>
                  {`${formatDate(sh.startDate)} – ${formatDate(sh.endDate)}`}
                </Typography>
              </Box>
              {canFinance && (
                <Box data-testid="tur-net" sx={{ textAlign: { xs: "left", md: "right" } }}>
                  <Typography color="text.secondary">{t(`${S}.detail.net`)}</Typography>
                  <Typography
                    component="p"
                    sx={{
                      fontSize: TOKENS.font.metricMax,
                      fontWeight: 700,
                      fontVariantNumeric: "tabular-nums",
                      color: (sh.net ?? 0) < 0 ? "error.main" : "text.primary",
                    }}
                  >
                    {money(sh.net, sh.displayCurrency)}
                  </Typography>
                </Box>
              )}
            </Stack>
            <Stack
              direction="row"
              spacing={1}
              useFlexGap
              sx={{ mt: 2, alignItems: "center", flexWrap: "wrap" }}
            >
              <Chip
                size="small"
                color={TOUR_STATUS_COLOR[data.status] ?? "default"}
                label={t(`${S}.status.${data.status}`)}
              />
              {canEdit && (
                <>
                  <Button
                    size="small"
                    variant="outlined"
                    disabled={locked || action.isPending}
                    onClick={() => setOpen({ kind: "edit" })}
                  >
                    {t(`${S}.detail.edit`)}
                  </Button>
                  {locked ? (
                    <Button
                      size="small"
                      variant="outlined"
                      disabled={action.isPending}
                      onClick={() => run("POST", `${TOURS_PATH}/${id}/reopen`)}
                    >
                      {t(`${S}.detail.reopen`)}
                    </Button>
                  ) : (
                    <Button
                      size="small"
                      variant="contained"
                      disabled={action.isPending}
                      onClick={() => run("POST", `${TOURS_PATH}/${id}/close`)}
                    >
                      {t(`${S}.detail.close`)}
                    </Button>
                  )}
                  {canDispatch && (
                    <Button
                      size="small"
                      variant="outlined"
                      disabled={locked || action.isPending}
                      onClick={() => setOpen({ kind: "newShipment" })}
                    >
                      {t(`${S}.detail.newShipment`)}
                    </Button>
                  )}
                  {canCollect && data.driverId && (
                    <Button
                      size="small"
                      variant="outlined"
                      disabled={action.isPending}
                      onClick={() => setOpen({ kind: "collection" })}
                    >
                      {t("fleet.action.collectFromCustomer")}
                    </Button>
                  )}
                  <Button
                    size="small"
                    color="error"
                    variant="outlined"
                    disabled={locked || action.isPending}
                    onClick={() => void removeTour()}
                  >
                    {t(`${S}.detail.delete`)}
                  </Button>
                </>
              )}
              {canFinance && (
                <Box sx={{ ml: { md: "auto" } }}>
                  <ExportButtons
                    path={`${TOURS_PATH}/${id}/sheet/export`}
                    params={{}}
                    fileBase={`sefer-hesabi-${data.tourNo}`}
                  />
                </Box>
              )}
            </Stack>
            {locked && canEdit && (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
                {t(`${S}.detail.closedReason`)}
              </Typography>
            )}
            {!canFinance && (
              <Alert severity="info" sx={{ mt: 2 }}>
                {t(`${S}.detail.hidden`)}
              </Alert>
            )}
          </SectionBox>
          <WarningsSection sheet={sh} />
          <Box
            data-testid="tur-bolumler"
            sx={(theme) => ({
              display: "grid",
              // Temel değer tek sütun (390 px'te alt alta); geniş ekranda iki sütun.
              gridTemplateColumns: "minmax(0, 1fr)",
              [theme.breakpoints.up("lg")]: { gridTemplateColumns: "repeat(2, minmax(0, 1fr))" },
              gap: 2,
              alignItems: "start",
            })}
          >
            <Stack spacing={2} sx={{ minWidth: 0 }}>
              <InputsSection
                sheet={sh}
                canEdit={canEdit}
                locked={locked || action.isPending}
                onAdd={() => setOpen({ kind: "candidates" })}
                onRemove={(shipmentId) =>
                  run("DELETE", `${TOURS_PATH}/${id}/shipments/${shipmentId}`)
                }
              />
              <OutputsSection
                sheet={sh}
                entitlements={entitlements.data ?? []}
                canEditFinance={canEditFinance}
                locked={locked || action.isPending}
                onAdd={() => setOpen({ kind: "entitlement" })}
                onEdit={(entitlement) => setOpen({ kind: "entitlement", entitlement })}
                onDelete={(entitlement) => void removeEntitlement(entitlement)}
              />
              <TankSection sheet={sh} />
              <FixedSection sheet={sh} canManage={canFinance} />
            </Stack>
            <Stack spacing={2} sx={{ minWidth: 0 }}>
              <FuelCardSection sheet={sh} />
              <FuelCheckSection
                sheet={sh}
                canEditFinance={canEditFinance}
                locked={locked}
                onCharge={() => setOpen({ kind: "charge" })}
                onReverse={() => setOpen({ kind: "reverse" })}
              />
              <PayableSection sheet={sh} />
            </Stack>
          </Box>
        </Stack>
      )}
      {data && open?.kind === "edit" && <TourDialog tour={data} onClose={close} onSaved={close} />}
      {open?.kind === "candidates" && <CandidatesDialog tourId={id} onClose={close} />}
      {sh && open?.kind === "entitlement" && (
        <EntitlementDialog
          tourId={id}
          currency={sh.displayCurrency}
          entitlement={open.entitlement}
          onClose={close}
        />
      )}
      {sh && open?.kind === "charge" && (
        <FuelChargeDialog
          tourId={id}
          check={sh.fuelCheck}
          currency={sh.displayCurrency}
          onClose={close}
        />
      )}
      {open?.kind === "reverse" && <FuelReverseDialog tourId={id} onClose={close} />}
      {data && open?.kind === "newShipment" && (
        <NewShipmentDialog
          tour={data}
          onClose={close}
          onCreated={() => {
            close();
            void client.invalidateQueries({ queryKey: TOURS_KEY });
          }}
        />
      )}
      {data && open?.kind === "collection" && data.driverId && (
        <DriverCollectionDialog
          driverId={data.driverId}
          driverName={data.driverName ?? ""}
          defaultShipmentId={sh?.inputs.length === 1 ? sh.inputs[0].shipmentId : null}
          defaultCurrency={data.displayCurrency}
          onClose={close}
          onSaved={() => void client.invalidateQueries({ queryKey: TOURS_KEY })}
        />
      )}
      {confirm.dialog}
    </>
  );
}
