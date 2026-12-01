import { Button, Chip, Link, Stack, Tab, Tabs, Tooltip, Typography } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiRequest } from "../../api/client";
import {
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import {
  completenessStatusDef,
  completenessStatusField,
  missingTypeDef,
  missingTypeField,
} from "../../components/completeness/completenessFacets";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { ExportButtons } from "../../components/ExportButtons";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatAmount,
  QueryState,
  SectionHeader,
  useBranches,
  useCan,
} from "../finance/common";
import { AlertBadge } from "./alerts/AlertParts";
import { SortIssueToggle, useIssueSort } from "./alerts/SortIssueToggle";
import type { AlertSeverity } from "./alerts/alertTypes";
import { withoutDrawerKeys } from "./fleetDrawerParams";
import { VehicleListRow } from "./types";
import {
  DOCS_COMPLETE,
  DOCS_MISSING,
  useDocumentIssues,
  useDriverOptions,
  useVehicleList,
  VEHICLE_KINDS,
  VEHICLE_OWNERSHIPS,
  VEHICLE_STATUSES,
} from "./vehicleApi";
import { useVehicleDrawer, VehicleDrawer } from "./VehicleDrawer";
import { OPERATION_STATUSES, OperationStatusChip, operationLines } from "./vehicleOperation";
import { FleetBox, useVehicleFields, vehiclePayload, VehicleStatusChip } from "./vehicleForm";

// Ortak araç bileşenleri vehicleForm.tsx'tedir; eski içe aktarmalar için buradan da verilir.
export { FleetBox, useVehicleFields, vehiclePayload, VehicleStatusChip };

const SEARCH_KEY = "ara";
/** Araç görünümü (adreste): takım = çekici + bağlı dorse + sürücü; dorseler; tümü. */
const VIEW_KEY = "gorunum";
const VIEWS = ["takimlar", "dorseler", "tumu"] as const;
type VehicleView = (typeof VIEWS)[number];

/** Görünüme giren satırlar: Takımlar'da dorseler kendi satırında değil, çekici satırında görünür. */
function inView(view: VehicleView, vehicle: VehicleListRow) {
  if (view === "dorseler") return vehicle.kind === "TRAILER";
  if (view === "takimlar") return vehicle.kind !== "TRAILER";
  return true;
}

/** Çekici + bağlı dorse eksikleri (Takımlar görünümünde dorse uyarısı kaybolmasın); aynı kod bir kez. */
function teamMissing(vehicle: VehicleListRow, all: VehicleListRow[] | undefined) {
  const trailerId = vehicle.pairing?.trailerId;
  const trailer = trailerId ? all?.find((row) => row.id === trailerId) : undefined;
  const items = [...(vehicle.missing ?? []), ...(trailer?.missing ?? [])];
  return items.filter(
    (item, index) =>
      items.findIndex((other) => other.code === item.code && other.severity === item.severity) ===
      index,
  );
}

/**
 * Araç listesi süzgeci (P4-UI1b, P4b-F2; istemci modu): durum çipleri; tür, sahiplik, iş yeri, belge.
 * Plaka kartı kalktı (serbest arama plakayı da arar).
 */
function useVehicleFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("finance.field.status"),
    },
    cards: [
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("fleet.field.kind") },
      {
        field: "ownership",
        urlKey: "sahiplik",
        apiParam: "ownership",
        label: t("fleet.field.ownership"),
      },
      {
        field: "operation",
        urlKey: "operasyon",
        apiParam: "operationStatus",
        label: t("vehicleStatus.column"),
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
      {
        field: "documents",
        urlKey: "belge",
        apiParam: "documents",
        label: t("fleet.card.documents"),
      },
      completenessStatusDef(t),
      missingTypeDef(t),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Araç belge rozeti: zorunlu belgesi eksik/süresi dolmuşsa sayı; ipucunda tür adları. */
export function VehicleDocumentsBadge({
  issues,
  alert,
}: {
  issues: string[] | undefined;
  /** Paket 15: sunucunun en kötü seviye + adedi; doluysa tek birleşik rozet çizilir. */
  alert?: { severity: AlertSeverity | null | undefined; count: number | undefined; name: string };
}) {
  const { t } = useTranslation();
  if (alert?.severity && (alert.count ?? 0) > 0) {
    const names = (issues ?? [])
      .map((issue) => {
        const [kind, code] = issue.split(":");
        return `${t(`fleet.docType.${code}`)} (${t(`fleet.issue.${kind}`)})`;
      })
      .join(", ");
    return (
      <AlertBadge
        severity={alert.severity}
        count={alert.count ?? 0}
        name={alert.name}
        detail={names}
      />
    );
  }
  if (issues === undefined) return null;
  if (issues.length === 0) {
    return <Chip size="small" color="success" variant="outlined" label={t("fleet.card.docsOk")} />;
  }
  const names = issues
    .map((issue) => {
      const [kind, code] = issue.split(":");
      return `${t(`fleet.docType.${code}`)} (${t(`fleet.issue.${kind}`)})`;
    })
    .join(", ");
  return (
    <Tooltip title={names} describeChild>
      <Chip
        size="small"
        color="error"
        tabIndex={0}
        label={t("fleet.card.docsProblem", { count: issues.length })}
      />
    </Tooltip>
  );
}

export function VehiclesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [params, setParams] = useSearchParams();
  const view: VehicleView = (VIEWS as readonly string[]).includes(params.get(VIEW_KEY) ?? "")
    ? (params.get(VIEW_KEY) as VehicleView)
    : "takimlar";
  const [adding, setAdding] = useState(false);
  const { fields, ready } = useVehicleFields();
  const drawer = useVehicleDrawer();
  const branches = useBranches();
  const issues = useDocumentIssues("VEHICLE");

  // Serbest arama sunucuda; liste tek istekte (en çok 200) gelir, süzgeç ve adetler istemcide.
  const issueSort = useIssueSort("plate");
  const vehicles = useVehicleList(params.get(SEARCH_KEY) ?? "", issueSort.sort);
  const config = useVehicleFilter();
  const branchName = (id: string) => branches.data?.find((b) => b.id === id)?.name ?? "—";
  // Güncel sürücü: sürücü listesi (tek istek) güncel aracı taşır; araç başına istek atılmaz.
  const drivers = useDriverOptions(true);
  const driverOf = (vehicleId: string) =>
    drivers.data?.find((driver) => driver.currentVehicleId === vehicleId);
  const accessors: ClientFacetAccessors<VehicleListRow> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`fleet.vehicleStatus.${v}`),
        options: VEHICLE_STATUSES,
      },
      kind: {
        value: (r) => r.kind,
        label: (v) => t(`fleet.vehicleKind.${v}`),
        options: VEHICLE_KINDS,
      },
      ownership: {
        value: (r) => r.ownership,
        label: (v) => t(`fleet.ownership.${v}`),
        options: VEHICLE_OWNERSHIPS,
      },
      operation: {
        value: (r) => r.operation?.status ?? null,
        label: (v) => t(`vehicleStatus.operation.${v}`),
        options: OPERATION_STATUSES,
      },
      branch: { value: (r) => r.branchId, label: branchName },
      documents: {
        value: (r) => {
          const found = issues.data?.get(r.id);
          if (found === undefined) return null;
          return found.length > 0 ? DOCS_MISSING : DOCS_COMPLETE;
        },
        label: (v) => t(`fleet.card.docsFacet.${v}`),
        options: [DOCS_MISSING, DOCS_COMPLETE],
      },
      completeness: completenessStatusField<VehicleListRow>((r) => r.missing, t),
      missingCode: missingTypeField<VehicleListRow>((r) => r.missing, t),
    },
  };
  const content = vehicles.data?.content;
  const viewRows = content?.filter((row) => inView(view, row));
  const viewCount = (v: VehicleView) => content?.filter((row) => inView(v, row)).length ?? 0;
  // Liste tamsa (≤ 200) süzgeç toplamı görünümün satırlarıdır; kesikse sunucu toplamı korunur.
  const complete = (content?.length ?? 0) === (vehicles.data?.totalElements ?? 0);
  const filter = useClientFacets(
    viewRows,
    complete ? viewRows?.length : vehicles.data?.totalElements,
    config,
    accessors,
  );
  const setView = (next: VehicleView) => {
    const copy = new URLSearchParams(params);
    if (next === "takimlar") copy.delete(VIEW_KEY);
    else copy.set(VIEW_KEY, next);
    setParams(copy);
  };
  // Çekmeceyi açmak sayfayı değiştirmez; yalnız süzgeç değişince ilk sayfaya dönülür.
  const paging = useClientPaging(filter.rows, withoutDrawerKeys(params));
  const openVehicle = (id: string) => drawer.open(id, drawer.id ? drawer.tab : "genel");
  // Görünüm ya da kart süzgeci istemcide daraltıyorsa dosya ekrandaki satırları (kimlikle) alır.
  const clientNarrowed =
    view !== "tumu" || filter.rows.length !== (vehicles.data?.content.length ?? 0);
  const narrowed = !!params.get(SEARCH_KEY) || clientNarrowed;

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("fleet.tabs.vehicles")}>
        <UrlSearchField id="arac-ara" urlKey={SEARCH_KEY} label={t("finance.field.search")} />
        <SortIssueToggle />
        <ExportButtons
          path="/fleet/vehicles/export"
          params={{ search: params.get(SEARCH_KEY) ?? undefined }}
          rowIds={clientNarrowed ? filter.rows.map((row) => row.id) : undefined}
          fileBase="arac-listesi"
        />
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
      <Tabs
        value={view}
        onChange={(_, next: VehicleView) => setView(next)}
        aria-label={t("fleet.vehicleOps.view.label")}
        sx={{ borderBottom: 1, borderColor: "divider", minHeight: 40 }}
      >
        <Tab
          value="takimlar"
          label={t("fleet.vehicleOps.view.teams", { count: viewCount("takimlar") })}
        />
        <Tab
          value="dorseler"
          label={t("fleet.vehicleOps.view.trailers", { count: viewCount("dorseler") })}
        />
        <Tab value="tumu" label={t("fleet.vehicleOps.view.all", { count: viewCount("tumu") })} />
      </Tabs>
      <FacetFilterBar id="arac-suzgec" config={config} client={filter.state} />
      <FleetBox tone="primary">
        <QueryState isPending={vehicles.isPending} error={vehicles.error} />
        {vehicles.data && (
          <DataTable
            rows={paging.pageRows}
            rowKey={(row) => row.id}
            onRowClick={(row) => openVehicle(row.id)}
            selectedKey={drawer.id}
            empty={
              narrowed
                ? {
                    title: t("fleet.vehicleOps.emptyFiltered"),
                    description: t("fleet.vehicleOps.emptyFilteredHelp"),
                  }
                : {
                    title: t("fleet.vehicleOps.empty"),
                    description: t("fleet.vehicleOps.emptyHelp"),
                    action: canEdit ? (
                      <Button variant="contained" disabled={!ready} onClick={() => setAdding(true)}>
                        {t("fleet.action.newVehicle")}
                      </Button>
                    ) : undefined,
                  }
            }
            columns={[
              {
                id: "plate",
                header: t("fleet.field.plate"),
                render: (r) => (
                  <Link
                    component="button"
                    type="button"
                    sx={{ fontWeight: drawer.id === r.id ? 700 : undefined }}
                    onClick={() => openVehicle(r.id)}
                  >
                    {r.plate}
                  </Link>
                ),
              },
              {
                id: "kind",
                header: t("fleet.field.kind"),
                render: (r) => t(`fleet.vehicleKind.${r.kind}`),
              },
              {
                id: "pairing",
                header: t("fleet.vehicleOps.pairing.column"),
                render: (r) => {
                  const p = r.pairing;
                  if (r.kind === "TRAILER") {
                    return p?.tractorId ? (
                      <Link
                        component="button"
                        type="button"
                        aria-label={t("fleet.vehicleOps.pairing.openTractor", {
                          plate: p.tractorPlate,
                        })}
                        onClick={(event) => {
                          event.stopPropagation();
                          openVehicle(p.tractorId!);
                        }}
                      >
                        {t("fleet.vehicleOps.pairing.tractor", { plate: p.tractorPlate })}
                      </Link>
                    ) : (
                      t("fleet.vehicleOps.pairing.idle")
                    );
                  }
                  if (r.kind !== "TRACTOR") return "—";
                  return p?.trailerId ? (
                    <Link
                      component="button"
                      type="button"
                      aria-label={t("fleet.vehicleOps.pairing.openTrailer", {
                        plate: p.trailerPlate,
                      })}
                      onClick={(event) => {
                        event.stopPropagation();
                        openVehicle(p.trailerId!);
                      }}
                    >
                      {t("fleet.vehicleOps.pairing.trailer", { plate: p.trailerPlate })}
                    </Link>
                  ) : (
                    t("fleet.vehicleOps.pairing.noTrailer")
                  );
                },
              },
              {
                id: "brand",
                header: t("fleet.field.brand"),
                render: (r) => [r.brand, r.model].filter(Boolean).join(" "),
              },
              {
                id: "ownership",
                header: t("fleet.field.ownership"),
                render: (r) => t(`fleet.ownership.${r.ownership}`),
              },
              {
                id: "driver",
                header: t("fleet.vehicleOps.currentDriver"),
                render: (r) => {
                  const driver = r.pairing?.driverId
                    ? { id: r.pairing.driverId, fullName: r.pairing.driverName ?? "" }
                    : driverOf(r.id);
                  return driver ? (
                    <Link component={RouterLink} to={`/fleet/drivers?surucu=${driver.id}`}>
                      {driver.fullName}
                    </Link>
                  ) : (
                    "—"
                  );
                },
              },
              {
                id: "branch",
                header: t("finance.field.branch"),
                render: (r) => (r.branchId ? branchName(r.branchId) : ""),
              },
              {
                id: "status",
                header: t("finance.field.status"),
                render: (r) => <VehicleStatusChip status={r.status} />,
              },
              {
                id: "operation",
                header: t("vehicleStatus.column"),
                render: (r) => {
                  const lines = operationLines(r.operation, t);
                  return (
                    <Stack spacing={0.5} sx={{ alignItems: "flex-start" }}>
                      <OperationStatusChip operation={r.operation} />
                      {lines.length > 0 && (
                        <Typography variant="caption" color="text.secondary">
                          {lines[0]}
                        </Typography>
                      )}
                    </Stack>
                  );
                },
              },
              {
                id: "documents",
                header: t("fleet.card.documents"),
                render: (r) => (
                  <VehicleDocumentsBadge
                    issues={issues.data?.get(r.id)}
                    alert={{ severity: r.worstSeverity, count: r.alertCount, name: r.plate }}
                  />
                ),
              },
              {
                id: "completeness",
                header: t("completeness.column"),
                render: (r) => (
                  <MissingStatusIcon
                    missing={view === "takimlar" ? teamMissing(r, content) : r.missing}
                  />
                ),
              },
              {
                id: "capacityTon",
                header: t("fleet.field.capacityTon"),
                align: "right",
                render: (r) => (r.capacityTon ? formatAmount(r.capacityTon) : ""),
              },
              {
                id: "odometerKm",
                header: t("fleet.field.odometerKm"),
                align: "right",
                render: (r) => (r.odometerKm ? formatAmount(r.odometerKm) : ""),
              },
            ]}
            pagination={paging.pagination}
          />
        )}
      </FleetBox>
      <VehicleDrawer
        missing={vehicles.data?.content.find((row) => row.id === drawer.id)?.missing}
      />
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
