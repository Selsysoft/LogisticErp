import { Box, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTabs } from "../../components/ModuleTabs";
import { type FinanceFeature, useFinanceFeatures } from "./financeFeatures";

const TABS: { path: string; label: string; feature?: FinanceFeature; permission?: string }[] = [
  { path: "/finance", label: "finance.tabs.dashboard" },
  { path: "/finance/accounts", label: "finance.tabs.accounts" },
  { path: "/finance/funds", label: "finance.tabs.funds" },
  { path: "/finance/settlements", label: "finance.tabs.settlements" },
  { path: "/finance/instruments", label: "finance.tabs.instruments" },
  { path: "/finance/invoices", label: "finance.tabs.invoices" },
  // P5-F0 (08 karar 8) → K10: "Ödeme Planı" sekmesi yalnız ödeme planlaması bayrağı açıkken.
  { path: "/finance/plans", label: "finance.tabs.plans", feature: "paymentPlanning" },
  { path: "/finance/daily-rates", label: "finance.tabs.dailyRates" },
  { path: "/finance/approvals", label: "approvals.tab" },
  // DA 13.9/13.10: uçlar FINANCE_APPROVE / FINANCE_MANAGE ister; izinsiz kullanıcıda sekme yok.
  {
    path: "/finance/payment-instructions",
    label: "finance.tabs.paymentInstructions",
    permission: "FINANCE_APPROVE",
  },
  { path: "/finance/journal", label: "finance.tabs.journal", permission: "FINANCE_MANAGE" },
  { path: "/finance/reports", label: "finance.tabs.reports" },
  { path: "/finance/definitions", label: "finance.tabs.definitions" },
];

export function FinanceLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const enabled = useFinanceFeatures();
  const me = useAuthStore((state) => state.me);
  const tabs = TABS.filter(
    (tab) => (!tab.feature || enabled(tab.feature)) && hasPermission(me, tab.permission),
  );
  const current =
    tabs.slice(1).find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))
      ?.path ?? "/finance";

  return (
    <>
      <Typography variant="h5" component="h1" sx={{ mb: 1 }}>
        {t("nav.finance")}
      </Typography>
      <ModuleTabs tabs={tabs} value={current} label={t("nav.finance")} />
      <Box>
        <SuspenseOutlet />
      </Box>
    </>
  );
}
