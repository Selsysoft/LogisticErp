import { Chip, Paper } from "@mui/material";
import { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { activeCompanies } from "../../auth/companyStore";
import { useAuthStore } from "../../auth/authStore";
import { TOKENS } from "../../theme";
import { orNull } from "../crm/common";
import { FieldDef, useBranchOptions } from "../finance/common";
import { Vehicle } from "./types";
import {
  BODY_TYPES,
  useCarrierOptions,
  useTrackingProviders,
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
  const companies = activeCompanies(useAuthStore((state) => state.me?.companies));
  const companyOptions = (keepId?: string | null) => {
    const options = companies.map((c) => ({ value: c.id, label: c.shortName }));
    if (keepId && !companies.some((c) => c.id === keepId)) {
      options.push({ value: keepId, label: "—" });
    }
    return options;
  };
  // Paket 15 K3: soğutucu ünite dorsede ya da soğutmalı araçta girilir.
  const cooling = (values: Record<string, string | boolean>) =>
    values.kind === "TRAILER" || values.refrigerated === true;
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
      name: "tankCapacityLiters",
      label: t("fuel.field.tankCapacity"),
      type: "amount",
      defaultValue: vehicle?.tankCapacityLiters?.toString() ?? "",
      helperText: t("fuel.field.tankCapacityHint"),
    },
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
    {
      name: "registeredCompanyId",
      label: t("fleet.vehicleField.registeredCompany"),
      type: "select",
      defaultValue: vehicle?.registeredCompanyId ?? "",
      options: companyOptions(vehicle?.registeredCompanyId),
      helperText: t("fleet.vehicleCard.registeredCompanyHint"),
    },
    {
      name: "authorityCompanyId",
      label: t("fleet.vehicleField.authorityCompany"),
      type: "select",
      defaultValue: vehicle?.authorityCompanyId ?? "",
      options: companyOptions(vehicle?.authorityCompanyId),
      helperText: t("fleet.vehicleCard.authorityCompanyHint"),
    },
    field("seyirInfo", vehicle?.seyirInfo, t("fleet.vehicleCard.seyirHint")),
    { ...field("coolingUnitBrand", vehicle?.coolingUnitBrand), visibleWhen: cooling },
    { ...field("coolingUnitModel", vehicle?.coolingUnitModel), visibleWhen: cooling },
    {
      ...field("coolingUnitYear", vehicle?.coolingUnitYear?.toString()),
      type: "integer",
      visibleWhen: cooling,
    },
    { ...field("coolingUnitSerial", vehicle?.coolingUnitSerial), visibleWhen: cooling },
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
  const cooling = values.kind === "TRAILER" || flags.refrigerated === true;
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
    tankCapacityLiters: orNull(values.tankCapacityLiters),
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
    registeredCompanyId: orNull(values.registeredCompanyId),
    authorityCompanyId: orNull(values.authorityCompanyId),
    seyirInfo: orNull(values.seyirInfo),
    coolingUnitBrand: cooling ? orNull(values.coolingUnitBrand) : null,
    coolingUnitModel: cooling ? orNull(values.coolingUnitModel) : null,
    coolingUnitYear: cooling ? orNull(values.coolingUnitYear) : null,
    coolingUnitSerial: cooling ? orNull(values.coolingUnitSerial) : null,
  };
}
