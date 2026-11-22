import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/warehouse", label: "warehouse.tabs.stock" },
  { path: "/warehouse/movements", label: "warehouse.tabs.movements" },
  { path: "/warehouse/counts", label: "warehouse.tabs.counts" },
  { path: "/warehouse/billing", label: "warehouse.tabs.billing" },
  { path: "/warehouse/definitions", label: "warehouse.tabs.definitions" },
];

export function WarehouseLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current =
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/warehouse";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.warehouse")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.warehouse")} />
      <SuspenseOutlet />
    </>
  );
}
