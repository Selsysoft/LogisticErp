import { Button, Chip, Link, MenuItem, Paper, Stack, TextField } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiRequest } from "../../api/client";
import { TOKENS } from "../../theme";
import { orNull } from "../crm/common";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatAmount,
  QueryState,
  SectionHeader,
  useBranchOptions,
  useCan,
  usePaging,
} from "../finance/common";
import { Vehicle } from "./types";
import {
  BODY_TYPES,
  useCarrierOptions,
  useTrackingProviders,
  useVehicleList,
  VEHICLE_KINDS,
  VEHICLE_OWNERSHIPS,
  VEHICLE_STATUS_COLORS,
  VEHICLE_STATUSES,
} from "./vehicleApi";

/** Kutu (05 §5): beyaz zemin, gölge, renkli üst çizgi. */
export function FleetBox({
  tone = "default",
  children,
}: {
  tone?: keyof typeof TOKENS.box.topLine;
  children: ReactNode;
}) {
  return (
    <Paper
      sx={{
        p: 2,
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine[tone]}`,
      }}
    >
      {children}
    </Paper>
  );
}

export function VehicleStatusChip({ status }: { status: string }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      color={VEHICLE_STATUS_COLORS[status] ?? "default"}
      label={t(`fleet.vehicleStatus.${status}`)}
    />
  );
}

/**
 * Araç formu alanları. Takip sağlayıcısı listesi boşsa cihaz alanları hiç gösterilmez (2.3).
 * Piyasa aracı alanları (2.8) her zaman görünür; taşeron olmayan araçta gönderilmez.
 */
export function useVehicleFields(vehicle?: Vehicle): { fields: FieldDef[]; ready: boolean } {
  const { t } = useTranslation();
  const { optionsFor } = useBranchOptions();
  const providerQuery = useTrackingProviders();
  const carrierQuery = useCarrierOptions();
  // Form alanları açılışta sabitlenir (react-hook-form varsayılanları): seçenekler gelmeden açılmaz.
  const ready = !providerQuery.isPending && !carrierQuery.isPending;
  const providers = providerQuery.data ?? [];
  const carriers = carrierQuery.data ?? [];
  const providerId =
    vehicle?.trackingProviderId && providers.some((p) => p.id === vehicle.trackingProviderId)
      ? vehicle.trackingProviderId
      : "";
  const carrierOptions = carriers.map((c) => ({ value: c.id, label: c.label }));
  if (vehicle?.carrierAccountId && !carriers.some((c) => c.id === vehicle.carrierAccountId)) {
    carrierOptions.push({ value: vehicle.carrierAccountId, label: "—" });
  }
  const field = (name: string, value: string | null | undefined, helperText?: string) => ({
    name,
    label: t(`fleet.vehicleField.${name}`),
    defaultValue: value ?? "",
    helperText,
  });
  const fields: FieldDef[] = [
    {
      name: "plate",
      label: t("fleet.field.plate"),
      required: true,
      defaultValue: vehicle?.plate ?? "",
    },
    {
      name: "kind",
      label: t("fleet.field.kind"),
      type: "select",
      required: true,
      defaultValue: vehicle?.kind ?? "TRACTOR",
      options: VEHICLE_KINDS.map((value) => ({ value, label: t(`fleet.vehicleKind.${value}`) })),
    },
    { name: "brand", label: t("fleet.field.brand"), defaultValue: vehicle?.brand ?? "" },
    { name: "model", label: t("fleet.field.model"), defaultValue: vehicle?.model ?? "" },
    {
      name: "modelYear",
      label: t("fleet.field.modelYear"),
      defaultValue: vehicle?.modelYear?.toString() ?? "",
    },
    {
      name: "capacityTon",
      label: t("fleet.field.capacityTon"),
      type: "amount",
      defaultValue: vehicle?.capacityTon?.toString() ?? "",
    },
    {
      name: "capacityM3",
      label: t("fleet.field.capacityM3"),
      type: "amount",
      defaultValue: vehicle?.capacityM3?.toString() ?? "",
    },
    {
      name: "capacityPallet",
      label: t("fleet.field.capacityPallet"),
      defaultValue: vehicle?.capacityPallet?.toString() ?? "",
    },
    { name: "fuelType", label: t("fleet.field.fuelType"), defaultValue: vehicle?.fuelType ?? "" },
    {
      name: "bodyType",
      label: t("fleet.vehicleField.bodyType"),
      type: "select",
      defaultValue: vehicle?.bodyType ?? "",
      options: BODY_TYPES.map((value) => ({ value, label: t(`fleet.bodyType.${value}`) })),
    },
    {
      name: "refrigerated",
      label: t("fleet.vehicleField.refrigerated"),
      type: "checkbox",
      defaultValue: vehicle?.refrigerated ?? false,
    },
    {
      name: "ownership",
      label: t("fleet.field.ownership"),
      type: "select",
      required: true,
      defaultValue: vehicle?.ownership ?? "OWNED",
      options: VEHICLE_OWNERSHIPS.map((value) => ({
        value,
        label: t(`fleet.ownership.${value}`),
      })),
    },
    {
      name: "status",
      label: t("finance.field.status"),
      type: "select",
      required: true,
      defaultValue: vehicle?.status ?? "ACTIVE",
      options: VEHICLE_STATUSES.map((value) => ({
        value,
        label: t(`fleet.vehicleStatus.${value}`),
      })),
    },
    {
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      defaultValue: vehicle?.branchId ?? "",
      options: optionsFor(vehicle?.branchId),
    },
    ...(providers.length > 0
      ? [
          {
            name: "trackingProviderId",
            label: t("fleet.vehicleField.trackingProvider"),
            type: "select" as const,
            defaultValue: providerId,
            options: providers.map((p) => ({ value: p.id, label: p.name })),
          },
          field(
            "trackingDeviceSerial",
            providerId ? vehicle?.trackingDeviceSerial : "",
            t("fleet.vehicleCard.serialHint"),
          ),
        ]
      : []),
    field("chassisNo", vehicle?.chassisNo),
    field("engineNo", vehicle?.engineNo),
    field("registrationSerial", vehicle?.registrationSerial),
    { ...field("registrationDate", vehicle?.registrationDate), type: "date" },
    field("description", vehicle?.description),
    {
      name: "carrierAccountId",
      label: t("fleet.vehicleField.carrierAccount"),
      type: "select",
      defaultValue: vehicle?.carrierAccountId ?? "",
      options: carrierOptions,
      helperText: t("fleet.vehicleCard.marketHint"),
    },
    field("marketDriverName", vehicle?.marketDriverName, t("fleet.vehicleCard.marketHint")),
    field("marketDriverPhone", vehicle?.marketDriverPhone, t("fleet.vehicleCard.marketHint")),
  ];
  return { fields, ready };
}

/**
 * PUT tam değiştirmedir: kart alanları her kayıtta gönderilir (2.3–2.5, 2.8). Taşeron olmayan araçta
 * piyasa alanları boş gider (sunucu 422 MARKET_VEHICLE_FIELDS_INVALID vermesin).
 */
export function vehiclePayload(values: Record<string, string>, flags: Record<string, boolean>) {
  const market = values.ownership === "SUBCONTRACTED";
  const providerId = orNull(values.trackingProviderId);
  return {
    plate: values.plate,
    kind: values.kind,
    brand: orNull(values.brand),
    model: orNull(values.model),
    modelYear: orNull(values.modelYear),
    capacityTon: orNull(values.capacityTon),
    capacityM3: orNull(values.capacityM3),
    capacityPallet: orNull(values.capacityPallet),
    fuelType: orNull(values.fuelType),
    ownership: values.ownership,
    status: values.status,
    branchId: orNull(values.branchId),
    trackingProviderId: providerId,
    trackingDeviceSerial: orNull(values.trackingDeviceSerial),
    chassisNo: orNull(values.chassisNo),
    engineNo: orNull(values.engineNo),
    registrationSerial: orNull(values.registrationSerial),
    registrationDate: orNull(values.registrationDate),
    bodyType: orNull(values.bodyType),
    refrigerated: flags.refrigerated === true,
    description: orNull(values.description),
    carrierAccountId: market ? orNull(values.carrierAccountId) : null,
    marketDriverName: market ? orNull(values.marketDriverName) : null,
    marketDriverPhone: market ? orNull(values.marketDriverPhone) : null,
  };
}

export function VehiclesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const paging = usePaging();
  const [search, setSearch] = useState("");
  const [kind, setKind] = useState("");
  const [status, setStatus] = useState("");
  const [adding, setAdding] = useState(false);
  const { fields, ready } = useVehicleFields();

  const vehicles = useVehicleList({
    search,
    kind,
    status,
    page: paging.page,
    size: paging.size,
  });
  const filterSelect = (
    id: string,
    label: string,
    value: string,
    onChange: (value: string) => void,
    options: { value: string; label: string }[],
  ) => (
    <TextField
      id={id}
      select
      size="small"
      label={label}
      value={value}
      sx={{ minWidth: 160 }}
      onChange={(event) => {
        onChange(event.target.value);
        paging.setPage(0);
      }}
    >
      <MenuItem value="">{t("fleet.vehicleCard.all")}</MenuItem>
      {options.map((option) => (
        <MenuItem key={option.value} value={option.value}>
          {option.label}
        </MenuItem>
      ))}
    </TextField>
  );

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("fleet.tabs.vehicles")}>
        {canEdit && (
          <Button component={RouterLink} to="/fleet/vehicles/import" variant="outlined">
            {t("fleet.bulkImport.link")}
          </Button>
        )}
        {canEdit && (
          <Button variant="contained" disabled={!ready} onClick={() => setAdding(true)}>
            {t("fleet.action.newVehicle")}
          </Button>
        )}
      </SectionHeader>
      <FleetBox>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <TextField
            id="vehicle-search"
            size="small"
            label={t("finance.field.search")}
            value={search}
            onChange={(event) => {
              setSearch(event.target.value);
              paging.setPage(0);
            }}
          />
          {filterSelect(
            "vehicle-kind-filter",
            t("fleet.vehicleCard.filterKind"),
            kind,
            setKind,
            VEHICLE_KINDS.map((value) => ({ value, label: t(`fleet.vehicleKind.${value}`) })),
          )}
          {filterSelect(
            "vehicle-status-filter",
            t("fleet.vehicleCard.filterStatus"),
            status,
            setStatus,
            VEHICLE_STATUSES.map((value) => ({
              value,
              label: t(`fleet.vehicleStatus.${value}`),
            })),
          )}
        </Stack>
      </FleetBox>
      <FleetBox tone="primary">
        <QueryState isPending={vehicles.isPending} error={vehicles.error} />
        {vehicles.data && (
          <DataTable
            rows={vehicles.data.content}
            rowKey={(row) => row.id}
            columns={[
              {
                header: t("fleet.field.plate"),
                render: (r) => (
                  <Link component={RouterLink} to={`/fleet/vehicles/${r.id}`}>
                    {r.plate}
                  </Link>
                ),
              },
              { header: t("fleet.field.kind"), render: (r) => t(`fleet.vehicleKind.${r.kind}`) },
              {
                header: t("fleet.field.brand"),
                render: (r) => [r.brand, r.model].filter(Boolean).join(" "),
              },
              {
                header: t("fleet.field.ownership"),
                render: (r) => t(`fleet.ownership.${r.ownership}`),
              },
              {
                header: t("finance.field.status"),
                render: (r) => <VehicleStatusChip status={r.status} />,
              },
              {
                header: t("fleet.field.capacityTon"),
                align: "right",
                render: (r) => (r.capacityTon ? formatAmount(r.capacityTon) : ""),
              },
              {
                header: t("fleet.field.odometerKm"),
                align: "right",
                render: (r) => (r.odometerKm ? formatAmount(r.odometerKm) : ""),
              },
            ]}
            pagination={{
              count: vehicles.data.totalElements,
              page: paging.page,
              size: paging.size,
              onPage: paging.setPage,
              onSize: paging.setSize,
            }}
          />
        )}
      </FleetBox>
      {adding && (
        <FormDialog
          title={t("fleet.action.newVehicle")}
          fields={fields}
          onClose={() => setAdding(false)}
          onSubmit={(values, flags) =>
            apiRequest("POST", "/fleet/vehicles", vehiclePayload(values, flags))
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </Stack>
  );
}
