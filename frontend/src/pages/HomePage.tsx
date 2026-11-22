import { Box, Button, Card, CardActionArea, Chip, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../api/client";
import { hasPermission, useAuthStore } from "../auth/authStore";
import { MODULE_ITEMS } from "../components/AppShell";
import { DashboardWidgets } from "./reports/DashboardWidgets";
import { SubscriptionNotice } from "./saas/SubscriptionPage";
import { BRAND } from "../theme";

const DASHBOARD_PATH = "/dashboard";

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

  return (
    <Stack spacing={3}>
      <Box
        sx={{
          p: { xs: 2.5, md: 4 },
          borderRadius: 4,
          color: "#fff",
          background: BRAND.backdrop,
          backgroundColor: BRAND.main,
        }}
      >
        <Typography variant="h5" component="h1">
          {t("home.welcome", { name: me?.fullName ?? "" })}
        </Typography>
        <Typography sx={{ mt: 0.5, opacity: 0.9 }}>{t("home.subtitle")}</Typography>
        <Chip
          size="small"
          sx={{ mt: 2, color: "#fff", bgcolor: "rgba(255,255,255,.18)" }}
          label={
            ping.isSuccess ? t("home.apiOk") : ping.isError ? t("home.apiDown") : t("home.loading")
          }
        />
      </Box>
      <SubscriptionNotice />
      {quickActions.length > 0 && (
        <Box component="section" role="group" aria-labelledby="hizli-islemler-baslik">
          <Typography
            id="hizli-islemler-baslik"
            variant="subtitle1"
            component="h2"
            sx={{ fontWeight: 700, mb: 1 }}
          >
            {t("home.quickActions")}
          </Typography>
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            {quickActions.map((action) => (
              <Button key={action.to} variant="outlined" component={RouterLink} to={action.to}>
                {t(action.label)}
              </Button>
            ))}
          </Stack>
        </Box>
      )}
      <DashboardWidgets />
      <Box
        sx={{
          display: "grid",
          gap: 2,
          gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", lg: "repeat(3, 1fr)" },
        }}
      >
        {modules.map(({ path, label, Icon }) => (
          <Card key={path} variant="outlined" sx={{ borderRadius: 3 }}>
            <CardActionArea component={RouterLink} to={path} sx={{ p: 2.5, height: "100%" }}>
              <Stack direction="row" spacing={2}>
                <Box
                  sx={{
                    width: 44,
                    height: 44,
                    flexShrink: 0,
                    display: "grid",
                    placeItems: "center",
                    borderRadius: "12px",
                    color: "#fff",
                    background: BRAND.gradient,
                  }}
                >
                  <Icon />
                </Box>
                <Box>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                    <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 700 }}>
                      {t(label)}
                    </Typography>
                  </Stack>
                  <Typography variant="body2" color="text.secondary">
                    {t(`home.modules.${path.slice(1)}`)}
                  </Typography>
                </Box>
              </Stack>
            </CardActionArea>
          </Card>
        ))}
      </Box>
    </Stack>
  );
}
