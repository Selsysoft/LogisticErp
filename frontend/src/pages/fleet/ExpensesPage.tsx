import {
  Button,
  Chip,
  Divider,
  ListSubheader,
  Menu,
  MenuItem,
  Stack,
  Typography,
} from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { CostSharesDialog } from "../../components/costs/CostSharesDialog";
import { useDriverOptions } from "../../components/costs/costsApi";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { ExportButtons } from "../../components/ExportButtons";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  Column,
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  FormDialog,
  QueryState,
  SectionHeader,
  today,
  useBranches,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { useListEmpty } from "../operations/listTools";
import {
  ALL_EXPENSE_KINDS,
  ASSET_EXPENSE_KINDS,
  CreatedExpense,
  ExpenseDialog,
  OPERATIONAL_EXPENSE_KINDS,
} from "./ExpenseDialog";
import {
  type FleetExpenseItem,
  FleetExpenseItemsDialog,
  useFleetExpenseItems,
} from "./FleetExpenseItemsDialog";
import { Vehicle, VehicleExpense } from "./types";

const SEARCH_KEY = "ara";
const C = "costs.expense";

/**
 * Masraf girişi adres sözleşmesi (P4b-F2 ⋮ "Masraf gir", araç kartı): `?yeni=1` tür menüsünü açar;
 * `surucu=<id>` sürücüyü (ve sürücünün güncel aracını), `arac=<id>` aracı önceden seçer.
 */
export const NEW_KEY = "yeni";
export const DRIVER_KEY = "surucu";
export const VEHICLE_KEY = "arac";

