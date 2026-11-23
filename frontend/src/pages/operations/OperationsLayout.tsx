import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { hasPermission, useAuthStore } from "../../auth/authStore";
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
  // P6-F0: toplu fatura; yalnız SHIPMENT_INVOICE sahibine görünür.
  { path: "/operations/bulk-invoice", label: "bulkInvoice.tab", permission: "SHIPMENT_INVOICE" },
];

export function OperationsLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const me = useAuthStore((state) => state.me);
  const tabs = TABS.filter((tab) => !tab.permission || hasPermission(me, tab.permission));
  const current = tabs.slice(1).find((tab) => pathname === tab.path)?.path ?? "/operations";

  // Sefer listesi ve detayı kendi PageHeader h1'ini çizer (T3); sayfada tek h1 kalsın.
  const pageOwnsHeading =
    pathname === "/operations" || pathname.startsWith("/operations/shipments/");

  return (
    <>
      <Typography variant="h5" component={pageOwnsHeading ? "p" : "h1"} sx={{ mb: 1 }}>
        {t("nav.operations")}
      </Typography>
      <ModuleTabs tabs={tabs} value={current} label={t("nav.operations")} />
      <SuspenseOutlet />
    </>
  );
}
