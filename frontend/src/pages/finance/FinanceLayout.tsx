import { Box, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";

const TABS = [
  { path: "/finance", label: "finance.tabs.dashboard" },
  { path: "/finance/accounts", label: "finance.tabs.accounts" },
  { path: "/finance/funds", label: "finance.tabs.funds" },
  { path: "/finance/settlements", label: "finance.tabs.settlements" },
  { path: "/finance/instruments", label: "finance.tabs.instruments" },
  { path: "/finance/invoices", label: "finance.tabs.invoices" },
  // P5-F0 (08 karar 8): "Ödeme Planı" sekmesi gizli; /finance/plans rotası ve kod durur.
  { path: "/finance/daily-rates", label: "finance.tabs.dailyRates" },
  { path: "/finance/approvals", label: "approvals.tab" },
  { path: "/finance/reports", label: "finance.tabs.reports" },
  { path: "/finance/definitions", label: "finance.tabs.definitions" },
];

export function FinanceLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const current =
    TABS.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/finance";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.finance")}
      </Typography>
      <ModuleTabs tabs={TABS} value={current} label={t("nav.finance")} />
      <Box>
        <SuspenseOutlet />
      </Box>
    </>
  );
}
