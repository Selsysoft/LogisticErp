import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/fleet", label: "fleet.tabs.dashboard" },
  { path: "/fleet/alerts", label: "fleet.tabs.alerts" },
  { path: "/fleet/map", label: "fleetMap.tab" },
  { path: "/fleet/tours", label: "tours.tab" },
  { path: "/fleet/vehicles", label: "fleet.tabs.vehicles" },
  { path: "/fleet/drivers", label: "fleet.tabs.drivers" },
  { path: "/fleet/document-types", label: "fleet.personnel.tabs.documentTypes" },
  { path: "/fleet/expenses", label: "fleet.tabs.expenses" },
  { path: "/fleet/availability", label: "fleet.tabs.availability" },
  { path: "/fleet/stations", label: "fleet.tabs.stations" },
  { path: "/fleet/tracking-providers", label: "trackingProviders.tab" },
  { path: "/fleet/fuel-statements", label: "fleet.tabs.fuelStatements" },
  { path: "/fleet/maintenance", label: "fleet.tabs.maintenance" },
  { path: "/fleet/tyres", label: "fleet.tabs.tyres" },
  { path: "/fleet/breakdowns", label: "fleet.tabs.breakdowns" },
  { path: "/fleet/incidents", label: "fleet.tabs.incidents" },
  { path: "/fleet/assets", label: "fleet.tabs.assets" },
  { path: "/fleet/assignments", label: "fleet.tabs.assignments" },
  { path: "/fleet/reports", label: "fleet.tabs.reports" },
];

export function FleetLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current =
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/fleet";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.fleet")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.fleet")} />
      <SuspenseOutlet />
    </>
  );
}
