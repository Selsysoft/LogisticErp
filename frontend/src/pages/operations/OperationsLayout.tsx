import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/operations", label: "operations.tabs.shipments" },
  { path: "/operations/board", label: "operations.tabs.board" },
  { path: "/operations/profit", label: "operations.tabs.profit" },
  { path: "/operations/driver-expenses", label: "operations.tabs.driverExpenses" },
  // P4b-F3a: sürücü avans ve izin talepleri (karar 4/9).
  { path: "/operations/driver-requests", label: "fleet.requests.tab" },
  // P4-UI2b: yükleme/teslim noktaları (1.18) ve müşteriden tahsil edilecekler (1.40).
  { path: "/operations/points", label: "operations.tabs.points" },
  { path: "/operations/rebill", label: "operations.tabs.rebill" },
];

export function OperationsLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current = TABS.slice(1).find((tab) => pathname === tab.path)?.path ?? "/operations";

  // Sefer listesi ve detayı kendi PageHeader h1'ini çizer (T3); sayfada tek h1 kalsın.
  const pageOwnsHeading =
    pathname === "/operations" || pathname.startsWith("/operations/shipments/");

  return (
    <>
      <Typography variant="h5" component={pageOwnsHeading ? "p" : "h1"} sx={{ mb: 1 }}>
        {t("nav.operations")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.operations")} />
      <SuspenseOutlet />
    </>
  );
}