/** Liste satırı: yanıt iş yeri ve P4b-B3 alanlarını da taşır (FleetDtos.VehicleExpenseResponse). */
type ExpenseRow = VehicleExpense & {
  branchId?: string | null;
  paidBy?: "SUPPLIER" | "FUND" | "DRIVER" | null;
  driverId?: string | null;
  receiptNo?: string | null;
  fleetAssetId?: string | null;
  fleetAssetAssignmentId?: string | null;
};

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
  const canFinancial = useCan("FINANCIAL_VIEW");
  const branches = useBranches();
  const [search, setSearch] = useSearchParams();
  const [adding, setAdding] = useState<{ kind: string; item?: FleetExpenseItem } | null>(null);
  const [managingItems, setManagingItems] = useState(false);
  // "auto": `?yeni=1` gelince tür menüsü kendiliğinden açılır; kullanıcı kapatınca "closed".
  const [menuState, setMenuState] = useState<"auto" | "open" | "closed">("auto");
  const [anchor, setAnchor] = useState<HTMLButtonElement | null>(null);
  const [reversing, setReversing] = useState<ExpenseRow | null>(null);
  const [sharing, setSharing] = useState<CreatedExpense | null>(null);
  const expenseItems = useFleetExpenseItems(true);

  const vehicles = useQuery({
    queryKey: ["fleet", "vehicles", "options"],
    queryFn: () => apiGet<Page<Vehicle>>("/fleet/vehicles?size=200&sort=plate"),
    select: (page) => page.content,
  });
  const drivers = useDriverOptions();
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const plate = (id: string) => vehicles.data?.find((v) => v.id === id)?.plate ?? "—";
  const driverName = (id: string | null | undefined) =>
    (id ? drivers.data?.find((d) => d.id === id)?.fullName : null) ?? "—";

  const wantsNew = canEdit && search.get(NEW_KEY) === "1";
  const menu =
    anchor !== null && (menuState === "open" || (menuState === "auto" && wantsNew && !adding));
  const setMenu = (open: boolean) => setMenuState(open ? "open" : "closed");
  const presetDriver = search.get(DRIVER_KEY) ?? undefined;
  const presetVehicle =
    search.get(VEHICLE_KEY) ??
    (presetDriver
      ? (drivers.data?.find((d) => d.id === presetDriver)?.currentVehicleId ?? undefined)
      : undefined);
  const clearPreset = () =>
    setSearch(
      (previous) => {
        const next = new URLSearchParams(previous);
        [NEW_KEY, DRIVER_KEY, VEHICLE_KEY].forEach((key) => next.delete(key));
        return next;
      },
      { replace: true },
    );

  const config = useExpenseFilter();
  const listEmpty = useListEmpty(config);
  const accessors: ClientFacetAccessors<ExpenseRow> = {
    fields: {
      kind: {
        value: (r) => r.kind,
        label: (v) => t(`costs.expenseKind.${v}`, { defaultValue: v }),
        options: [...ALL_EXPENSE_KINDS],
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
      of: (r) =>
        `${plate(r.vehicleId)} ${r.description ?? ""} ${r.station ?? ""} ${r.receiptNo ?? ""} ${
          r.driverId ? driverName(r.driverId) : ""
        }`,
    },
  };
  const list = useHybridList({
    queryKey: ["fleet", "expenses"],
    fetchPage: (query) => apiGet<Page<ExpenseRow>>(`/fleet/expenses?${query}`),
    sort: "expenseDate,desc",
    config,
    accessors,
  });
  const rowName = (r: ExpenseRow) =>
    `${plate(r.vehicleId)} ${formatDate(r.expenseDate)} ${t(`costs.expenseKind.${r.kind}`, {
      defaultValue: r.kind,
    })}`;
  const addLabel = t(`${C}.add`);

  return (
    <>
      <SectionHeader title={t("fleet.tabs.expenses")}>
        <UrlSearchField id="masraf-ara" urlKey={SEARCH_KEY} label={t("finance.field.search")} />
        <ExportButtons
          path="/fleet/expenses/export"
          params={filterApiParams(search, config)}
          fileBase="arac-giderleri"
        />
        {canEdit && (
          <>
            <Button variant="outlined" onClick={() => setManagingItems(true)}>
              {t("costs.expenseItems.button")}
            </Button>
            <Button
              ref={setAnchor}
              id="gider-ekle"
              variant="contained"
              aria-haspopup="menu"
              aria-expanded={menu}
              aria-controls={menu ? "gider-turu" : undefined}
              onClick={() => setMenu(true)}
            >
              {addLabel}
            </Button>
            <Menu
              id="gider-turu"
              anchorEl={anchor}
              open={menu}
              onClose={() => {
                setMenu(false);
                if (wantsNew) clearPreset();
              }}
              slotProps={{ list: { "aria-label": t(`${C}.addMenu`) } }}
            >
              <ListSubheader disableSticky>{t("costs.expenseGroup.OPERATIONAL")}</ListSubheader>
              {OPERATIONAL_EXPENSE_KINDS.map((value) => (
                <MenuItem
                  key={value}
                  onClick={() => {
                    setMenu(false);
                    setAdding({ kind: value });
                  }}
                >
                  {t(`costs.expenseKind.${value}`)}
                </MenuItem>
              ))}
              <Divider />
              <ListSubheader disableSticky>{t("costs.expenseGroup.ASSET")}</ListSubheader>
              {ASSET_EXPENSE_KINDS.map((value) => (
                <MenuItem
                  key={value}
                  onClick={() => {
                    setMenu(false);
                    setAdding({ kind: value });
                  }}
                >
                  {t(`costs.expenseKind.${value}`)}
                </MenuItem>
              ))}
              {(expenseItems.data ?? []).length > 0 && (
                <>
                  <Divider />
                  <ListSubheader disableSticky>{t("costs.expenseGroup.CUSTOM")}</ListSubheader>
                  {(expenseItems.data ?? []).map((item) => (
                    <MenuItem
                      key={item.id}
                      onClick={() => {
                        setMenu(false);
                        setAdding({ kind: item.expenseKind, item });
                      }}
                    >
                      <Stack direction="row" spacing={1} alignItems="center">
                        <span>{item.name}</span>
                        {item.assetTracked && (
                          <Chip
                            size="small"
                            color="info"
                            variant="outlined"
                            label={t(`${C}.assetLinkedBadge`)}
                          />
                        )}
                      </Stack>
                    </MenuItem>
                  ))}
                </>
              )}
            </Menu>
          </>
        )}
      </SectionHeader>
      <FacetFilterBar id="masraf-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          empty={listEmpty({
            title: t(`${C}.emptyTitle`),
            description: t(`${C}.emptyHelp`),
            action: canEdit ? (
              <Button variant="contained" onClick={() => setMenu(true)}>
                {addLabel}
              </Button>
            ) : undefined,
          })}
          columns={[
            {
              id: "date",
              header: t("finance.field.date"),
              render: (r) => formatDate(r.expenseDate),
            },
            { id: "plate", header: t("fleet.field.plate"), render: (r) => plate(r.vehicleId) },
            {
              id: "kind",
              header: t("fleet.field.kind"),
              render: (r) => (
                <Stack direction="row" spacing={0.75} alignItems="center">
                  <span>{t(`costs.expenseKind.${r.kind}`, { defaultValue: r.kind })}</span>
                  {r.fleetAssetAssignmentId && (
                    <Chip
                      size="small"
                      color="info"
                      variant="outlined"
                      label={t(`${C}.assetLinkedBadge`)}
                    />
                  )}
                </Stack>
              ),
            },
            {
              id: "driver",
              header: t(`${C}.column.driver`),
              render: (r) => (r.driverId ? driverName(r.driverId) : "—"),
            },
            {
              id: "paidBy",
              header: t(`${C}.column.paidBy`),
              render: (r) => (r.paidBy ? t(`costs.paidBy.${r.paidBy}`) : "—"),
            },
            {
              id: "receiptNo",
              header: t(`${C}.column.receiptNo`),
              render: (r) => r.receiptNo ?? "—",
            },
            {
              id: "description",
              header: t("finance.field.description"),
              render: (r) => r.description,
            },
            {
              id: "odometer",
              header: t("fleet.field.odometerKm"),
              align: "right",
              render: (r) => (r.odometerKm ? formatAmount(r.odometerKm) : ""),
            },
            // P5-F3: FINANCIAL_VIEW yoksa tutar null gelir; sütun hiç çizilmez.
            ...(canFinancial
              ? ([
                  {
                    id: "amount",
                    header: t("finance.field.amount"),
                    align: "right",
                    render: (r) => formatMoney(r.money),
                  },
                ] as Column<ExpenseRow>[])
              : []),
            {
              id: "actions",
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit && (
                  <Stack
                    direction="row"
                    spacing={0.5}
                    useFlexGap
                    sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}
                  >
                    <Button
                      size="small"
                      aria-label={t("costs.share.actionFor", { name: rowName(r) })}
                      onClick={() => setSharing({ id: r.id, label: rowName(r) })}
                    >
                      {t("costs.share.action")}
                    </Button>
                    <Button
                      size="small"
                      color="error"
                      aria-label={t(`${C}.reverseFor`, { name: rowName(r) })}
                      onClick={() => setReversing(r)}
                    >
                      {t("finance.action.reverse")}
                    </Button>
                  </Stack>
                ),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {adding && vehicles.data && (
        <ExpenseDialog
          kind={adding.kind}
          vehicles={vehicles.data}
          initial={{
            vehicleId: presetVehicle,
            driverId: presetDriver,
            assignAsAsset: adding.item ? adding.item.assetTracked : undefined,
            assetName: adding.item?.assetTracked ? adding.item.name : undefined,
            assetCategory: adding.item?.assetCategory ?? undefined,
            description: adding.item ? adding.item.name : undefined,
          }}
          onClose={() => {
            setAdding(null);
            clearPreset();
          }}
          onSaved={(split) => {
            setAdding(null);
            clearPreset();
            setSharing(split);
            void refresh();
          }}
        />
      )}
      {managingItems && <FleetExpenseItemsDialog onClose={() => setManagingItems(false)} />}
      {reversing && (
        // Ters kayıt tarihli onay penceresi (P4b denetim bulgusu 10): onaysız ve bugüne sabit değil.
        <FormDialog
          title={t(`${C}.reverseTitle`)}
          submitLabel={t(`${C}.reverseConfirm`)}
          fields={[
            {
              name: "date",
              label: t(`${C}.reverseDate`),
              type: "date",
              required: true,
              defaultValue: today(),
            },
          ]}
          notice={() => (
            <Typography variant="body2">
              {t(`${C}.reverseBody`, {
                plate: plate(reversing.vehicleId),
                date: formatDate(reversing.expenseDate),
                amount: reversing.money ? formatMoney(reversing.money) : "",
              })}
            </Typography>
          )}
          onClose={() => setReversing(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/expenses/${reversing.id}/reverse`, { date: values.date })
          }
          onSaved={() => {
            setReversing(null);
            void refresh();
          }}
        />
      )}
      {sharing && (
        <CostSharesDialog
          sourceType="VEHICLE_EXPENSE"
          sourceId={sharing.id}
          name={sharing.label}
          onClose={() => setSharing(null)}
        />
      )}
    </>
  );
}
