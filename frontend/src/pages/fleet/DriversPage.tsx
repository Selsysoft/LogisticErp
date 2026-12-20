import { Alert, Button, Link, MenuItem, Stack, TextField } from "@mui/material";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import {
  CLIENT_LIMIT,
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
  formatAmount,
  FormDialog,
  QueryState,
  SectionHeader,
  today,
  useBranches,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { Driver } from "./types";
import { driverPayload, driverSearchTerm } from "./driverForm";
import {
  DRIVER_STATES,
  driverStates,
  isMonth,
  monthLabel,
  monthOf,
  recentMonths,
} from "./driverList";
import { DriverLedgerStat } from "./ledger/DriverLedgerStat";
import { DriverActivityChip, DriverRowMenu, DriverSignals } from "./DriverRowParts";
import {
  DriverCard,
  DriverDrawer,
  DRIVER_STATUSES,
  useDriverDrawer,
  useDriverFields,
} from "./DriverDrawer";
import { SortIssueToggle, useIssueSort } from "./alerts/SortIssueToggle";
import { DRIVER_TABS, useUrlTab, withoutDrawerKeys } from "./fleetDrawerParams";
import { useDocumentIssues } from "./vehicleApi";
import { ScoreButton } from "./score/ScoreBreakdownDialog";
import { BulkDriverAccounts } from "./BulkDriverAccounts";
import { FleetBox } from "./vehicleForm";

const P = "fleet.personnel";
const D = "fleet.driverOps";
const LD = "vehicleLedger.driver";
const SEARCH_KEY = "ara";
const MONTH_KEY = "ay";

/**
 * Sürücü listesi süzgeci (P4-UI1b, P4b-F2 karar 6; istemci modu): çipler bugünkü durum + belge eksik
 * + bekleyen talep; kartlar iş yeri, eşlenmiş araç, ehliyet ve kayıt durumu.
 */
function useDriverFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "state",
      urlKey: "durum",
      apiParam: "state",
      label: t(`${D}.field.activity`),
    },
    cards: [
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
      {
        field: "vehicle",
        urlKey: "plaka",
        apiParam: "vehicleId",
        label: t(`${D}.field.currentVehicle`),
        searchable: true,
      },
      {
        field: "license",
        urlKey: "ehliyet",
        apiParam: "licenseClass",
        label: t("fleet.field.licenseClass"),
      },
      {
        field: "status",
        urlKey: "kayit",
        apiParam: "status",
        label: t(`${D}.field.recordStatus`),
      },
      completenessStatusDef(t),
      missingTypeDef(t),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Ay seçimi (sürüş günü sütunu); adreste `?ay=YYYY-AA`, bu ayda anahtar yazılmaz. */
function MonthSelect({ value }: { value: string }) {
  const { t } = useTranslation();
  const [, setSearch] = useSearchParams();
  const current = monthOf(today());
  return (
    <TextField
      select
      size="small"
      id="surucu-ay"
      label={t(`${D}.field.month`)}
      value={value}
      onChange={(event) =>
        setSearch(
          (previous) => {
            const params = new URLSearchParams(previous);
            if (event.target.value === current) params.delete(MONTH_KEY);
            else params.set(MONTH_KEY, event.target.value);
            return params;
          },
          { replace: true },
        )
      }
      sx={{ minWidth: 150 }}
    >
      {recentMonths(current).map((month) => (
        <MenuItem key={month} value={month}>
          {monthLabel(month)}
        </MenuItem>
      ))}
    </TextField>
  );
}

export function DriversPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const canManageAccount = useCan("DRIVER_ACCOUNT_MANAGE");
  const canFinancial = useCan("FINANCIAL_VIEW");
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const [addNotice, setAddNotice] = useState<{
    severity: "success" | "warning";
    text: string;
  } | null>(null);
  const createdIdRef = useRef<string | null>(null);
  const fields = useDriverFields();
  const drawer = useDriverDrawer();
  const branches = useBranches();
  const issues = useDocumentIssues("DRIVER");

  const requestedMonth = params.get(MONTH_KEY);
  const month = isMonth(requestedMonth) ? requestedMonth : monthOf(today());
  // Serbest arama sunucuda (11 hane = T.C. no, şifreli alan); süzgeç ve adetler istemcide.
  const search = driverSearchTerm(params.get(SEARCH_KEY) ?? "");
  const issueSort = useIssueSort("fullName");
  const drivers = useQuery({
    queryKey: ["fleet", "drivers", "all", search, month, issueSort.sort],
    queryFn: () =>
      apiGet<Page<Driver>>(
        `/fleet/drivers?page=0&size=${CLIENT_LIMIT}&sort=${issueSort.sort}&month=${month}&search=${encodeURIComponent(search)}`,
      ),
    placeholderData: keepPreviousData,
  });
  const config = useDriverFilter();
  const plateOf = (id: string) =>
    drivers.data?.content.find((d) => d.currentVehicleId === id)?.currentVehiclePlate ?? id;
  const issuesOf = (driver: Driver) => issues.data?.get(driver.id) ?? [];
  const accessors: ClientFacetAccessors<Driver> = {
    fields: {
      state: {
        value: (r) => driverStates(r, issuesOf(r)),
        label: (v) => t(`${D}.state.${v}`),
        options: DRIVER_STATES,
      },
      branch: {
        value: (r) => r.branchId,
        label: (v) => branches.data?.find((b) => b.id === v)?.name ?? "—",
      },
      vehicle: { value: (r) => r.currentVehicleId, label: plateOf },
      license: { value: (r) => r.licenseClass },
      status: {
        value: (r) => r.status,
        label: (v) => t(`fleet.driverStatus.${v}`),
        options: DRIVER_STATUSES,
      },
      completeness: completenessStatusField<Driver>((r) => r.missing, t),
      missingCode: missingTypeField<Driver>((r) => r.missing, t),
    },
  };
  const filter = useClientFacets(
    drivers.data?.content,
    drivers.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, withoutDrawerKeys(params));
  const openDriver = (id: string) => drawer.open(id, drawer.id ? drawer.tab : "genel");
  // Kart süzgeci istemcide daraltıyorsa dosya ekrandaki satırları (kimlikle) alır.
  const clientNarrowed = filter.rows.length !== (drivers.data?.content.length ?? 0);
  const narrowed = !!search || clientNarrowed;

  return (
    <Stack spacing={2}>
      <SectionHeader title={t("fleet.tabs.drivers")}>
        <UrlSearchField
          id="surucu-ara"
          urlKey={SEARCH_KEY}
          label={t("finance.field.search")}
          helperText={t(`${P}.field.searchHelp`)}
        />
        <SortIssueToggle />
        <MonthSelect value={month} />
        <ExportButtons
          path="/fleet/drivers/export"
          params={{ search: search || undefined }}
          rowIds={clientNarrowed ? filter.rows.map((row) => row.id) : undefined}
          fileBase="surucu-listesi"
        />
        <Button variant="outlined" component={RouterLink} to="/driver-desk">
          {t("nav.driverDesk")}
        </Button>
        <BulkDriverAccounts />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("fleet.action.newDriver")}
          </Button>
        )}
      </SectionHeader>
      {addNotice && (
        <Alert severity={addNotice.severity} onClose={() => setAddNotice(null)}>
          {addNotice.text}
        </Alert>
      )}
      <FacetFilterBar id="surucu-suzgec" config={config} client={filter.state} />
      <FleetBox tone="primary">
        <QueryState isPending={drivers.isPending} error={drivers.error} />
        {drivers.data && (
          <DataTable
            rows={paging.pageRows}
            rowKey={(row) => row.id}
            onRowClick={(row) => openDriver(row.id)}
            selectedKey={drawer.id}
            empty={
              narrowed
                ? { title: t(`${D}.emptyFiltered`), description: t(`${D}.emptyFilteredHelp`) }
                : {
                    title: t(`${D}.empty`),
                    description: t(`${D}.emptyHelp`),
                    action: canEdit ? (
                      <Button variant="contained" onClick={() => setAdding(true)}>
                        {t("fleet.action.newDriver")}
                      </Button>
                    ) : undefined,
                  }
            }
            columns={[
              { id: "code", header: t("finance.field.code"), render: (r) => r.code },
              {
                id: "fullName",
                header: t("crm.field.fullName"),
                render: (r) => (
                  <Link
                    component="button"
                    type="button"
                    sx={{ fontWeight: drawer.id === r.id ? 700 : undefined, textAlign: "left" }}
                    onClick={() => openDriver(r.id)}
                  >
                    {r.fullName}
                  </Link>
                ),
              },
              {
                id: "activity",
                header: t(`${D}.field.activity`),
                render: (r) => <DriverActivityChip driver={r} />,
              },
              {
                id: "vehicle",
                header: t(`${D}.field.currentVehicle`),
                render: (r) =>
                  r.currentVehicleId ? (
                    <Link component={RouterLink} to={`/fleet/vehicles?arac=${r.currentVehicleId}`}>
                      {r.currentVehiclePlate}
                    </Link>
                  ) : (
                    "—"
                  ),
              },
              {
                id: "drivingDays",
                header: t(`${D}.field.drivingDays`),
                align: "right",
                render: (r) => r.drivingDays ?? 0,
              },
              {
                id: "km",
                header: t(`${LD}.list.km`),
                align: "right",
                render: (r) => <DriverLedgerStat driverId={r.id} field="totalKm" />,
              },
              {
                id: "consumption",
                header: t(`${LD}.list.consumption`),
                align: "right",
                render: (r) =>
                  r.fuelLitersPer100Km == null ? "—" : formatAmount(r.fuelLitersPer100Km),
              },
              {
                id: "score",
                header: t("fleet.score.column"),
                align: "right",
                render: (r) => (
                  <ScoreButton subject="DRIVER" id={r.id} name={r.fullName} score={r.score} />
                ),
              },
              ...(canFinancial
                ? [
                    {
                      id: "expensePerTrip",
                      header: t(`${LD}.list.expensePerTrip`),
                      align: "right" as const,
                      render: (r: Driver) => (
                        <DriverLedgerStat driverId={r.id} field="expensePerTripTl" money />
                      ),
                    },
                  ]
                : []),
              {
                id: "signals",
                header: t(`${D}.field.signals`),
                render: (r) => <DriverSignals driver={r} documentIssues={issuesOf(r)} />,
              },
              {
                id: "completeness",
                header: t("completeness.column"),
                render: (r) => <MissingStatusIcon missing={r.missing} />,
              },
              { id: "phone", header: t("crm.field.phone"), render: (r) => r.phone || "—" },
              {
                id: "licenseClass",
                header: t("fleet.field.licenseClass"),
                render: (r) => r.licenseClass || "—",
              },
              {
                id: "branch",
                header: t("finance.field.branch"),
                render: (r) => branches.data?.find((b) => b.id === r.branchId)?.name ?? "—",
              },
              {
                id: "actions",
                header: t(`${D}.field.actions`),
                align: "right",
                render: (r) => (
                  <DriverRowMenu driver={r} onOpenTab={(tab) => drawer.open(r.id, tab)} />
                ),
              },
            ]}
            pagination={paging.pagination}
          />
        )}
      </FleetBox>
      <DriverDrawer />
      {adding && (
        <FormDialog
          title={t("fleet.action.newDriver")}
          notice={() => (
            <Alert severity="info">
              Sürücü eklendikten sonra kartı otomatik açılır. İsterseniz aşağıya e-posta yazarak
              kaydetme anında şoför uygulaması hesabını hemen açabilir, ya da boş bırakıp karttan /
              &quot;Toplu hesap aç&quot; düğmesinden cep telefonuyla hesap oluşturabilirsiniz.
            </Alert>
          )}
          fields={
            canManageAccount
              ? [
                  ...fields,
                  {
                    name: "accountEmail",
                    label: `${t("driver.link.email")} (isteğe bağlı — otomatik hesap aç)`,
                    helperText: t("driver.account.openHelp"),
                  },
                ]
              : fields
          }
          onClose={() => setAdding(false)}
          onSubmit={async (values, flags) => {
            const created = await apiRequest<{ id?: string }>("POST", "/fleet/drivers", {
              code: values.code,
              ...driverPayload(values, flags),
            });
            createdIdRef.current = created?.id ?? null;
            const accountEmail = String(values.accountEmail ?? "").trim();
            if (created?.id && canManageAccount && accountEmail) {
              try {
                await apiRequest("POST", `/fleet/drivers/${created.id}/account`, {
                  email: accountEmail,
                });
                setAddNotice({
                  severity: "success",
                  text: `Sürücü eklendi ve "${accountEmail}" adresi için şoför uygulaması hesabı açıldı.`,
                });
              } catch (err) {
                setAddNotice({
                  severity: "warning",
                  text: `Sürücü eklendi ancak şoför hesabı açılamadı (${err instanceof Error ? err.message : String(err)}). Açılan karttan tekrar deneyebilirsiniz.`,
                });
              }
            } else {
              setAddNotice({ severity: "success", text: "Sürücü eklendi." });
            }
            return created;
          }}
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
            if (createdIdRef.current) {
              drawer.open(createdIdRef.current);
              createdIdRef.current = null;
            }
          }}
        />
      )}
    </Stack>
  );
}

/** Sürücü kartı sayfası (doğrudan bağlantı): çekmeceyle aynı `DriverCard`; sekme adreste. */
export function DriverDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const { tab, setTab } = useUrlTab(DRIVER_TABS);
  return (
    <FleetBox tone="primary">
      <Link component={RouterLink} to="/fleet/drivers" sx={{ display: "inline-block", mb: 1 }}>
        {t(`${D}.backToList`)}
      </Link>
      <DriverCard
        driverId={id}
        tab={tab}
        onTab={setTab}
        idPrefix="surucu-sayfa"
        titleId="surucu-sayfa-baslik"
      />
    </FleetBox>
  );
}
