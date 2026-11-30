import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Navigate, useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { EmptyState } from "../../components/EmptyState";

const ROOT = "/reports";
const TABS = [
  { path: ROOT, label: "reports.tabs.profitability", permission: "SHIPMENT_VIEW" },
  { path: `${ROOT}/operations`, label: "reports.tabs.operations", permission: "SHIPMENT_VIEW" },
  { path: `${ROOT}/finance`, label: "reports.tabs.finance", permission: "FINANCE_VIEW" },
  { path: `${ROOT}/fleet`, label: "reports.tabs.fleet", permission: "FLEET_VIEW" },
  { path: `${ROOT}/completeness`, label: "reports.tabs.completeness", permission: "REPORT_VIEW" },
  { path: `${ROOT}/trips`, label: "reportsExt.tabs.trips", permission: "SHIPMENT_VIEW" },
  { path: `${ROOT}/customers`, label: "reportsExt.tabs.customers", permission: "CRM_VIEW" },
  { path: `${ROOT}/vehicles`, label: "reportsExt.tabs.vehicles", permission: "FLEET_VIEW" },
  { path: `${ROOT}/fuel`, label: "reportsExt.tabs.fuel", permission: "FLEET_VIEW" },
  { path: `${ROOT}/maintenance`, label: "reportsExt.tabs.maintenance", permission: "FLEET_VIEW" },
  { path: `${ROOT}/personnel`, label: "reportsExt.tabs.personnel", permission: "PERSONNEL_VIEW" },
  { path: `${ROOT}/management`, label: "reportsExt.tabs.management", permission: "REPORT_VIEW" },
  { path: `${ROOT}/finance-ext`, label: "reportsExt.tabs.financeExt", permission: "FINANCE_VIEW" },
];

export function ReportsLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const me = useAuthStore((state) => state.me);
  const visible = TABS.filter((tab) => hasPermission(me, tab.permission));
  const current = visible.find((tab) => tab.path === pathname);

  if (visible.length === 0) {
    return <EmptyState title={t("reports.noAccess")} />;
  }
  // Rapor yetkisi olup sefer yetkisi olmayan kullanıcı açabildiği ilk sekmeye gider.
  if (!current) {
    return <Navigate to={visible[0].path} replace />;
  }

  return (
    <>
      {/* Kârlılık raporu kendi PageHeader h1'ini çizer (T3); sayfada tek h1 kalsın. */}
      <Typography variant="h5" component={current.path === ROOT ? "p" : "h1"} sx={{ mb: 1 }}>
        {t("nav.reports")}
      </Typography>
      <ModuleTabs tabs={visible} value={current.path} label={t("nav.reports")} />
      <SuspenseOutlet />
    </>
  );
}
