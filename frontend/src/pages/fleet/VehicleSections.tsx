import { Alert, Box, Button, Chip, Link, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { useAvailability, useAvailabilityOptions } from "./availabilityOptions";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { ErrorState } from "../../components/ErrorState";
import { orNull } from "../crm/common";
import { FilesSection } from "../crm/FilesSection";
import {
  ConfirmDialog,
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  today,
  useBranches,
  useCan,
  usePaging,
} from "../finance/common";
import { EXPENSE_KINDS, ExpenseDialog } from "./ExpenseDialog";
import { BlocksSection, DocumentsSection } from "./ResourceSections";
import { FuelConsumption, OdometerReading, Vehicle } from "./types";
import {
  useDriverAssignments,
  useDriverOptions,
  useOdometerReadings,
  useTrackingProviders,
  useTrailerAssignments,
  useTrailerOptions,
} from "./vehicleApi";
import { useVehicleFields, vehiclePayload, VehicleStatusChip } from "./vehicleForm";

// Araç kartının bölümleri (P4-UI1b): çekmece ve detay sayfası aynı bölümleri kullanır.

function SummaryRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography component="dd" variant="body2" sx={{ m: 0, mb: 1 }}>
        {children || "—"}
      </Typography>
    </Box>
  );
}

const SUMMARY_GRID = {
  m: 0,
  display: "grid",
  gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" },
  columnGap: 2,
} as const;

/**
 * Genel bilgi sekmesi: özet + düzenleme (tam form, PUT) + masraf girişi. Düzenleme mevcut araç
 * formunu (`useVehicleFields`) kullanır; kart ve liste aynı alanları gösterir.
 */
export function VehicleGeneralTab({ vehicle }: { vehicle: Vehicle }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [editing, setEditing] = useState(false);
  const [expenseKind, setExpenseKind] = useState<string | null>(null);
  const { fields, ready } = useVehicleFields(vehicle);
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const isTrailer = vehicle.kind === "TRAILER";
  const drivers = useDriverAssignments(vehicle.id);
  const trailers = useTrailerAssignments(vehicle.id);
  const currentDriver = drivers.data?.find((a) => a.validTo === null);
  const currentTrailer = trailers.data?.find((a) => a.validTo === null);
  const branch = useBranches().data?.find((b) => b.id === vehicle.branchId);
  return (
    <Box>
      <SectionHeader title={t("fleet.vehicleCard.summary")}>
        {canEdit && (
          <>
            <Button variant="outlined" disabled={!ready} onClick={() => setEditing(true)}>
              {t("common.edit")}
            </Button>
            {EXPENSE_KINDS.map((kind) => (
              <Button key={kind} variant="text" onClick={() => setExpenseKind(kind)}>
                {t(`fleet.expenseKind.${kind}`)}
              </Button>
            ))}
          </>
        )}
      </SectionHeader>
      <Box component="dl" sx={SUMMARY_GRID}>
        <SummaryRow label={t("finance.field.status")}>
          <VehicleStatusChip status={vehicle.status} />
        </SummaryRow>
        <SummaryRow label={t("fleet.field.ownership")}>
          {t(`fleet.ownership.${vehicle.ownership}`)}
        </SummaryRow>
        <SummaryRow label={t("finance.field.branch")}>{branch?.name}</SummaryRow>
        <SummaryRow label={t("fleet.field.brand")}>
          {[vehicle.brand, vehicle.model, vehicle.modelYear].filter(Boolean).join(" ")}
        </SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.bodyType")}>
          {[
            vehicle.bodyType ? t(`fleet.bodyType.${vehicle.bodyType}`) : null,
            vehicle.refrigerated ? t("fleet.vehicleField.refrigerated") : null,
          ]
            .filter(Boolean)
            .join(" · ")}
        </SummaryRow>
        <SummaryRow label={t("fleet.field.capacityTon")}>
          {vehicle.capacityTon ? formatAmount(vehicle.capacityTon) : ""}
        </SummaryRow>
        <SummaryRow label={t("fleet.field.odometerKm")}>
          {vehicle.odometerKm ? formatAmount(vehicle.odometerKm) : ""}
        </SummaryRow>
        {isTrailer ? (
          <SummaryRow label={t("fleet.vehicleField.tractor")}>
            {currentTrailer?.tractorPlate ?? t("fleet.vehicleCard.none")}
          </SummaryRow>
        ) : (
          <>
            <SummaryRow label={t("fleet.vehicleCard.currentDriver")}>
              {currentDriver?.driverId ? (
                <Link component={RouterLink} to={`/fleet/drivers?surucu=${currentDriver.driverId}`}>
                  {currentDriver.driverName}
                </Link>
              ) : (
                (currentDriver?.driverName ?? t("fleet.vehicleCard.none"))
              )}
            </SummaryRow>
            <SummaryRow label={t("fleet.vehicleCard.currentTrailer")}>
              {currentTrailer?.trailerPlate ?? t("fleet.vehicleCard.none")}
            </SummaryRow>
          </>
        )}
        {vehicle.ownership === "SUBCONTRACTED" && (
          <SummaryRow label={t("fleet.vehicleField.marketDriverName")}>
            {[vehicle.marketDriverName, vehicle.marketDriverPhone].filter(Boolean).join(" · ")}
          </SummaryRow>
        )}
        {vehicle.description && (
          <SummaryRow label={t("fleet.vehicleField.description")}>{vehicle.description}</SummaryRow>
        )}
      </Box>
      {editing && (
        <FormDialog
          title={t("common.edit")}
          fields={fields}
          onClose={() => setEditing(false)}
          onSubmit={(values, flags) =>
            apiRequest("PUT", `/fleet/vehicles/${vehicle.id}`, vehiclePayload(values, flags))
          }
          onSaved={() => {
            setEditing(false);
            void refresh();
          }}
        />
      )}
      {expenseKind && (
        <ExpenseDialog
          kind={expenseKind}
          vehicles={[vehicle]}
          onClose={() => setExpenseKind(null)}
          onSaved={() => {
            setExpenseKind(null);
            void refresh();
          }}
        />
      )}
    </Box>
  );
}

