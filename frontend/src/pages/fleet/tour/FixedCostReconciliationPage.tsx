import { Alert, Box, Button, MenuItem, Stack, TextField, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { SearchSelectField } from "../../../components/SearchSelectField";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { activeCompanies } from "../../../auth/companyStore";
import { useAuthStore } from "../../../auth/authStore";
import { ExportButtons } from "../../../components/ExportButtons";
import { PageHeader } from "../../../components/PageHeader";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import {
  DataTable,
  formatAmount,
  QueryState,
  today,
  useCompanyName,
  useMultiCompany,
} from "../../finance/common";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import { FleetBox } from "../vehicleForm";
import {
  FIXED_COST_RECONCILIATION_PATH,
  money,
  type ReconciliationFilter,
  useFixedCostReconciliation,
} from "./tourApi";
import type { FixedCostReconciliationRow } from "./tourTypes";

const S = "tours.reconciliation";
const MONTH_KEY = "ay";
const VEHICLE_KEY = "arac";
const COMPANY_KEY = "sirket";
const SEARCH_KEY = "ara";
const MONTH_COUNT = 24;
const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

/** Bu ay ve önceki 23 ay (YYYY-MM), yeniden eskiye. */
export function recentMonths(current: string, count = MONTH_COUNT): string[] {
  const [year, month] = current.split("-").map(Number);
  return Array.from({ length: count }, (_, index) => {
    const total = year * 12 + (month - 1) - index;
    return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, "0")}`;
  });
}

const monthFormat = new Intl.DateTimeFormat("tr-TR", { month: "long", year: "numeric" });

function monthLabel(month: string) {
  const [year, m] = month.split("-").map(Number);
  return monthFormat.format(new Date(year, m - 1, 1));
}

/** Fark F − Y: artı boşta (turlara yazılmamış), eksi fazla yüklenmiş; metin + renk. */
function DifferenceCell({ value, currency }: { value: number | null; currency: string }) {
  const { t } = useTranslation();
  if (value === null) return <>—</>;
  const state = value > 0 ? "idle" : value < 0 ? "over" : "even";
  return (
    <Stack component="span" sx={{ alignItems: "flex-end" }}>
      <Box
        component="span"
        sx={{
          color: state === "idle" ? "warning.main" : state === "over" ? "error.main" : undefined,
          fontWeight: state === "even" ? 400 : 700,
        }}
      >
        {money(value, currency)}
      </Box>
      <Typography component="span" variant="caption" color="text.secondary">
        {t(`${S}.state.${state}`)}
      </Typography>
    </Stack>
  );
}

/**
 * Araç-ay sabit gider mutabakatı (K12b; 14 §7): çekici başına F (ayın sabit gideri), Y (turlara
 * yazılan pay), fark F − Y (boşta ya da fazla yüklenmiş), boş gün ve kullanım %. Ay, araç ve şirket
 * süzgeci adreste; plaka araması istemcide. Excel/PDF aynı süzgeçle sunucudan.
 */
export function FixedCostReconciliationPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const multiCompany = useMultiCompany();
  const companyName = useCompanyName();
  const companies = useAuthStore((state) => state.me?.companies);
  const vehicles = useVehicleOptions();
  const currentMonth = today().slice(0, 7);
  const rawMonth = params.get(MONTH_KEY) ?? "";
  const month = MONTH_PATTERN.test(rawMonth) ? rawMonth : currentMonth;
  const filter: ReconciliationFilter = {
    month,
    vehicleId: params.get(VEHICLE_KEY) || undefined,
    companyId: (multiCompany && params.get(COMPANY_KEY)) || undefined,
  };
  const report = useFixedCostReconciliation(filter);
  const needle = (params.get(SEARCH_KEY) ?? "").trim().toLocaleLowerCase("tr");
  const months = recentMonths(currentMonth);
  if (!months.includes(month)) months.unshift(month);

  const setParam = (key: string, value: string) =>
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        if (value) next.set(key, value);
        else next.delete(key);
        return next;
      },
      { replace: true },
    );

  const data = report.data;
  const cur = data?.currency ?? "USD";
  const rows = (data?.rows ?? []).filter(
    (row) => !needle || (row.plate ?? "").toLocaleLowerCase("tr").includes(needle),
  );
  const tractors = (vehicles.data ?? []).filter((v) => v.kind !== "TRAILER");
  const narrowed = Boolean(needle || filter.vehicleId || filter.companyId);

  return (
    <>
      <PageHeader
        title={t(`${S}.title`)}
        subtitle={t(`${S}.subtitle`)}
        module={t("nav.fleet")}
        trail={[{ label: t("tours.tab"), to: "/fleet/tours" }, { label: t(`${S}.title`) }]}
        actions={
          <Button component={RouterLink} to="/fleet/tours/fixed-costs" variant="outlined">
            {t("tours.fixedCosts")}
          </Button>
        }
      />
      <Stack spacing={2}>
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={1}
          useFlexGap
          sx={{ flexWrap: "wrap", alignItems: { sm: "center" } }}
        >
          <TextField
            id="mutabakat-ay"
            select
            size="small"
            label={t(`${S}.month`)}
            value={month}
            onChange={(event) => setParam(MONTH_KEY, event.target.value)}
            sx={{ minWidth: 180 }}
          >
            {months.map((m) => (
              <MenuItem key={m} value={m}>
                {monthLabel(m)}
              </MenuItem>
            ))}
          </TextField>
          <SearchSelectField
            id="mutabakat-arac"
            label={t(`${S}.vehicle`)}
            value={filter.vehicleId ?? ""}
            onChange={(value) => setParam(VEHICLE_KEY, value)}
            sx={{ minWidth: 180 }}
            options={tractors.map((v) => ({ value: v.id, label: v.plate }))}
            placeholder={t(`${S}.allVehicles`)}
          />
          {multiCompany && (
            <TextField
              id="mutabakat-sirket"
              select
              size="small"
              label={t(`${S}.company`)}
              value={filter.companyId ?? ""}
              onChange={(event) => setParam(COMPANY_KEY, event.target.value)}
              sx={{ minWidth: 180 }}
            >
              <MenuItem value="">{t(`${S}.allCompanies`)}</MenuItem>
              {activeCompanies(companies).map((c) => (
                <MenuItem key={c.id} value={c.id}>
                  {c.shortName}
                </MenuItem>
              ))}
            </TextField>
          )}
          <UrlSearchField id="mutabakat-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          <Box sx={{ ml: { sm: "auto" } }}>
            <ExportButtons
              path={`${FIXED_COST_RECONCILIATION_PATH}/export`}
              params={{ month, vehicleId: filter.vehicleId, companyId: filter.companyId }}
              fileBase={`sabit-gider-mutabakati-${month}`}
            />
          </Box>
        </Stack>
        {data && (
          <Stack spacing={0.5} data-testid="mutabakat-ozet">
            <Typography variant="body2">
              {`${t(`${S}.method`)}: ${
                data.allocation
                  ? t(`tours.fixed.method.${data.allocation}`, { defaultValue: data.allocation })
                  : "—"
              } · ${t(`${S}.monthDays`, { count: data.monthDays })} · ${data.currency}`}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.formula`)}
            </Typography>
            {data.warnings.map((w) => (
              <Alert key={w} severity="warning">
                {w}
              </Alert>
            ))}
          </Stack>
        )}
        <FleetBox tone="primary">
          <QueryState isPending={report.isPending} error={report.error} />
          {data && (
            <DataTable
              rows={rows}
              rowKey={(row) => row.vehicleId}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : {
                      title: t(`${S}.empty`),
                      description: t(`${S}.emptyHint`),
                      action: (
                        <Button
                          component={RouterLink}
                          to="/fleet/tours/fixed-costs"
                          variant="contained"
                        >
                          {t("tours.fixed.manage")}
                        </Button>
                      ),
                    }
              }
              columns={[
                {
                  id: "plate",
                  header: t(`${S}.col.plate`),
                  render: (r) => r.plate ?? "—",
                },
                ...(multiCompany
                  ? [
                      {
                        id: "company",
                        header: t(`${S}.col.company`),
                        render: (r: FixedCostReconciliationRow) => companyName(r.companyId),
                      },
                    ]
                  : []),
                {
                  id: "tours",
                  header: t(`${S}.col.tours`),
                  align: "right",
                  render: (r) => r.tourCount,
                },
                {
                  id: "tourDays",
                  header: t(`${S}.col.tourDays`),
                  align: "right",
                  render: (r) => r.tourDays,
                },
                {
                  id: "idleDays",
                  header: t(`${S}.col.idleDays`),
                  align: "right",
                  render: (r) => r.idleDays,
                },
                {
                  id: "utilization",
                  header: t(`${S}.col.utilization`),
                  align: "right",
                  render: (r) =>
                    r.utilizationPct === null ? "—" : `%${formatAmount(r.utilizationPct)}`,
                },
                {
                  id: "fixed",
                  header: t(`${S}.col.fixed`),
                  align: "right",
                  render: (r) => money(r.fixedCost, cur),
                },
                {
                  id: "allocated",
                  header: t(`${S}.col.allocated`),
                  align: "right",
                  render: (r) => money(r.allocated, cur),
                },
                {
                  id: "shipmentAllocated",
                  header: t(`${S}.col.shipmentAllocated`),
                  align: "right",
                  render: (r) =>
                    r.idleShipments > 0
                      ? `${money(r.shipmentAllocated, cur)} · ${t(`${S}.idleShipments`, { count: r.idleShipments })}`
                      : money(r.shipmentAllocated, cur),
                },
                {
                  id: "difference",
                  header: t(`${S}.col.difference`),
                  align: "right",
                  render: (r) => <DifferenceCell value={r.difference} currency={cur} />,
                },
              ]}
            />
          )}
          {data && rows.length > 0 && (
            <Stack
              data-testid="mutabakat-toplam"
              direction={{ xs: "column", sm: "row" }}
              spacing={{ xs: 0.5, sm: 3 }}
              sx={{ px: 2, py: 1.5, borderTop: 1, borderColor: "divider", fontWeight: 700 }}
            >
              <span>{`${t(`${S}.total.fixed`)}: ${money(data.fixedTotal, cur)}`}</span>
              <span>{`${t(`${S}.total.allocated`)}: ${money(data.allocatedTotal, cur)}`}</span>
              <span>
                {`${t(`${S}.total.shipmentAllocated`)}: ${money(data.shipmentAllocatedTotal, cur)}`}
              </span>
              <span>{`${t(`${S}.total.difference`)}: ${money(data.differenceTotal, cur)}`}</span>
            </Stack>
          )}
        </FleetBox>
      </Stack>
    </>
  );
}
