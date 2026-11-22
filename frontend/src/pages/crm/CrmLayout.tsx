import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/crm", label: "crm.tabs.dashboard" },
  { path: "/crm/customers", label: "crm.tabs.customers" },
  { path: "/crm/opportunities", label: "crm.tabs.opportunities" },
  { path: "/crm/quotes", label: "crm.tabs.quotes" },
  { path: "/crm/contracts", label: "crm.tabs.contracts" },
  { path: "/crm/tariffs", label: "crm.tabs.tariffs" },
  { path: "/crm/pricing", label: "crm.tabs.pricing" },
];

export function CrmLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current =
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/crm";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.crm")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.crm")} />
      <SuspenseOutlet />
    </>
  );
}