function PeriodChip({ validTo }: { validTo: string | null }) {
  const { t } = useTranslation();
  return validTo === null ? (
    <Chip size="small" color="success" label={t("fleet.vehicleCard.current")} />
  ) : (
    <Chip size="small" label={t("fleet.vehicleCard.ended")} />
  );
}

type DialogKind =
  "driver" | "closeDriver" | "cancelDriver" | "trailer" | "closeTrailer" | "cancelTrailer" | null;

/** Onaylı silme isteği: iptal uçları (eşleme, km kaydı) için ortak durum. */
function useCancelAction(onDone: () => void) {
  const [error, setError] = useState<unknown>(null);
  const run = async (path: string) => {
    setError(null);
    try {
      await apiRequest("DELETE", path);
      onDone();
    } catch (e) {
      setError(e);
    }
  };
  return { error, run };
}

export function AssignmentsTab({ vehicle }: { vehicle: Vehicle }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [dialog, setDialog] = useState<DialogKind>(null);
  const isTrailer = vehicle.kind === "TRAILER";
  const drivers = useDriverAssignments(vehicle.id);
  const trailers = useTrailerAssignments(vehicle.id);
  const driverOptions = useDriverOptions(dialog === "driver");
  const trailerOptions = useTrailerOptions(dialog === "trailer");
  // 2026-12-02: bugün seferde, izinde ya da belgesi engelleyenler varsayılan gizlenir.
  const driverAvailability = useAvailability("DRIVER", undefined, undefined, dialog === "driver");
  const trailerAvailability = useAvailability(
    "VEHICLE",
    undefined,
    undefined,
    dialog === "trailer",
  );
  const driverPickOptions = useAvailabilityOptions(
    (driverOptions.data ?? []).map((d) => ({ value: d.id, label: d.fullName })),
    driverAvailability.data,
  );
  const trailerPickOptions = useAvailabilityOptions(
    (trailerOptions.data ?? []).map((v) => ({ value: v.id, label: v.plate })),
    trailerAvailability.data,
  );
  const hasDriver = drivers.data?.some((a) => a.validTo === null) ?? false;
  const hasTrailer = trailers.data?.some((a) => a.validTo === null) ?? false;
  const close = () => setDialog(null);
  const saved = () => {
    setDialog(null);
    void client.invalidateQueries({ queryKey: ["fleet"] });
  };
  const base = `/fleet/vehicles/${vehicle.id}`;
  const cancel = useCancelAction(saved);
  const fromField = {
    name: "validFrom",
    label: t("fleet.vehicleField.validFrom"),
    type: "date" as const,
    required: true,
    defaultValue: today(),
  };
  const noteField = { name: "note", label: t("fleet.vehicleField.note"), defaultValue: "" };
  const toField = {
    name: "validTo",
    label: t("fleet.vehicleField.validTo"),
    type: "date" as const,
    required: true,
    defaultValue: today(),
  };

  return (
    <Stack spacing={3}>
      {!isTrailer && (
        <Box>
          <SectionHeader title={t("fleet.vehicleCard.drivers")}>
            {canEdit && (
              <>
                <Button variant="outlined" onClick={() => setDialog("driver")}>
                  {hasDriver
                    ? t("fleet.vehicleCard.changeDriver")
                    : t("fleet.vehicleCard.assignDriver")}
                </Button>
                {hasDriver && (
                  <Button variant="text" onClick={() => setDialog("closeDriver")}>
                    {t("fleet.vehicleCard.closeDriver")}
                  </Button>
                )}
                {hasDriver && (
                  <Button variant="text" color="error" onClick={() => setDialog("cancelDriver")}>
                    {t("fleet.vehicleCard.cancelDriver")}
                  </Button>
                )}
              </>
            )}
          </SectionHeader>
          <QueryState isPending={drivers.isPending} error={drivers.error} />
          {drivers.data && (
            <DataTable
              rows={drivers.data}
              rowKey={(row) => row.id}
              columns={[
                { header: t("fleet.vehicleField.driver"), render: (r) => r.driverName },
                {
                  header: t("fleet.vehicleField.validFrom"),
                  render: (r) => formatDate(r.validFrom),
                },
                {
                  header: t("fleet.vehicleField.validTo"),
                  render: (r) => (r.validTo ? formatDate(r.validTo) : ""),
                },
                {
                  header: t("finance.field.status"),
                  render: (r) => <PeriodChip validTo={r.validTo} />,
                },
                { header: t("fleet.vehicleField.note"), render: (r) => r.note },
              ]}
            />
          )}
        </Box>
      )}
      <Box>
        <SectionHeader
          title={isTrailer ? t("fleet.vehicleCard.tractors") : t("fleet.vehicleCard.trailers")}
        >
          {canEdit && !isTrailer && (
            <>
              <Button variant="outlined" onClick={() => setDialog("trailer")}>
                {hasTrailer
                  ? t("fleet.vehicleCard.changeTrailer")
                  : t("fleet.vehicleCard.assignTrailer")}
              </Button>
              {hasTrailer && (
                <Button variant="text" onClick={() => setDialog("closeTrailer")}>
                  {t("fleet.vehicleCard.closeTrailer")}
                </Button>
              )}
              {hasTrailer && (
                <Button variant="text" color="error" onClick={() => setDialog("cancelTrailer")}>
                  {t("fleet.vehicleCard.cancelTrailer")}
                </Button>
              )}
            </>
          )}
        </SectionHeader>
        <QueryState isPending={trailers.isPending} error={trailers.error} />
        {trailers.data && (
          <DataTable
            rows={trailers.data}
            rowKey={(row) => row.id}
            columns={[
              isTrailer
                ? { header: t("fleet.vehicleField.tractor"), render: (r) => r.tractorPlate }
                : { header: t("fleet.vehicleField.trailer"), render: (r) => r.trailerPlate },
              { header: t("fleet.vehicleField.validFrom"), render: (r) => formatDate(r.validFrom) },
              {
                header: t("fleet.vehicleField.validTo"),
                render: (r) => (r.validTo ? formatDate(r.validTo) : ""),
              },
              {
                header: t("finance.field.status"),
                render: (r) => <PeriodChip validTo={r.validTo} />,
              },
              { header: t("fleet.vehicleField.note"), render: (r) => r.note },
            ]}
          />
        )}
      </Box>
      {dialog === "driver" && driverOptions.data && (
        <FormDialog
          title={
            hasDriver ? t("fleet.vehicleCard.changeDriver") : t("fleet.vehicleCard.assignDriver")
          }
          fields={[
            {
              name: "driverId",
              searchable: true,
              label: t("fleet.vehicleField.driver"),
              type: "select",
              required: true,
              options: driverPickOptions,
            },
            { ...fromField, helperText: t("fleet.vehicleCard.assignHint") },
            noteField,
          ]}
          onClose={close}
          onSubmit={(values) =>
            apiRequest("POST", `${base}/drivers`, {
              driverId: values.driverId,
              validFrom: values.validFrom,
              note: orNull(values.note),
            })
          }
          onSaved={saved}
        />
      )}
      {dialog === "trailer" && trailerOptions.data && (
        <FormDialog
          title={
            hasTrailer ? t("fleet.vehicleCard.changeTrailer") : t("fleet.vehicleCard.assignTrailer")
          }
          fields={[
            {
              name: "trailerId",
              searchable: true,
              label: t("fleet.vehicleField.trailer"),
              type: "select",
              required: true,
              options: trailerPickOptions,
            },
            fromField,
            noteField,
          ]}
          onClose={close}
          onSubmit={(values) =>
            apiRequest("POST", `${base}/trailers`, {
              trailerId: values.trailerId,
              validFrom: values.validFrom,
              note: orNull(values.note),
            })
          }
          onSaved={saved}
        />
      )}
      {(dialog === "closeDriver" || dialog === "closeTrailer") && (
        <FormDialog
          title={
            dialog === "closeDriver"
              ? t("fleet.vehicleCard.closeDriver")
              : t("fleet.vehicleCard.closeTrailer")
          }
          fields={[toField]}
          onClose={close}
          onSubmit={(values) =>
            apiRequest(
              "POST",
              `${base}/${dialog === "closeDriver" ? "drivers" : "trailers"}/close`,
              { validTo: values.validTo },
            )
          }
          onSaved={saved}
        />
      )}
      {cancel.error != null && <ErrorState error={cancel.error} />}
      <ConfirmDialog
        open={dialog === "cancelDriver" || dialog === "cancelTrailer"}
        title={
          dialog === "cancelTrailer"
            ? t("fleet.vehicleCard.cancelTrailer")
            : t("fleet.vehicleCard.cancelDriver")
        }
        confirmLabel={t("fleet.vehicleCard.cancelConfirm")}
        cancelLabel={t("fleet.vehicleCard.cancelBack")}
        onCancel={close}
        onConfirm={() =>
          void cancel.run(`${base}/${dialog === "cancelTrailer" ? "trailers" : "drivers"}/current`)
        }
      >
        {t("fleet.vehicleCard.cancelAssignmentHint")}
      </ConfirmDialog>
    </Stack>
  );
}

