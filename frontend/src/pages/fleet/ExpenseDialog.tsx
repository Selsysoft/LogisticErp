import { Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useRef } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { useDriverOptions } from "../../components/costs/costsApi";
import { orNull } from "../crm/common";
import { DailyRateNotice } from "../finance/DailyRateNotice";
import { companyOfBranch, fundsOfCompany } from "../finance/branchOptions";
import {
  DialogQueryFallback,
  FieldDef,
  formatDate,
  FormDialog,
  SubmitCancelled,
  today,
  useBranchOptions,
  useCan,
  useConfirm,
  useCurrencies,
} from "../finance/common";
import type { ShipmentListResponse } from "../operations/types";
import { stationLabel, useStationOptions } from "./fuel/fuelApi";
import { TankWarning } from "./fuel/TankWarning";
import type { AssetAssignment } from "./assets/assetApi";
import { VehicleAssetHistoryWarning } from "./assets/VehicleAssetHistoryWarning";
import { FUEL_COUNTRIES } from "./personnelTypes";
import { FleetOptions, Vehicle } from "./types";

/** Operasyon & bakım masrafı türleri (tüketim ve hizmet giderleri). */
export const OPERATIONAL_EXPENSE_KINDS = [
  "FUEL",
  "ADBLUE",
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
  "OTHER",
] as const;

/** Demirbaş / ekipman alımı (aynı işlemde araca zimmetlenebilir). */
export const ASSET_EXPENSE_KINDS = ["EQUIPMENT"] as const;

/** Araç masrafı türleri (`ExpenseKind`). */
export const ALL_EXPENSE_KINDS = [...OPERATIONAL_EXPENSE_KINDS, ...ASSET_EXPENSE_KINDS] as const;

const ASSET_ELIGIBLE_KINDS = new Set<string>(["EQUIPMENT", "SPARE_PART", "TIRE", "OTHER"]);

/**
 * Eski (P4b-B3 öncesi) dört tür: araç kartındaki tür düğmeleri (`VehicleSections`, `fleet.expenseKind`
 * etiketleri) bunu kullanır; yeni türler `/fleet/expenses` "Gider ekle" menüsündedir.
 */
export const EXPENSE_KINDS = ["FUEL", "MAINTENANCE", "REPAIR", "TIRE", "EQUIPMENT"];

export const EXPENSE_PAYERS = ["SUPPLIER", "FUND", "DRIVER"] as const;
/** Yakıt girişinde ödeme şekli: UTTS yalnız tüketim kaydıdır (cari/kasa yok). */
export const FUEL_PAYERS = ["SUPPLIER", "FUND", "DRIVER", "UTTS"] as const;

const C = "costs.expense";

/** Kayıttan sonra pay penceresi istenirse oluşan masraf. */
export type CreatedExpense = {
  id: string;
  label: string;
};

interface CurrentAssignment {
  driverId: string | null;
  driverName: string | null;
}

/** O günkü araç–sürücü eşlemesinden öneri (`GET /fleet/vehicles/{id}/current-assignment`). */
function DriverSuggestion({
  vehicleId,
  date,
  driverId,
}: {
  vehicleId: string;
  date: string;
  driverId: string;
}) {
  const { t } = useTranslation();
  const assignment = useQuery({
    queryKey: ["fleet", "current-assignment", vehicleId, date],
    queryFn: () =>
      apiGet<CurrentAssignment>(
        `/fleet/vehicles/${vehicleId}/current-assignment${date ? `?date=${date}` : ""}`,
      ),
    enabled: vehicleId !== "",
  });
  const data = assignment.data;
  if (!data?.driverId || data.driverId === driverId) return null;
  return (
    <Typography variant="caption" color="text.secondary" role="status" data-testid="surucu-oneri">
      {t(`${C}.suggestion`, { date: formatDate(date || today()), name: data.driverName ?? "—" })}
    </Typography>
  );
}

