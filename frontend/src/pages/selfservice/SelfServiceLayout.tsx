import LogoutIcon from "@mui/icons-material/Logout";
import NotificationsIcon from "@mui/icons-material/Notifications";
import SmartphoneIcon from "@mui/icons-material/Smartphone";
import WorkOutlineIcon from "@mui/icons-material/WorkOutline";
import { Alert, Badge, Box, Button, Paper, Stack, ThemeProvider, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { useAuthStore } from "../../auth/authStore";
import { activeNavPath } from "../../components/AppShell";
import { EmptyState } from "../../components/EmptyState";
import { SuspenseOutlet } from "../../components/lazyPage";
import { ModuleTab, ModuleTabs } from "../../components/ModuleTabs";
import { useUnreadCount } from "../../pwa/notifications";
import { EmergencyButton } from "../../pwa/EmergencyButton";
import { PwaNotices } from "../../pwa/PwaNotices";
import { QueueNotices, useDriverSignOut, useQueueLifecycle } from "../driver/QueueNotices";
import { driverTheme, TOKENS } from "../../theme";
import { DRIVER_APP_PATH, isDriverOnly, SELF_PATHS } from "./access";
import { isNotLinked, useSelfProfile } from "./api";

const TABS: ModuleTab[] = [
  { path: SELF_PATHS.summary, label: "driverSelf.tabs.summary" },
  { path: SELF_PATHS.trips, label: "driverSelf.tabs.trips" },
  { path: SELF_PATHS.earnings, label: "driverSelf.tabs.earnings" },
  { path: SELF_PATHS.assets, label: "driverSelf.tabs.assets" },
  { path: SELF_PATHS.documents, label: "driverSelf.tabs.documents" },
  { path: SELF_PATHS.advances, label: "driverSelf.tabs.advances" },
  { path: SELF_PATHS.leaves, label: "driverSelf.tabs.leaves" },
  { path: SELF_PATHS.settings, label: "driverSelf.tabs.settings" },
];

/** Hesabım ayarları iki adreste açılır: `/hesabim/ayarlar` ve (PWA ad düğmesi) `/account`. */
function activeTab(pathname: string): string | false {
  if (pathname === "/account") return SELF_PATHS.settings;
  const tabPaths = TABS.map((tab) => tab.path);
  // Özet kökü diğer sekmelerin öneki: yalnız tam eşleşmede seçilir.
  const match = activeNavPath(
    pathname,
    tabPaths.filter((path) => path !== SELF_PATHS.summary),
  );
  if (match) return match;
  return pathname === SELF_PATHS.summary || pathname === `${SELF_PATHS.summary}/`
    ? SELF_PATHS.summary
    : false;
}

/**
 * Sürücü "Hesabım" yalın kabuğu (P4b-F3b): ofis menüsü yok, telefon ölçülü tema (`driverTheme`),
 * sekmeler Özet · Seferlerim · Avanslarım · İzinlerim · Ayarlar. Sürücü kaydına bağlı olmayan
 * kullanıcı (403 `DRIVER_NOT_LINKED`) yalnız Ayarlar'ı kullanabilir; diğer sekmelerde açıklama görür.
 */
export function SelfServiceLayout() {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);
  const { pathname } = useLocation();
  const profile = useSelfProfile();
  const unread = useUnreadCount();
  const tab = activeTab(pathname);
  const notLinked = isNotLinked(profile.error);
  const showNotLinked = notLinked && tab !== SELF_PATHS.settings;

  // Hesabım'dan da acil kayıt ve mesaj kuyruğa girer; kuyruk burada da boşaltılır (SFR-F10-003).
  useQueueLifecycle();
  const signOut = useDriverSignOut();

  return (
    <ThemeProvider theme={driverTheme}>
      <Box sx={{ minHeight: "100vh", bgcolor: "background.default", pb: 4 }}>
        <Box
          component="header"
          sx={{
            px: 2,
            py: 1.5,
            bgcolor: TOKENS.topBar.background,
            color: TOKENS.topBar.text,
            boxShadow: TOKENS.depth.header,
          }}
        >
          <Stack
            direction="row"
            sx={{
              maxWidth: 720,
              mx: "auto",
              alignItems: "center",
              justifyContent: "space-between",
              flexWrap: "wrap",
              gap: 1,
            }}
          >
            <Box sx={{ minWidth: 0 }}>
              <Typography
                variant="h6"
                component="h1"
                sx={{ fontWeight: TOKENS.topBar.fontWeight, lineHeight: 1.2 }}
              >
                {t("driverSelf.title")}
              </Typography>
              <Typography
                variant="body2"
                sx={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}
              >
                {profile.data?.fullName ?? me?.fullName}
              </Typography>
            </Box>
            <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.5 }}>
              <Button
                color="inherit"
                component={RouterLink}
                to={`${DRIVER_APP_PATH}/notifications`}
                startIcon={
                  <Badge badgeContent={unread} color="error" max={99}>
                    <NotificationsIcon />
                  </Badge>
                }
              >
                {t("driver.nav.notifications")}
              </Button>
              <Button
                color="inherit"
                component={RouterLink}
                to={DRIVER_APP_PATH}
                startIcon={<SmartphoneIcon />}
              >
                {t("driverSelf.driverApp")}
              </Button>
              {!isDriverOnly(me) && (
                <Button
                  color="inherit"
                  component={RouterLink}
                  to="/"
                  startIcon={<WorkOutlineIcon />}
                >
                  {t("driverSelf.office")}
                </Button>
              )}
              <Button color="inherit" onClick={() => void signOut()} startIcon={<LogoutIcon />}>
                {t("driverSelf.logout")}
              </Button>
            </Stack>
          </Stack>
        </Box>
        <Box component="main" sx={{ maxWidth: 720, mx: "auto", px: 2, pt: 1.5 }}>
          <Paper
            variant="outlined"
            sx={{
              mb: 1.5,
              px: 1,
              borderRadius: 2,
              borderColor: TOKENS.divider,
              boxShadow: TOKENS.box.shadow,
              bgcolor: "#ffffff",
            }}
          >
            <ModuleTabs tabs={TABS} value={tab} label={t("driverSelf.tabsLabel")} />
          </Paper>
          <Stack spacing={1} sx={{ mb: 1 }}>
            <EmergencyButton />
            <PwaNotices />
            <QueueNotices />
          </Stack>
          <Alert severity="info" sx={{ mb: 2 }}>
            {t("driverSelf.emergency")}
          </Alert>
          {showNotLinked ? (
            <EmptyState
              title={t("driverSelf.notLinked.title")}
              description={t("driverSelf.notLinked.description")}
            />
          ) : (
            <SuspenseOutlet />
          )}
        </Box>
      </Box>
    </ThemeProvider>
  );
}
