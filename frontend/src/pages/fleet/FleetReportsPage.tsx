import { Alert } from "@mui/material";
import { DateField } from "../../components/DateField";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import {
  DataTable,
  formatAmount,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useCan,
} from "../finance/common";
import { VehicleCost } from "./types";

export function FleetReportsPage() {
  const { t } = useTranslation();
  const [from, setFrom] = useState(shiftDays(today(), -30));
  const [to, setTo] = useState(today());
  // P5-B1: rapor tamamen mali içeriklidir; sunucu FINANCIAL_VIEW yoksa 403 döner.
  const canFinancial = useCan("FINANCIAL_VIEW");

  const costs = useQuery({
    queryKey: ["fleet", "costs", from, to],
    queryFn: () => apiGet<VehicleCost[]>(`/fleet/reports/vehicle-costs?from=${from}&to=${to}`),
    enabled: canFinancial && !!from && !!to,
  });
  const amount = (value: number) => formatAmount(value);

  if (!canFinancial) {
    return (
      <>
        <SectionHeader title={t("fleet.sections.costReport")} />
        <Alert severity="warning">
          <strong>{t("forbidden.title")}</strong> {t("forbidden.description")}
        </Alert>
      </>
    );
  }

  return (
    <>
      <SectionHeader title={t("fleet.sections.costReport")}>
        <DateField size="small" label={t("finance.field.from")} value={from} onChange={setFrom} />
        <DateField size="small" label={t("finance.field.to")} value={to} onChange={setTo} />
      </SectionHeader>
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("fleet.sections.generalExpenseNote")}
      </Alert>
      <QueryState isPending={costs.isPending} error={costs.error} />
      {costs.data && (
        <DataTable
          rows={costs.data}
          rowKey={(row) => row.vehicleId}
          columns={[
            { header: t("fleet.field.plate"), render: (r) => r.plate },
            {
              header: t("fleet.expenseKind.FUEL"),
              align: "right",
              render: (r) => amount(r.fuelTl),
            },
            {
              // 12.8 (OK-12.8-12): VEHICLE bağlamlı genel masrafların KDV hariç TL toplamı.
              header: t("fleet.field.generalExpense"),
              align: "right",
              render: (r) => amount(r.generalExpenseTl ?? 0),
            },
            {
              header: t("fleet.expenseKind.MAINTENANCE"),
              align: "right",
              render: (r) => amount(r.maintenanceTl),
            },
            {
              header: t("fleet.expenseKind.REPAIR"),
              align: "right",
              render: (r) => amount(r.repairTl),
            },
            {
              header: t("fleet.expenseKind.TIRE"),
              align: "right",
              render: (r) => amount(r.tireTl),
            },
            {
              header: t("fleet.field.totalTl"),
              align: "right",
              render: (r) => amount(r.totalTl),
            },
            {
              header: "L/100 km",
              align: "right",
              render: (r) => (r.litersPer100Km ? amount(r.litersPer100Km) : ""),
            },
            {
              header: t("fleet.field.costPerKm"),
              align: "right",
              render: (r) => (r.costPerKmTl ? amount(r.costPerKmTl) : ""),
            },
          ]}
        />
      )}
    </>
  );
}
