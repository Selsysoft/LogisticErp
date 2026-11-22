import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/customs", label: "customs.tabs.declarations" },
  { path: "/customs/transits", label: "customs.tabs.transits" },
  { path: "/customs/permits", label: "customs.tabs.permits" },
  { path: "/customs/crossings", label: "customs.tabs.crossings" },
];

export function CustomsLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current =
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/customs";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.customs")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.customs")} />
      <SuspenseOutlet />
    </>
  );
}