/**
 * Araç masrafı girişi (P4b-F4, B3): araç + sürücü + sefer + kim ödedi + fiş no tek kayıtta. Sürücü
 * ödediyse sürücü carisine alacak yazılır (kasa hareketi yok); sefer seçilirse aynı işlemde sefer
 * giderine bağlanır. Aynı fiş (409 DUPLICATE_RECEIPT) onayla ikinci kez kaydedilebilir. Yakıtta litre
 * ve km, bakımda sonraki vade, lastikte konum sorulur. Paylaştırma kayıttan sonra pay penceresindedir.
 */
export function ExpenseDialog({
  kind,
  vehicles,
  initial = {},
  onClose,
  onSaved,
}: {
  kind: string;
  vehicles: Pick<Vehicle, "id" | "plate">[];
  initial?: {
    vehicleId?: string;
    driverId?: string;
    shipmentId?: string;
    supplierAccountId?: string;
    paidBy?: "SUPPLIER" | "FUND" | "DRIVER" | "UTTS";
    currency?: string;
    branchId?: string;
    assignAsAsset?: boolean;
    assetName?: string;
    assetCategory?: string;
    description?: string;
  };
  onClose: () => void;
  /** `split` işaretliyse oluşan masrafla çağrılır (pay penceresi açılır). */
  onSaved: (split: CreatedExpense | null) => void;
}) {
  const { t } = useTranslation();
  const { branches, optionsFor } = useBranchOptions();
  const currencies = useCurrencies();
  const canShipment = useCan("SHIPMENT_VIEW");
  const confirm = useConfirm({
    title: t(`${C}.duplicateTitle`),
    confirm: t(`${C}.duplicateConfirm`),
    cancel: t("common.cancel"),
  });
  const confirmAsset = useConfirm({
    title: t(`${C}.duplicateAssetConfirmTitle`),
    confirm: t(`${C}.duplicateAssetConfirmAction`),
    cancel: t("common.cancel"),
  });
  const created = useRef<CreatedExpense | null>(null);
  const options = useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
  const drivers = useDriverOptions();
  const stations = useStationOptions(kind === "FUEL");
  const shipments = useQuery({
    queryKey: ["shipment", "shipments", "expense-options"],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        "/shipment/shipments?statusGroup=NOT_DELIVERED&statusGroup=DELIVERED&size=200&sort=plannedPickup,desc",
      ),
    select: (page) => page.content.filter((row) => row.status !== "CANCELLED"),
    enabled: canShipment,
  });

  const setupError =
    branches.error ??
    currencies.error ??
    options.error ??
    drivers.error ??
    stations.error ??
    shipments.error;
  if (!branches.isSuccess || !currencies.isSuccess || !options.isSuccess) {
    return (
      <DialogQueryFallback
        title={t(`${C}.add`)}
        isPending={!setupError && (branches.isPending || currencies.isPending || options.isPending)}
        error={setupError}
        onClose={onClose}
      />
    );
  }
  const plateOf = (vehicleId: string) => vehicles.find((v) => v.id === vehicleId)?.plate ?? "";
  const initialVehicle = initial.vehicleId ?? (vehicles.length === 1 ? vehicles[0].id : "");

  const fields: FieldDef[] = [
    {
      name: "vehicleId",
      searchable: true,
      label: t("fleet.field.vehicle"),
      type: "select",
      required: true,
      defaultValue: initialVehicle,
      options: vehicles.map((vehicle) => ({ value: vehicle.id, label: vehicle.plate })),
    },
    {
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      required: true,
      defaultValue: initial.branchId ?? "",
      options: optionsFor(),
    },
    {
      name: "date",
      label: t("finance.field.date"),
      type: "date",
      required: true,
      defaultValue: today(),
    },
    { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
    {
      name: "currency",
      label: t("finance.field.currency"),
      type: "select",
      required: true,
      defaultValue: initial.currency ?? "TRY",
      options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
    },
    {
      name: "vatRate",
      label: t(`${C}.vatRate`),
      type: "amount",
      helperText: t(`${C}.vatRateHint`),
    },
    { name: "receiptNo", label: t(`${C}.receiptNo`) },
    {
      name: "paidBy",
      label: t(`${C}.paidBy`),
      type: "select",
      required: true,
      defaultValue: initial.paidBy ?? (initial.driverId ? "DRIVER" : "SUPPLIER"),
      helperText: t(`${C}.paidByHint`),
      options:
        kind === "FUEL"
          ? FUEL_PAYERS.map((value) => ({ value, label: t(`fuel.paidBy.${value}`) }))
          : EXPENSE_PAYERS.map((value) => ({ value, label: t(`costs.paidBy.${value}`) })),
    },
    {
      name: "supplierAccountId",
      label: t("fleet.field.supplier"),
      type: "select",
      defaultValue: initial.supplierAccountId ?? "",
      visibleWhen: (values) => values.paidBy === "SUPPLIER",
      optionsFrom: (values) =>
        values.paidBy === "SUPPLIER"
          ? options.data.suppliers.map((supplier) => ({
              value: supplier.id,
              label: supplier.label,
            }))
          : [],
    },
    {
      name: "fundAccountId",
      label: t("finance.field.fund"),
      type: "select",
      visibleWhen: (values) => values.paidBy === "FUND",
      // Yalnız seçili iş yerinin şirketinin fonları (başka şirketin fonu 422 COMPANY_MISMATCH).
      optionsFrom: (values) =>
        values.paidBy === "FUND"
          ? fundsOfCompany(
              options.data.funds,
              companyOfBranch(branches.data, String(values.branchId ?? "")),
            ).map((fund) => ({ value: fund.id, label: `${fund.label} (${fund.currency})` }))
          : [],
    },
    {
      name: "driverId",
      searchable: true,
      label: t(`${C}.driver`),
      type: "select",
      defaultValue: initial.driverId ?? "",
      helperText: t(`${C}.driverHint`),
      options: (drivers.data ?? []).map((driver) => ({
        value: driver.id,
        label: `${driver.fullName} (${driver.code})`,
      })),
    },
  ];
  if (canShipment) {
    fields.push({
      name: "shipmentId",
      label: t(`${C}.shipment`),
      type: "select",
      defaultValue: initial.shipmentId ?? "",
      helperText: t(`${C}.shipmentHint`),
      // Araç seçiliyse önce o aracın seferleri; eşleşme yoksa tüm açık seferler.
      optionsFrom: (values) => {
        const all = shipments.data ?? [];
        const plate = plateOf(String(values.vehicleId ?? ""));
        const own = plate ? all.filter((row) => row.vehiclePlates?.includes(plate)) : [];
        return (own.length > 0 ? own : all).map((row) => ({
          value: row.id,
          label: `${row.number} · ${row.origin} → ${row.destination}`,
        }));
      },
    });
  }
  fields.push({
    name: "odometerKm",
    label: t("fleet.field.odometerKm"),
    type: "amount",
    required: kind === "FUEL",
  });
  if (kind === "FUEL") {
    fields.push(
      { name: "liters", label: t("fleet.field.liters"), type: "amount", required: true },
      {
        name: "fuelStationId",
        label: t("fuel.field.station"),
        type: "select",
        helperText: t("fuel.field.stationHint"),
        options: (stations.data ?? []).map((station) => ({
          value: station.id,
          label: stationLabel(station),
        })),
      },
      { name: "station", label: t("fleet.field.station") },
      {
        name: "country",
        label: t("fuel.field.country"),
        type: "select",
        helperText: t("fuel.field.countryHint"),
        options: FUEL_COUNTRIES.map((code) => ({
          value: code,
          label: t(`fleet.personnel.country.${code}`),
        })),
      },
      {
        name: "partialFill",
        label: t("fuel.field.partialFill"),
        type: "checkbox",
        helperText: t("fuel.field.partialFillHint"),
      },
    );
  }
  if (kind === "TIRE") {
    fields.push({ name: "tirePosition", label: t("fleet.field.tirePosition") });
  }
  if (kind === "MAINTENANCE") {
    fields.push(
      { name: "nextDueDate", label: t("fleet.field.nextDueDate"), type: "date" },
      { name: "nextDueKm", label: t("fleet.field.nextDueKm"), type: "amount" },
    );
  }
  const assetEligible = ASSET_ELIGIBLE_KINDS.has(kind) || initial.assignAsAsset === true;
  if (assetEligible) {
    fields.push(
      {
        name: "assignAsAsset",
        label: t(`${C}.assignAsAsset`),
        type: "checkbox",
        defaultValue: initial.assignAsAsset ?? kind === "EQUIPMENT",
        helperText: t(`${C}.assignAsAssetHint`),
      },
      {
        name: "assetName",
        label: t(`${C}.assetName`),
        defaultValue: initial.assetName ?? "",
        helperText: t(`${C}.assetNameHint`),
        visibleWhen: (values) => values.assignAsAsset === true,
      },
      {
        name: "assetCategory",
        label: t(`${C}.assetCategory`),
        defaultValue: initial.assetCategory ?? "Araç ekipmanı",
        helperText: t(`${C}.assetCategoryHint`),
        visibleWhen: (values) => values.assignAsAsset === true,
      },
      {
        name: "assetQuantity",
        label: t(`${C}.assetQuantity`),
        type: "amount",
        defaultValue: "1",
        visibleWhen: (values) => values.assignAsAsset === true,
      },
      {
        name: "assetSerialNo",
        label: t(`${C}.assetSerialNo`),
        visibleWhen: (values) => values.assignAsAsset === true,
      },
      {
        name: "assetEndDate",
        label: t(`${C}.assetEndDate`),
        type: "date",
        helperText: t(`${C}.assetEndDateHint`),
        visibleWhen: (values) => values.assignAsAsset === true,
      },
    );
  }
  fields.push(
    {
      name: "description",
      label: t("finance.field.description"),
      defaultValue: initial.description ?? "",
    },
    {
      name: "exchangeRate",
      label: t("finance.field.rate"),
      type: "amount",
      helperText: t("finance.field.rateHint"),
    },
    {
      name: "split",
      label: t("costs.share.splitAfter"),
      type: "checkbox",
      helperText: t("costs.share.splitAfterHelp"),
    },
  );

  const post = (
    values: Record<string, string>,
    flags: Record<string, boolean>,
    allowDuplicate: boolean,
  ) =>
    apiRequest<{ id: string }>("POST", `/fleet/vehicles/${values.vehicleId}/expenses`, {
      kind,
      date: values.date,
      branchId: values.branchId,
      money: { amount: values.amount, currency: values.currency },
      paidBy: values.paidBy,
      supplierAccountId: values.paidBy === "SUPPLIER" ? orNull(values.supplierAccountId) : null,
      fundAccountId: values.paidBy === "FUND" ? orNull(values.fundAccountId) : null,
      driverId: orNull(values.driverId),
      shipmentId: orNull(values.shipmentId),
      receiptNo: orNull(values.receiptNo),
      vatRate: orNull(values.vatRate),
      odometerKm: orNull(values.odometerKm),
      liters: orNull(values.liters),
      station: values.fuelStationId ? null : orNull(values.station),
      fuelStationId: orNull(values.fuelStationId),
      country: kind === "FUEL" ? orNull(values.country) : null,
      partialFill: kind === "FUEL" ? flags.partialFill === true : undefined,
      tirePosition: orNull(values.tirePosition),
      nextDueDate: orNull(values.nextDueDate),
      nextDueKm: orNull(values.nextDueKm),
      description: orNull(values.description),
      exchangeRate: orNull(values.exchangeRate),
      allowDuplicate: allowDuplicate || undefined,
      assignAsAsset: assetEligible ? flags.assignAsAsset === true : undefined,
      assetName: flags.assignAsAsset ? orNull(values.assetName) : null,
      assetCategory: flags.assignAsAsset ? orNull(values.assetCategory) : null,
      assetSerialNo: flags.assignAsAsset ? orNull(values.assetSerialNo) : null,
      assetQuantity:
        flags.assignAsAsset && values.assetQuantity
          ? Number.parseInt(values.assetQuantity, 10) || 1
          : null,
      assetEndDate: flags.assignAsAsset ? orNull(values.assetEndDate) : null,
    });

  return (
    <>
      <FormDialog
        title={t(`${C}.title`, { kind: t(`costs.expenseKind.${kind}`) })}
        fields={fields}
        onClose={onClose}
        notice={(values) => (
          <>
            <DriverSuggestion
              vehicleId={String(values.vehicleId ?? "")}
              date={String(values.date ?? "")}
              driverId={String(values.driverId ?? "")}
            />
            {kind === "FUEL" && (
              <TankWarning
                vehicleId={String(values.vehicleId ?? "")}
                liters={String(values.liters ?? "")}
              />
            )}
            {kind === "FUEL" && values.paidBy === "UTTS" && (
              <Typography variant="caption" color="text.secondary">
                {t("fuel.uttsHint")}
              </Typography>
            )}
            {assetEligible && values.assignAsAsset === true && (
              <VehicleAssetHistoryWarning
                vehicleId={String(values.vehicleId ?? "")}
                assetName={String(values.assetName || values.description || "")}
              />
            )}
            <DailyRateNotice
              date={String(values.date ?? "")}
              currency={String(values.currency ?? "")}
              amount={String(values.amount ?? "")}
              enteredRate={String(values.exchangeRate ?? "")}
            />
          </>
        )}
        onSubmit={async (values, flags) => {
          if (values.paidBy === "DRIVER" && !values.driverId) {
            throw new Error(t(`${C}.driverRequired`));
          }
          const stationAccount = stations.data?.find(
            (station) => station.id === values.fuelStationId,
          )?.accountId;
          if (values.paidBy === "SUPPLIER" && !values.supplierAccountId && !stationAccount) {
            throw new Error(t(`${C}.supplierRequired`));
          }
          if (values.paidBy === "FUND" && !values.fundAccountId) {
            throw new Error(t(`${C}.fundRequired`));
          }
          if (
            assetEligible &&
            flags.assignAsAsset === true &&
            !values.assetName?.trim() &&
            !values.description?.trim()
          ) {
            throw new Error(t(`${C}.assetNameRequired`));
          }
          if (assetEligible && flags.assignAsAsset === true && values.vehicleId) {
            const checkName = (values.assetName || values.description || "").trim();
            if (checkName.length >= 2) {
              const previous = await apiGet<AssetAssignment[]>(
                `/fleet/assets/vehicle-history?vehicleId=${encodeURIComponent(values.vehicleId)}&name=${encodeURIComponent(checkName)}`,
              ).catch(() => [] as AssetAssignment[]);
              if (previous.length > 0) {
                const latest = previous[0];
                const ok = await confirmAsset.ask(
                  t(`${C}.duplicateAssetConfirmBody`, {
                    name: checkName,
                    date: formatDate(latest.assignedOn),
                    assignee: latest.driverName ?? t(`${C}.duplicateAssetNoDriver`),
                  }),
                );
                if (!ok) throw new SubmitCancelled();
              }
            }
          }
          let result: { id: string };
          try {
            result = await post(values, flags, false);
          } catch (error) {
            if (!(error instanceof ApiError) || error.body.code !== "DUPLICATE_RECEIPT") {
              throw error;
            }
            const ok = await confirm.ask(t(`${C}.duplicateBody`));
            if (!ok) throw new SubmitCancelled();
            result = await post(values, flags, true);
          }
          created.current = flags.split
            ? {
                id: result.id,
                label: `${plateOf(values.vehicleId)} · ${t(`costs.expenseKind.${kind}`)}`,
              }
            : null;
          return result;
        }}
        onSaved={() => onSaved(created.current)}
      />
      {confirm.dialog}
      {confirmAsset.dialog}
    </>
  );
}
