import { Box, Button, Card, CardActionArea, Chip, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../api/client";
import { hasPermission, useAuthStore } from "../auth/authStore";
import { MODULE_ITEMS } from "../components/AppShell";
import { DashboardCharts } from "./reports/DashboardCharts";
import { DashboardWidgets } from "./reports/DashboardWidgets";
import { SubscriptionNotice } from "./saas/SubscriptionPage";
import { PageHeader } from "../components/PageHeader";
import { SectionBox } from "../components/SectionBox";

const DASHBOARD_PATH = "/dashboard";
const QUICK_TITLE_ID = "hizli-islemler-baslik";

/** Sistem durumu etiketi: renk + metin (05 §5 durum etiketi her zaman metinli). */
type ApiState = "ok" | "down" | "loading";
const API_CHIP: Record<ApiState, "success" | "error" | "default"> = {
  ok: "success",
  down: "error",
  loading: "default",
};
const API_LABEL: Record<ApiState, string> = { ok: "apiOk", down: "apiDown", loading: "loading" };

/**
 * Hızlı işlemler (P4b-F1): izne göre doğrudan ekleme/liste bağlantıları. `?yeni=1` hedef sayfada
 * ekleme diyaloğunu açar (sefer listesi, CRM müşterileri).
 */
const QUICK_ACTIONS = [
  {
    to: "/operations?yeni=1",
    label: "operations.action.newShipment",
    permission: "SHIPMENT_DISPATCH",
  },
  { to: "/crm/customers?yeni=1", label: "crm.action.newCustomer", permission: "CRM_EDIT" },
  { to: "/fleet/vehicles", label: "nav.vehicles", permission: "FLEET_VIEW" },
  { to: "/fleet/drivers", label: "nav.drivers", permission: "FLEET_VIEW" },
  { to: "/driver-desk", label: "nav.driverDesk", permission: "FLEET_VIEW" },
  {
    to: "/operations/driver-expenses",
    label: "operations.tabs.driverExpenses",
    permission: "SHIPMENT_DISPATCH",
  },
  { to: "/operations/driver-requests", label: "fleet.requests.tab", permission: "FLEET_VIEW" },
  { to: "/finance/approvals", label: "approvals.tab", permission: "FINANCE_VIEW" },
  {
    to: "/zto-finans/odeme-onay",
    label: "permissions.FINANCE_APPROVE",
    permission: "FINANCE_VIEW",
  },
] as const;

export function HomePage() {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);
  const ping = useQuery({
    queryKey: ["ping"],
    queryFn: () => apiGet<{ status: string }>("/ping"),
  });
  // Menü dışı öğeler (P4b-F0: sürücü PWA'sı `/driver`) ana sayfada da kart olmaz.
  const modules = MODULE_ITEMS.filter(
    (item) =>
      item.path !== DASHBOARD_PATH && item.inMenu !== false && hasPermission(me, item.permission),
  );

  const quickActions = QUICK_ACTIONS.filter((action) => hasPermission(me, action.permission));

  const apiState = ping.isSuccess ? "ok" : ping.isError ? "down" : "loading";

  // P5-F2b (T3): sayfa başlığı → hızlı işlemler kutusu → göstergeler → modül kutusu (05 §5).
  // Tam dolgulu renkli karşılama kutusu ve gradyan yok; sistem durumu metinli etiket.
  return (
    <>
      <PageHeader
        title={t("home.welcome", { name: me?.fullName ?? "" })}
        subtitle={t("home.subtitle")}
        actions={
          <Chip size="small" color={API_CHIP[apiState]} label={t(`home.${API_LABEL[apiState]}`)} />
        }
      />
      <Stack spacing={2}>
        <SubscriptionNotice />
        {quickActions.length > 0 && (
          <SectionBox title={t("home.quickActions")} titleId={QUICK_TITLE_ID} tone="primary">
            <Stack
              role="group"
              aria-labelledby={QUICK_TITLE_ID}
              direction="row"
              spacing={1}
              useFlexGap
              sx={{ flexWrap: "wrap" }}
            >
              {quickActions.map((action) => (
                <Button key={action.to} variant="outlined" component={RouterLink} to={action.to}>
                  {t(action.label)}
                </Button>
              ))}
            </Stack>
          </SectionBox>
        )}
        <DashboardWidgets />
        <DashboardCharts />
        <SectionBox title={t("home.moduleList")}>
          <Box
            sx={{
              display: "grid",
              gap: 2,
              gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", lg: "repeat(3, 1fr)" },
            }}
          >
            {modules.map(({ path, label, Icon }) => (
              <Card key={path} variant="outlined">
                <CardActionArea component={RouterLink} to={path} sx={{ p: 2, height: "100%" }}>
                  <Stack direction="row" spacing={2}>
                    <Box sx={{ flexShrink: 0, display: "grid", color: "primary.main" }}>
                      <Icon />
                    </Box>
                    <Box sx={{ minWidth: 0 }}>
                      <Typography variant="subtitle1" component="h3">
                        {t(label)}
                      </Typography>
                      <Typography variant="body2" color="text.secondary">
                        {t(`home.modules.${path.slice(1)}`)}
                      </Typography>
                    </Box>
                  </Stack>
                </CardActionArea>
              </Card>
            ))}
          </Box>
        </SectionBox>
      </Stack>
    </>
  );
}
