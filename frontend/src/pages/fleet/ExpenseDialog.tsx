import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { orNull } from "../crm/common";
import { companyOfBranch, fundsOfCompany } from "../finance/branchOptions";
import { FieldDef, FormDialog, today, useBranchOptions, useCurrencies } from "../finance/common";
import { useShipmentOptions } from "../operations/common";
import { rebillBody, rebillFields } from "../operations/rebill";
import { FleetOptions } from "./types";

export const EXPENSE_KINDS = ["FUEL", "MAINTENANCE", "REPAIR", "TIRE"];

/** Yakıtta litre ve km, bakımda sonraki vade, lastikte konum sorulur. */
export function ExpenseDialog({
  kind,
  vehicles,
  onClose,
  onSaved,
}: {
  kind: string;
  vehicles: { id: string; plate: string }[];
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const { branches, optionsFor } = useBranchOptions();
  const currencies = useCurrencies();
  const options = useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
  // P4-UI2b (1.40): yansıtılacak müşteri seçenekleri; sefer izni yoksa liste boş kalır.
  const shipmentOptions = useShipmentOptions();

  if (!branches.isSuccess || !currencies.isSuccess || !options.isSuccess) {
    return null;
  }

  const fields: FieldDef[] = [
    {
      name: "vehicleId",
      label: t("fleet.field.vehicle"),
      type: "select",
      required: true,
      defaultValue: vehicles.length === 1 ? vehicles[0].id : "",
      options: vehicles.map((vehicle) => ({ value: vehicle.id, label: vehicle.plate })),
    },
    {
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      required: true,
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
      defaultValue: "TRY",
      options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
    },
    {
      name: "supplierAccountId",
      label: t("fleet.field.supplier"),
      type: "select",
      helperText: t("fleet.field.targetHint"),
      options: options.data.suppliers.map((supplier) => ({
        value: supplier.id,
        label: supplier.label,
      })),
    },
    {
      name: "fundAccountId",
      label: t("finance.field.fund"),
      type: "select",
      // Yalnız seçili iş yerinin şirketinin fonları (başka şirketin fonu 422 COMPANY_MISMATCH).
      optionsFrom: (values) =>
        fundsOfCompany(
          options.data.funds,
          companyOfBranch(branches.data, String(values.branchId ?? "")),
        ).map((fund) => ({ value: fund.id, label: `${fund.label} (${fund.currency})` })),
    },
    {
      name: "odometerKm",
      label: t("fleet.field.odometerKm"),
      type: "amount",
      required: kind === "FUEL",
    },
  ];
  if (kind === "FUEL") {
    fields.push(
      { name: "liters", label: t("fleet.field.liters"), type: "amount", required: true },
      { name: "station", label: t("fleet.field.station") },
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
  fields.push(
    { name: "description", label: t("finance.field.description") },
    {
      name: "exchangeRate",
      label: t("finance.field.rate"),
      type: "amount",
      helperText: t("finance.field.rateHint"),
    },
    // Masrafın sahibi: müşteriye yansıtılacaksa müşteri zorunlu (400 REBILL_ACCOUNT_REQUIRED).
    ...rebillFields(t, shipmentOptions.data?.customers ?? [], {
      accountHint: t("operations.rebill.vehicleAccountHint"),
    }),
  );

  return (
    <FormDialog
      title={t(`fleet.expenseKind.${kind}`)}
      fields={fields}
      onClose={onClose}
      onSubmit={async (values) => {
        if (values.rebill === "CUSTOMER" && !values.rebillAccountId) {
          throw new Error(t("operations.rebill.accountRequired"));
        }
        return apiRequest("POST", `/fleet/vehicles/${values.vehicleId}/expenses`, {
          kind,
          date: values.date,
          branchId: values.branchId,
          money: { amount: values.amount, currency: values.currency },
          supplierAccountId: orNull(values.supplierAccountId),
          fundAccountId: orNull(values.fundAccountId),
          odometerKm: orNull(values.odometerKm),
          liters: orNull(values.liters),
          station: orNull(values.station),
          tirePosition: orNull(values.tirePosition),
          nextDueDate: orNull(values.nextDueDate),
          nextDueKm: orNull(values.nextDueKm),
          description: orNull(values.description),
          exchangeRate: orNull(values.exchangeRate),
          ...rebillBody(values),
        });
      }}
      onSaved={onSaved}
    />
  );
}
