import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS: { path: string; label: string; permission?: string }[] = [
  { path: "/crm", label: "crm.tabs.dashboard" },
  { path: "/crm/customers", label: "crm.tabs.customers" },
  { path: "/crm/opportunities", label: "crm.tabs.opportunities" },
  { path: "/crm/quotes", label: "crm.tabs.quotes" },
  { path: "/crm/contracts", label: "crm.tabs.contracts" },
  { path: "/crm/tariffs", label: "crm.tabs.tariffs" },
  { path: "/crm/pricing", label: "crm.tabs.pricing" },
  { path: "/crm/import", label: "crm.tabs.import", permission: "CRM_EDIT" },
];

export function CrmLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const me = useAuthStore((state) => state.me);
  const tabs = TABS.filter((tab) => !tab.permission || hasPermission(me, tab.permission));
  const current =
    tabs.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/crm";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.crm")}
      </Typography>
      <ModuleTabs tabs={tabs} value={current} label={t("nav.crm")} />
      <SuspenseOutlet />
    </>
  );
}
