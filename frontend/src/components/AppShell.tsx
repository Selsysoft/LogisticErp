import AccountBalanceIcon from "@mui/icons-material/AccountBalance";
import AccountBalanceWalletIcon from "@mui/icons-material/AccountBalanceWallet";
import AdminPanelSettingsIcon from "@mui/icons-material/AdminPanelSettings";
import AssessmentIcon from "@mui/icons-material/Assessment";
import ForumIcon from "@mui/icons-material/Forum";
import BadgeIcon from "@mui/icons-material/Badge";
import CalculateIcon from "@mui/icons-material/Calculate";
import CardMembershipIcon from "@mui/icons-material/CardMembership";
import ChevronLeftIcon from "@mui/icons-material/ChevronLeft";
import ChevronRightIcon from "@mui/icons-material/ChevronRight";
import DashboardIcon from "@mui/icons-material/Dashboard";
import DirectionsCarIcon from "@mui/icons-material/DirectionsCar";
import DirectionsBusIcon from "@mui/icons-material/DirectionsBus";
import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import GroupIcon from "@mui/icons-material/Group";
import HandshakeIcon from "@mui/icons-material/Handshake";
import HistoryIcon from "@mui/icons-material/History";
import HubIcon from "@mui/icons-material/Hub";
import LocalShippingIcon from "@mui/icons-material/LocalShipping";
import LogoutIcon from "@mui/icons-material/Logout";
import MenuIcon from "@mui/icons-material/Menu";
import PaymentsIcon from "@mui/icons-material/Payments";
import PeopleAltIcon from "@mui/icons-material/PeopleAlt";
import PersonIcon from "@mui/icons-material/Person";
import PublicIcon from "@mui/icons-material/Public";
import RequestQuoteIcon from "@mui/icons-material/RequestQuote";
import SmartphoneIcon from "@mui/icons-material/Smartphone";
import CalendarMonthIcon from "@mui/icons-material/CalendarMonth";
import TravelExploreIcon from "@mui/icons-material/TravelExplore";
import WarehouseIcon from "@mui/icons-material/Warehouse";
import {
  alpha,
  AppBar,
  Box,
  Button,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItem,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  ListSubheader,
  Menu,
  MenuItem,
  Tooltip,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import type { SvgIconComponent } from "@mui/icons-material";
import { useState } from "react";
import type { MouseEvent } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { SuspenseOutlet } from "./lazyPage";
import { hasPermission, useAuthStore } from "../auth/authStore";
import { TOKENS } from "../theme";
import { SELF_SERVICE_PATH } from "../pages/selfservice/access";
import { visuallyHidden } from "./a11y";
import { AlertBell } from "../pages/fleet/alerts/AlertBell";
import { ActiveCompanySwitcher } from "./ActiveCompanySwitcher";
import { BrandLogo } from "./BrandLogo";

/** Daraltılmış ray tercihi (yalnız bu tarayıcı; "1" = ray). */
export const RAIL_STORAGE_KEY = "blackrose.shell.rail";

const TOP_BAR = TOKENS.topBar.height;
const MENU = TOKENS.sideMenu;
const MENU_ID = "ana-menu";
const CONTENT_ID = "icerik";
const USER_MENU_ID = "kullanici-menusu";

/** Yan menü bölümleri, çizim sırasıyla (DA-T T2). */
const SECTIONS = ["general", "finance", "logistics", "insight", "admin"] as const;
type Section = (typeof SECTIONS)[number];

type NavItem = {
  path: string;
  label: string;
  permission?: string;
  Icon: SvgIconComponent;
  section: Section;
  /**
   * false: ofis yan menüsünde ve ana sayfa kartlarında çizilmez (P4b-F0: `/driver` sürücü PWA'sı
   * kullanıcı menüsüne taşındı). Öğe MODULE_ITEMS'ta kalır: rol açılış yolu seçeneği ve rota.
   */
  inMenu?: boolean;
};

/** Modül bağlantıları. Metinler ve hedefler e2e seçicileridir; değiştirilmez. */
export const MODULE_ITEMS: NavItem[] = [
  { path: "/dashboard", label: "nav.dashboard", Icon: DashboardIcon, section: "general" },
  {
    path: "/finance",
    label: "nav.finance",
    permission: "FINANCE_VIEW",
    Icon: AccountBalanceIcon,
    section: "finance",
  },
  {
    path: "/zto-finans",
    label: "nav.ztoFinance",
    permission: "FINANCE_VIEW",
    Icon: AccountBalanceWalletIcon,
    section: "finance",
  },
  {
    path: "/operations",
    label: "nav.operations",
    permission: "SHIPMENT_VIEW",
    Icon: LocalShippingIcon,
    section: "logistics",
  },
  // Şoför Masası (sofor.md SFR-070, SFR-031 c): tüm ofis rolleri; sunucu şoför-yalnızı reddeder.
  {
    path: "/driver-desk",
    label: "nav.driverDesk",
    Icon: ForumIcon,
    section: "logistics",
  },
  // P4b-F0 sırası: Operasyon · (Araçlar · Sürücüler) · Filo · Satış/CRM · Depo · Gümrük.
  {
    path: "/fleet",
    label: "nav.fleet",
    permission: "FLEET_VIEW",
    Icon: DirectionsCarIcon,
    section: "logistics",
  },
  {
    path: "/personnel",
    label: "nav.personnel",
    permission: "PERSONNEL_VIEW",
    Icon: PeopleAltIcon,
    section: "logistics",
  },
  {
    path: "/crm",
    label: "nav.crm",
    permission: "CRM_VIEW",
    Icon: HandshakeIcon,
    section: "logistics",
  },
  {
    path: "/warehouse",
    label: "nav.warehouse",
    permission: "WAREHOUSE_VIEW",
    Icon: WarehouseIcon,
    section: "logistics",
  },
  {
    path: "/customs",
    label: "nav.customs",
    permission: "CUSTOMS_VIEW",
    Icon: PublicIcon,
    section: "logistics",
  },
  {
    path: "/driver",
    label: "nav.driver",
    permission: "DRIVER_APP",
    Icon: BadgeIcon,
    section: "logistics",
    inMenu: false,
  },
  {
    path: "/integrations",
    label: "nav.integrations",
    permission: "INTEGRATION_VIEW",
    Icon: HubIcon,
    section: "insight",
  },
  {
    path: "/reports",
    label: "nav.reports",
    permission: "REPORT_VIEW",
    Icon: AssessmentIcon,
    section: "insight",
  },
];

const ADMIN_ITEMS: NavItem[] = [
  {
    path: "/users",
    label: "nav.users",
    permission: "USER_VIEW",
    Icon: GroupIcon,
    section: "admin",
  },
  {
    path: "/roles",
    label: "nav.roles",
    permission: "ROLE_MANAGE",
    Icon: AdminPanelSettingsIcon,
    section: "admin",
  },
  {
    path: "/audit",
    label: "nav.audit",
    permission: "AUDIT_VIEW",
    Icon: HistoryIcon,
    section: "admin",
  },
  {
    path: "/subscription",
    label: "nav.subscription",
    permission: "SUBSCRIPTION_VIEW",
    Icon: CardMembershipIcon,
    section: "admin",
  },
];

/**
 * Lojistik bölümünde Filo sekmelerine kısayollar (P4b-F0, kullanıcı kararları 3 ve 5): "Araçlar" ve
 * "Sürücüler" Filo içinde sekme olarak da kalır. MODULE_ITEMS'ta değildir (ayrı rota/ana sayfa kartı
 * ya da açılış yolu üretmez); menüde Operasyon'dan sonra çizilir.
 */
const FLEET_SHORTCUTS: NavItem[] = [
  {
    path: "/fleet/vehicles",
    label: "nav.vehicles",
    permission: "FLEET_VIEW",
    Icon: DirectionsBusIcon,
    section: "logistics",
  },
  {
    path: "/fleet/drivers",
    label: "nav.drivers",
    permission: "FLEET_VIEW",
    Icon: BadgeIcon,
    section: "logistics",
  },
  // K12b (14 §6): "Sefer Hesabı" tur listesine kısayol.
  {
    path: "/fleet/tours",
    label: "nav.tours",
    permission: "FLEET_VIEW",
    Icon: CalculateIcon,
    section: "logistics",
  },
];

/** Personel altındaki maaş ekranları (P8-F0); menüde yalnız PAYROLL_VIEW sahibine görünür. */
const PERSONNEL_SHORTCUTS: NavItem[] = [
  {
    path: "/personnel/salary",
    label: "nav.salary",
    permission: "PAYROLL_VIEW",
    Icon: PaymentsIcon,
    section: "logistics",
  },
  {
    path: "/personnel/payroll",
    label: "nav.payroll",
    permission: "PAYROLL_VIEW",
    Icon: RequestQuoteIcon,
    section: "logistics",
  },
  {
    path: "/personnel/per-diem",
    label: "nav.perDiem",
    permission: "PAYROLL_VIEW",
    Icon: TravelExploreIcon,
    section: "logistics",
  },
  {
    path: "/personnel/timesheet",
    label: "nav.timesheet",
    permission: "PERSONNEL_VIEW",
    Icon: CalendarMonthIcon,
    section: "logistics",
  },
];

const NAV_ITEMS = [
  ...MODULE_ITEMS.filter((item) => item.inMenu !== false).flatMap((item) =>
    item.path === "/operations"
      ? [item, ...FLEET_SHORTCUTS]
      : item.path === "/personnel"
        ? [item, ...PERSONNEL_SHORTCUTS]
        : [item],
  ),
  ...ADMIN_ITEMS,
];

/** Kullanıcı menüsündeki sürücü uygulaması bağlantısı (MODULE_ITEMS'taki `/driver` öğesi). */
const DRIVER_APP_ITEM = MODULE_ITEMS.find((item) => item.path === "/driver")!;

/**
 * Etkin menü öğesi: adres öğenin yoluna eşit ya da altındaysa eşleşir; birden çok eşleşmede en uzun
 * yol kazanır (/fleet/drivers'ta yalnız "Sürücüler", /fleet/expenses'ta "Filo" seçili).
 */
export function activeNavPath(pathname: string, paths: readonly string[]): string | undefined {
  return paths
    .filter((path) => pathname === path || pathname.startsWith(`${path}/`))
    .reduce<string | undefined>(
      (best, path) => (best === undefined || path.length > best.length ? path : best),
      undefined,
    );
}

/** Uygulama sürümü: vite.config.ts derlemede tanımlar (commit · tarih); tanımsızsa "geliştirme". */
const APP_VERSION = (import.meta.env.VITE_APP_VERSION as string | undefined) || undefined;

function readRail(): boolean {
  try {
    return window.localStorage.getItem(RAIL_STORAGE_KEY) === "1";
  } catch {
    return false;
  }
}

function writeRail(rail: boolean) {
  try {
    window.localStorage.setItem(RAIL_STORAGE_KEY, rail ? "1" : "0");
  } catch {
    // Yerel depo kapalı (gizli pencere vb.): tercih yalnız bu oturumda geçerli.
  }
}

export function AppShell() {
  const { t } = useTranslation();
  const theme = useTheme();
  const isWide = useMediaQuery(theme.breakpoints.up("md"));
  const [open, setOpen] = useState(false);
  const [rail, setRail] = useState(readRail);
  const [userAnchor, setUserAnchor] = useState<HTMLElement | null>(null);
  const location = useLocation();
  const me = useAuthStore((state) => state.me);
  const logout = useAuthStore((state) => state.logout);

  const collapsed = isWide && rail;
  const menuWidth = collapsed ? MENU.railWidth : MENU.width;

  const toggleRail = () => {
    const next = !rail;
    setRail(next);
    writeRail(next);
  };

  const visibleItems = NAV_ITEMS.filter((item) => hasPermission(me, item.permission));
  const activePath = activeNavPath(
    location.pathname,
    visibleItems.map((item) => item.path),
  );
  const isActive = (path: string) => path === activePath;

  const renderNav = (asRail: boolean) => (
    <Box component="nav" id={MENU_ID} aria-label={t("nav.mainMenu")} sx={{ pb: 1 }}>
      {SECTIONS.map((section) => {
        const items = visibleItems.filter((item) => item.section === section);
        if (items.length === 0) return null;
        const headingId = `${MENU_ID}-${section}`;
        return (
          <List
            key={section}
            disablePadding
            aria-labelledby={headingId}
            sx={
              asRail
                ? { "&:not(:first-of-type)": { borderTop: `1px solid ${MENU.sectionBackground}` } }
                : undefined
            }
            subheader={
              <ListSubheader
                id={headingId}
                disableSticky
                sx={
                  asRail
                    ? visuallyHidden
                    : {
                        bgcolor: MENU.sectionBackground,
                        color: MENU.sectionText,
                        fontSize: 11,
                        fontWeight: 600,
                        letterSpacing: "0.04em",
                        textTransform: "uppercase",
                        lineHeight: "28px",
                        px: 2,
                      }
                }
              >
                {t(`nav.sections.${section}`)}
              </ListSubheader>
            }
          >
            {items.map((item) => {
              const label = t(item.label);
              const active = isActive(item.path);
              const link = (
                <ListItemButton
                  component={RouterLink}
                  to={item.path}
                  selected={active}
                  aria-current={active ? "page" : undefined}
                  aria-label={asRail ? label : undefined}
                  onClick={() => setOpen(false)}
                  sx={{
                    minHeight: 40,
                    borderRadius: 0,
                    color: MENU.link,
                    borderLeft: `${MENU.activeStripeWidth}px solid transparent`,
                    justifyContent: asRail ? "center" : "flex-start",
                    px: asRail ? 0 : 2,
                    "& .MuiListItemIcon-root": {
                      color: "inherit",
                      minWidth: asRail ? 0 : 36,
                    },
                    "&:hover": {
                      color: MENU.activeText,
                      backgroundColor: alpha(MENU.activeText, 0.06),
                    },
                    "&.Mui-selected, &.Mui-selected:hover": {
                      color: MENU.activeText,
                      fontWeight: 600,
                      borderLeftColor: MENU.activeStripe,
                      backgroundColor: MENU.sectionBackground,
                    },
                    // Koyu zeminde odak halkası beyaz (≥ 3:1).
                    "&.Mui-focusVisible": {
                      outline: `2px solid ${MENU.activeText}`,
                      outlineOffset: -2,
                    },
                  }}
                >
                  <ListItemIcon>
                    <item.Icon fontSize="small" />
                  </ListItemIcon>
                  {!asRail && (
                    <ListItemText
                      primary={label}
                      primaryTypographyProps={{ fontWeight: "inherit", fontSize: TOKENS.font.size }}
                    />
                  )}
                </ListItemButton>
              );
              return (
                <ListItem key={item.path} disablePadding>
                  {asRail ? (
                    <Tooltip title={label} placement="right">
                      {link}
                    </Tooltip>
                  ) : (
                    link
                  )}
                </ListItem>
              );
            })}
          </List>
        );
      })}
    </Box>
  );

  const userMenuOpen = Boolean(userAnchor);
  const closeUserMenu = () => setUserAnchor(null);

  const skipToContent = (event: MouseEvent<HTMLAnchorElement>) => {
    event.preventDefault();
    document.getElementById(CONTENT_ID)?.focus();
  };

  // Yazdırmada uygulama kabuğu (üst çubuk, yan menü, üst boşluk) basılmaz; içerik tam genişlik
  // (12.8 §5.3, OK-12.8-14: Finans Raporları "Yazdır / PDF", Hızlı Bakiye Özeti window.print()).
  return (
    <Box sx={{ display: "flex", "@media print": { display: "block" } }}>
      <Box
        component="a"
        href={`#${CONTENT_ID}`}
        onClick={skipToContent}
        sx={{
          position: "fixed",
          left: 8,
          top: -100,
          zIndex: (z) => z.zIndex.tooltip + 1,
          px: 2,
          py: 1,
          bgcolor: TOKENS.box.background,
          color: TOKENS.primary.dark,
          fontWeight: 600,
          borderRadius: `${TOKENS.radius}px`,
          boxShadow: TOKENS.box.shadow,
          "&:focus": { top: 8 },
          displayPrint: "none",
        }}
      >
        {t("nav.skipToContent")}
      </Box>
      <AppBar
        component="header"
        position="fixed"
        color="primary"
        sx={{ zIndex: (z) => z.zIndex.drawer + 1, displayPrint: "none" }}
      >
        <Box
          data-testid="app-top-bar"
          sx={{
            height: TOP_BAR,
            display: "flex",
            alignItems: "center",
            gap: 1,
            pr: 1,
            fontWeight: TOKENS.topBar.fontWeight,
          }}
        >
          {isWide ? (
            <>
              <Box
                data-testid="app-logo-box"
                sx={{
                  width: menuWidth,
                  height: TOP_BAR,
                  flexShrink: 0,
                  display: "flex",
                  alignItems: "center",
                  justifyContent: collapsed ? "center" : "flex-start",
                  px: collapsed ? 0 : 2,
                  boxSizing: "border-box",
                  backgroundColor: TOKENS.logoBox.background,
                  transition: theme.transitions.create("width"),
                }}
              >
                <BrandLogo onDark size={collapsed ? 24 : 30} compact={collapsed} />
              </Box>
              <IconButton
                color="inherit"
                aria-label={collapsed ? t("nav.expand") : t("nav.collapse")}
                aria-expanded={!collapsed}
                aria-controls={MENU_ID}
                onClick={toggleRail}
              >
                {collapsed ? <ChevronRightIcon /> : <ChevronLeftIcon />}
              </IconButton>
            </>
          ) : (
            <>
              <IconButton
                color="inherit"
                aria-label={t("nav.menu")}
                aria-expanded={open}
                onClick={() => setOpen(!open)}
                sx={{ ml: 1 }}
              >
                <MenuIcon />
              </IconButton>
              <Box sx={{ display: "flex" }}>
                <BrandLogo onDark size={28} />
              </Box>
            </>
          )}
          <Box sx={{ flexGrow: 1 }} />
          {hasPermission(me, "FLEET_VIEW") && <AlertBell />}
          <ActiveCompanySwitcher />
          <Button
            id="user-menu-button"
            color="inherit"
            aria-haspopup="true"
            aria-expanded={userMenuOpen}
            aria-controls={userMenuOpen ? USER_MENU_ID : undefined}
            endIcon={<ExpandMoreIcon />}
            onClick={(event) => setUserAnchor(event.currentTarget)}
            sx={{ minWidth: 0 }}
          >
            <Box
              component="span"
              sx={{ maxWidth: 160, overflow: "hidden", textOverflow: "ellipsis" }}
            >
              {isWide ? me?.fullName : t("nav.account")}
            </Box>
          </Button>
          <Menu
            id={USER_MENU_ID}
            anchorEl={userAnchor}
            open={userMenuOpen}
            onClose={closeUserMenu}
            anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
            transformOrigin={{ vertical: "top", horizontal: "right" }}
            MenuListProps={{ "aria-labelledby": "user-menu-button" }}
          >
            <MenuItem component={RouterLink} to="/account" onClick={closeUserMenu}>
              <ListItemIcon>
                <PersonIcon fontSize="small" />
              </ListItemIcon>
              {t("nav.account")}
            </MenuItem>
            {hasPermission(me, DRIVER_APP_ITEM.permission) && (
              <MenuItem component={RouterLink} to={DRIVER_APP_ITEM.path} onClick={closeUserMenu}>
                <ListItemIcon>
                  <SmartphoneIcon fontSize="small" />
                </ListItemIcon>
                {t(DRIVER_APP_ITEM.label)}
              </MenuItem>
            )}
            {/* P4b-F3b: bağlı sürücüsü olan ofis kullanıcısı kendi Hesabım'ına buradan gider. */}
            {!!me?.linkedDriverId && hasPermission(me, DRIVER_APP_ITEM.permission) && (
              <MenuItem component={RouterLink} to={SELF_SERVICE_PATH} onClick={closeUserMenu}>
                <ListItemIcon>
                  <BadgeIcon fontSize="small" />
                </ListItemIcon>
                {t("driverSelf.menu")}
              </MenuItem>
            )}
            <MenuItem
              onClick={() => {
                closeUserMenu();
                void logout();
              }}
            >
              <ListItemIcon>
                <LogoutIcon fontSize="small" />
              </ListItemIcon>
              {t("nav.logout")}
            </MenuItem>
            <Divider />
            <Typography
              component="li"
              role="presentation"
              variant="caption"
              sx={{ display: "block", px: 2, py: 0.5, color: "text.secondary" }}
            >
              {t("nav.version", { version: APP_VERSION ?? t("nav.versionDev") })}
            </Typography>
          </Menu>
        </Box>
      </AppBar>
      <Drawer
        variant={isWide ? "permanent" : "temporary"}
        open={isWide || open}
        onClose={() => setOpen(false)}
        sx={{
          width: isWide ? menuWidth : undefined,
          flexShrink: 0,
          displayPrint: "none",
          transition: theme.transitions.create("width"),
          "& .MuiDrawer-paper": {
            width: isWide ? menuWidth : MENU.width,
            boxSizing: "border-box",
            overflowX: "hidden",
            borderRight: "none",
            backgroundColor: MENU.background,
            color: MENU.link,
            transition: theme.transitions.create("width"),
          },
        }}
      >
        <Box aria-hidden sx={{ height: TOP_BAR, flexShrink: 0 }} />
        {renderNav(collapsed)}
      </Drawer>
      <Box
        component="main"
        id={CONTENT_ID}
        tabIndex={-1}
        sx={{
          flexGrow: 1,
          minWidth: 0,
          p: `${TOKENS.content.padding}px`,
          "@media print": { p: 0 },
        }}
      >
        <Box aria-hidden sx={{ height: TOP_BAR, displayPrint: "none" }} />
        <SuspenseOutlet />
      </Box>
    </Box>
  );
}
