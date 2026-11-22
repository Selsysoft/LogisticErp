import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Navigate, useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { EmptyState } from "../../components/EmptyState";

const TABS = [
  { path: "/integrations", label: "integrations.tabs.edocuments", permission: "SHIPMENT_VIEW" },
  { path: "/integrations/imports", label: "integrations.tabs.imports", permission: "FLEET_VIEW" },
  { path: "/integrations/bank", label: "integrations.tabs.bank", permission: "FINANCE_VIEW" },
  { path: "/integrations/gps", label: "integrations.tabs.gps", permission: "SHIPMENT_VIEW" },
  {
    path: "/integrations/distances",
    label: "integrations.tabs.distances",
    permission: "SHIPMENT_VIEW",
  },
];

/** Adresin ait olduğu sekme (alt yollar dahil; `/integrations/imports/:id` → içe aktarmalar). */
export function integrationTabOf(pathname: string) {
  return (
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/integrations"
  );
}

export function IntegrationsLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const me = useAuthStore((state) => state.me);
  const visible = TABS.filter((tab) => hasPermission(me, tab.permission));
  const current = integrationTabOf(pathname);

  if (visible.length === 0) {
    return <EmptyState title={t("integrations.noAccess")} />;
  }
  // P4b-F6: yetkisiz sekmenin adresi (ör. yalnız FINANCE_VIEW ile /integrations) açılabilen ilk
  // sekmeye yönlenir; sayfa yüklenip 403 göstermez.
  if (!visible.some((tab) => tab.path === current)) {
    return <Navigate to={visible[0].path} replace />;
  }

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.integrations")}
      </Typography>
      <ModuleTabs tabs={visible} value={current} label={t("nav.integrations")} />
      <SuspenseOutlet />
    </>
  );
}
