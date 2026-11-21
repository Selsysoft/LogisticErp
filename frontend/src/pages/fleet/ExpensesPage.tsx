import { Button } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  today,
  useBranches,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { EXPENSE_KINDS, ExpenseDialog } from "./ExpenseDialog";
import { Vehicle, VehicleExpense } from "./types";

const SEARCH_KEY = "ara";

/** Liste satırı: yanıt iş yerini de taşır (FleetDtos.VehicleExpenseResponse). */
type ExpenseRow = VehicleExpense & { branchId?: string | null };

/**
 * Araç masrafı listesi süzgeci: tür, plaka, iş yeri, tarih, arama. ≤ 200 kayıtta istemcide (P4-UI1a);
 * fazlasında aynı parametreler `/fleet/expenses` ucuna gider ve tablo sunucu sayfalıdır.
 */
function useExpenseFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: { field: "kind", urlKey: "tur", apiParam: "kind", label: t("fleet.field.kind") },
    cards: [
      { field: "vehicle", urlKey: "plaka", apiParam: "vehicleId", label: t("fleet.field.plate") },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
    ],
    dateRange: {
      label: t("finance.field.date"),
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

export function ExpensesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const branches = useBranches();
  const [adding, setAdding] = useState<string | null>(null);

  const vehicles = useQuery({
    queryKey: ["fleet", "vehicles", "options"],
    queryFn: () => apiGet<Page<Vehicle>>("/fleet/vehicles?size=200&sort=plate"),
    select: (page) => page.content,
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const reverse = useMutation({
    mutationFn: (id: string) =>
      apiRequest("POST", `/fleet/expenses/${id}/reverse`, { date: today() }),
    onSuccess: refresh,
  });
  const plate = (id: string) => vehicles.data?.find((v) => v.id === id)?.plate ?? "—";
  const config = useExpenseFilter();
  const accessors: ClientFacetAccessors<ExpenseRow> = {
    fields: {
      kind: {
        value: (r) => r.kind,
        label: (v) => t(`fleet.expenseKind.${v}`),
        options: EXPENSE_KINDS,
      },
      vehicle: { value: (r) => r.vehicleId, label: plate },
      branch: {
        value: (r) => r.branchId,
        label: (v) => branches.data?.find((b) => b.id === v)?.name ?? "—",
      },
    },
    date: (r) => r.expenseDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${plate(r.vehicleId)} ${r.description ?? ""} ${r.station ?? ""}`,
    },
  };
  const list = useHybridList({
    queryKey: ["fleet", "expenses"],
    fetchPage: (query) => apiGet<Page<ExpenseRow>>(`/fleet/expenses?${query}`),
    sort: "expenseDate,desc",
    config,
    accessors,
  });

  return (
    <>
      <SectionHeader title={t("fleet.tabs.expenses")}>
        <UrlSearchField id="masraf-ara" urlKey={SEARCH_KEY} label={t("finance.field.search")} />
        {canEdit &&
          EXPENSE_KINDS.map((value) => (
            <Button key={value} variant="outlined" onClick={() => setAdding(value)}>
              {t(`fleet.expenseKind.${value}`)}
            </Button>
          ))}
      </SectionHeader>
      <FacetFilterBar id="masraf-suzgec" config={config} client={list.state} />
      {reverse.isError && <ErrorState error={reverse.error} />}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          columns={[
            { header: t("finance.field.date"), render: (r) => formatDate(r.expenseDate) },
            { header: t("fleet.field.plate"), render: (r) => plate(r.vehicleId) },
            { header: t("fleet.field.kind"), render: (r) => t(`fleet.expenseKind.${r.kind}`) },
            { header: t("finance.field.description"), render: (r) => r.description },
            {
              header: t("fleet.field.odometerKm"),
              align: "right",
              render: (r) => (r.odometerKm ? formatAmount(r.odometerKm) : ""),
            },
            {
              header: t("finance.field.amount"),
              align: "right",
              render: (r) => formatMoney(r.money),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit && (
                  <Button
                    size="small"
                    color="error"
                    disabled={reverse.isPending}
                    onClick={() => reverse.mutate(r.id)}
                  >
                    {t("finance.action.reverse")}
                  </Button>
                ),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {adding && vehicles.data && (
        <ExpenseDialog
          kind={adding}
          vehicles={vehicles.data}
          onClose={() => setAdding(null)}
          onSaved={() => {
            setAdding(null);
            void refresh();
          }}
        />
      )}
    </>
  );
}