export function OdometerTab({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const paging = usePaging();
  const [adding, setAdding] = useState(false);
  const [cancelling, setCancelling] = useState<OdometerReading | null>(null);
  const readings = useOdometerReadings(vehicleId, paging.page, paging.size);
  const cancel = useCancelAction(() => {
    setCancelling(null);
    void client.invalidateQueries({ queryKey: ["fleet"] });
  });

  return (
    <Box>
      <SectionHeader title={t("fleet.vehicleCard.tab.odometer")}>
        {canEdit && (
          <Button variant="outlined" onClick={() => setAdding(true)}>
            {t("fleet.vehicleCard.addReading")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={readings.isPending} error={readings.error} />
      {readings.data && (
        <DataTable
          rows={readings.data.content}
          rowKey={(row) => row.id}
          columns={[
            {
              header: t("fleet.vehicleField.readingDate"),
              render: (r) => formatDate(r.readingDate),
            },
            {
              header: t("fleet.vehicleField.odometerKm"),
              align: "right",
              render: (r) => formatAmount(r.odometerKm),
            },
            {
              header: t("fleet.vehicleField.source"),
              render: (r) => t(`fleet.odometerSource.${r.source}`),
            },
            { header: t("fleet.vehicleField.note"), render: (r) => r.note },
            {
              header: "",
              render: (r) =>
                canEdit && r.shipmentLegId == null ? (
                  <Button
                    size="small"
                    color="error"
                    aria-label={t("fleet.vehicleCard.cancelReading", {
                      date: formatDate(r.readingDate),
                      km: formatAmount(r.odometerKm),
                    })}
                    onClick={() => setCancelling(r)}
                  >
                    {t("fleet.vehicleCard.cancelConfirm")}
                  </Button>
                ) : null,
            },
          ]}
          pagination={{
            count: readings.data.totalElements,
            page: paging.page,
            size: paging.size,
            onPage: paging.setPage,
            onSize: paging.setSize,
          }}
        />
      )}
      {adding && (
        <FormDialog
          title={t("fleet.vehicleCard.addReading")}
          fields={[
            {
              name: "readingDate",
              label: t("fleet.vehicleField.readingDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "odometerKm",
              label: t("fleet.vehicleField.odometerKm"),
              type: "amount",
              required: true,
            },
            { name: "note", label: t("fleet.vehicleField.note") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/vehicles/${vehicleId}/odometer-readings`, {
              readingDate: values.readingDate,
              odometerKm: values.odometerKm,
              note: orNull(values.note),
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
      {cancel.error != null && <ErrorState error={cancel.error} />}
      <ConfirmDialog
        open={cancelling !== null}
        title={t("fleet.vehicleCard.cancelReadingTitle")}
        confirmLabel={t("fleet.vehicleCard.cancelConfirm")}
        cancelLabel={t("fleet.vehicleCard.cancelBack")}
        onCancel={() => setCancelling(null)}
        onConfirm={() =>
          cancelling &&
          void cancel.run(`/fleet/vehicles/${vehicleId}/odometer-readings/${cancelling.id}`)
        }
      >
        {cancelling &&
          t("fleet.vehicleCard.cancelReadingHint", {
            date: formatDate(cancelling.readingDate),
            km: formatAmount(cancelling.odometerKm),
          })}
      </ConfirmDialog>
    </Box>
  );
}

/** Takip cihazı ve ruhsat bilgisi; sağlayıcı listesi boşsa takip alanları gizli (2.3). */
export function DeviceTab({ vehicle }: { vehicle: Vehicle }) {
  const { t } = useTranslation();
  const providers = useTrackingProviders().data ?? [];
  const provider = providers.find((p) => p.id === vehicle.trackingProviderId);
  // Paket 15 K3: şirket adı oturumdaki şirketlerden; görünmeyen şirket "—".
  const companies = useAuthStore((state) => state.me?.companies) ?? [];
  const companyName = (id?: string | null) =>
    id ? (companies.find((c) => c.id === id)?.shortName ?? "—") : "";
  return (
    <Box>
      <SectionHeader title={t("fleet.vehicleCard.device")} />
      <Box component="dl" sx={SUMMARY_GRID}>
        {providers.length > 0 && (
          <>
            <SummaryRow label={t("fleet.vehicleField.trackingProvider")}>
              {provider?.name}
            </SummaryRow>
            <SummaryRow label={t("fleet.vehicleField.trackingDeviceSerial")}>
              {vehicle.trackingDeviceSerial}
            </SummaryRow>
          </>
        )}
        <SummaryRow label={t("fleet.vehicleField.chassisNo")}>{vehicle.chassisNo}</SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.engineNo")}>{vehicle.engineNo}</SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.registrationSerial")}>
          {vehicle.registrationSerial}
        </SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.registrationDate")}>
          {vehicle.registrationDate ? formatDate(vehicle.registrationDate) : ""}
        </SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.registeredCompany")}>
          {companyName(vehicle.registeredCompanyId)}
        </SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.authorityCompany")}>
          {companyName(vehicle.authorityCompanyId)}
        </SummaryRow>
        <SummaryRow label={t("fleet.vehicleField.seyirInfo")}>{vehicle.seyirInfo}</SummaryRow>
        {(vehicle.kind === "TRAILER" || vehicle.refrigerated) && (
          <>
            <SummaryRow label={t("fleet.vehicleField.coolingUnitBrand")}>
              {vehicle.coolingUnitBrand}
            </SummaryRow>
            <SummaryRow label={t("fleet.vehicleField.coolingUnitModel")}>
              {vehicle.coolingUnitModel}
            </SummaryRow>
            <SummaryRow label={t("fleet.vehicleField.coolingUnitYear")}>
              {vehicle.coolingUnitYear?.toString()}
            </SummaryRow>
            <SummaryRow label={t("fleet.vehicleField.coolingUnitSerial")}>
              {vehicle.coolingUnitSerial}
            </SummaryRow>
          </>
        )}
      </Box>
    </Box>
  );
}

/** Belgeler: tür + bitiş tarihi + dosya (kalan gün), takvim kapamaları ve araç dosyaları. */
export function VehicleDocumentsTab({
  vehicleId,
  trailer = false,
}: {
  vehicleId: string;
  /** Paket 15 K3: dorse kendi zorunlu belge kümesine bakar. */
  trailer?: boolean;
}) {
  return (
    <Stack spacing={3}>
      <DocumentsSection subject="VEHICLE" id={vehicleId} trailer={trailer} />
      <BlocksSection subject="VEHICLE" id={vehicleId} />
      <FilesSection ownerType="VEHICLE" ownerId={vehicleId} editPermission="FLEET_EDIT" />
    </Stack>
  );
}

export function FuelTab({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const fuel = useQuery({
    queryKey: ["fleet", "fuel", vehicleId],
    queryFn: () => apiGet<FuelConsumption>(`/fleet/vehicles/${vehicleId}/fuel-consumption`),
  });
  return (
    <Box>
      <SectionHeader title={t("fleet.sections.fuel")} />
      <QueryState isPending={fuel.isPending} error={fuel.error} />
      {fuel.data?.averageLitersPer100Km && (
        <Alert severity="info" icon={false} sx={{ mb: 1 }}>
          {t("fleet.field.average")}: {formatAmount(fuel.data.averageLitersPer100Km)} L/100 km
        </Alert>
      )}
      {fuel.data && (
        <DataTable
          rows={fuel.data.rows}
          rowKey={(row) => row.expenseId}
          columns={[
            { header: t("finance.field.date"), render: (r) => formatDate(r.date) },
            {
              header: t("fleet.field.odometerKm"),
              align: "right",
              render: (r) => formatAmount(r.odometerKm),
            },
            {
              header: t("fleet.field.liters"),
              align: "right",
              render: (r) => formatAmount(r.liters),
            },
            {
              header: "L/100 km",
              align: "right",
              render: (r) => (r.litersPer100Km ? formatAmount(r.litersPer100Km) : ""),
            },
            {
              header: t("finance.field.status"),
              render: (r) =>
                r.anomaly && (
                  <Chip size="small" color="warning" label={t("fleet.status.anomaly")} />
                ),
            },
          ]}
        />
      )}
    </Box>
  );
}
