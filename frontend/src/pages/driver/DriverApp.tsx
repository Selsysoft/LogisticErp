import AccountCircleOutlinedIcon from "@mui/icons-material/AccountCircleOutlined";
import ChatBubbleOutlineIcon from "@mui/icons-material/ChatBubbleOutline";
import LocalShippingOutlinedIcon from "@mui/icons-material/LocalShippingOutlined";
import LogoutIcon from "@mui/icons-material/Logout";
import NotificationsNoneOutlinedIcon from "@mui/icons-material/NotificationsNoneOutlined";
import ReceiptLongOutlinedIcon from "@mui/icons-material/ReceiptLongOutlined";
import {
  Alert,
  Box,
  Button,
  Card,
  CardActionArea,
  Chip,
  FormControlLabel,
  Paper,
  Stack,
  Switch,
  ThemeProvider,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { SuspenseOutlet } from "../../components/lazyPage";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { ErrorState } from "../../components/ErrorState";
import { FilePreviewDialog, type PreviewFileTarget } from "../../components/FilePreviewDialog";
import { useUnreadCount } from "../../pwa/notifications";
import { EmergencyButton } from "../../pwa/EmergencyButton";
import { PwaNotices } from "../../pwa/PwaNotices";
import { useDriverChatUnread } from "../chat/chatApi";
import { ContextChatButton } from "../chat/ContextChatButton";
import { BRAND, driverTheme, TOKENS } from "../../theme";
import { formatAmount, formatDate, QueryState } from "../finance/common";
import { formatDateTime } from "../operations/common";
import {
  currentPosition,
  locationEnabled,
  setLocationEnabled,
  useDriverQueue,
} from "./driverQueue";
import { effectiveStatus, readThrough } from "./offlineQueue";
import { QueueNotices, StaleNotice, useDriverSignOut, useQueueLifecycle } from "./QueueNotices";
import { SELF_SERVICE_PATH } from "../selfservice/access";
import {
  SelfListFilterBar,
  SelfListPagination,
  useSelfListFilter,
} from "../selfservice/SelfListControls";
import { ExpenseDialog } from "./ExpenseDialog";
import { MyExpense, Trip } from "./types";

const REFRESH_MILLIS = 60_000;
const POSITION_MILLIS = 5 * 60_000;
const ACTIVE_TOUCH = { minHeight: 48 };

export function useTrips() {
  const owner = useDriverQueue((state) => state.owner);
  const store = useDriverQueue((state) => state.store);
  return useQuery({
    queryKey: ["driver", "trips"],
    enabled: !!owner,
    networkMode: "always",
    refetchInterval: REFRESH_MILLIS,
    retry: false,
    queryFn: async () => {
      const read = await readThrough(store, owner!, "trips", () => apiGet<Trip[]>("/driver/trips"));
      return { trips: read.value, stale: read.stale, savedAt: read.savedAt };
    },
  });
}

export function DriverLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const me = useAuthStore((state) => state.me);
  useQueueLifecycle();
  const signOut = useDriverSignOut();
  const trips = useTrips();
  const unread = useUnreadCount();
  const chatUnread = useDriverChatUnread().data?.count ?? 0;
  const [sharing, setSharing] = useState(locationEnabled());
  const known = useRef<Set<string> | null>(null);
  const [newTrip, setNewTrip] = useState(false);

  const list = trips.data?.trips;
  useEffect(() => {
    if (!list) {
      return;
    }
    const ids = new Set(list.map((trip) => trip.id));
    if (known.current && [...ids].some((id) => !known.current?.has(id))) {
      setNewTrip(true);
    }
    known.current = ids;
  }, [list]);

  const roadTrips = (list ?? []).filter(
    (trip) => trip.status === "LOADED" || trip.status === "IN_TRANSIT",
  );
  // Takip cihazlı araçta telefondan paylaşım yok (sofor.md SFR-040 c); cihazsız araçta isteğe bağlı.
  const onRoad = roadTrips.some((trip) => !trip.trackedByDevice);
  const sharingOffered = roadTrips.length === 0 || onRoad;
  useEffect(() => {
    if (!sharing || !onRoad) {
      return;
    }
    const report = async () => {
      const position = await currentPosition();
      if (position) {
        // Konum kuyruğa girmez: geciken konumun takip için değeri yoktur.
        await apiRequest("POST", "/driver/positions", {
          ...position,
          recordedAt: new Date().toISOString(),
        }).catch(() => undefined);
      }
    };
    void report();
    const timer = window.setInterval(() => void report(), POSITION_MILLIS);
    return () => window.clearInterval(timer);
  }, [sharing, onRoad]);

  const navButton = (path: string, label: string, active: boolean, icon: React.ReactNode) => (
    <Button
      component={RouterLink}
      to={path}
      variant="text"
      startIcon={icon}
      sx={{
        ...ACTIVE_TOUCH,
        whiteSpace: "nowrap",
        flexShrink: 0,
        borderRadius: 1.5,
        px: 1.5,
        fontWeight: active ? 700 : 500,
        color: active ? TOKENS.primary.dark : "text.secondary",
        bgcolor: active ? "#eff6ff" : "transparent",
        borderBottom: active ? `2.5px solid ${TOKENS.primary.main}` : "2.5px solid transparent",
        "&:hover": {
          bgcolor: active ? "#e0efff" : "#f8fafc",
        },
      }}
    >
      {label}
    </Button>
  );

  // Sürücü kökü: ana temanın sıkı ölçüleri yerine telefon ölçüleri (medium alan, ≥ 48 px düğme).
  return (
    <ThemeProvider theme={driverTheme}>
      <Box sx={{ minHeight: "100vh", bgcolor: "background.default", pb: 4 }}>
        <Box
          component="header"
          sx={{
            px: 2,
            py: 1.25,
            color: "#fff",
            background: BRAND.gradient,
            boxShadow: TOKENS.depth.header,
          }}
        >
          <Stack
            direction="row"
            sx={{
              maxWidth: 640,
              mx: "auto",
              justifyContent: "space-between",
              alignItems: "center",
              gap: 1,
            }}
          >
            {/* Ad, Hesabım'a gider: şifre, 2FA ve e-posta tercihleri orada. */}
            <Button
              color="inherit"
              component={RouterLink}
              to="/account"
              sx={{
                typography: "h6",
                fontWeight: 700,
                textTransform: "none",
                px: 0,
                minWidth: 0,
                overflow: "hidden",
                textOverflow: "ellipsis",
                whiteSpace: "nowrap",
              }}
            >
              {me?.fullName}
            </Button>
            <Button
              color="inherit"
              size="small"
              startIcon={<LogoutIcon />}
              onClick={() => void signOut()}
              sx={{ whiteSpace: "nowrap", flexShrink: 0 }}
            >
              {t("nav.logout")}
            </Button>
          </Stack>
        </Box>
        <Stack spacing={2} sx={{ p: { xs: 1.5, sm: 2 }, maxWidth: 640, mx: "auto" }}>
          <Paper
            variant="outlined"
            sx={{
              px: 0.75,
              py: 0.5,
              borderRadius: 2,
              borderColor: TOKENS.divider,
              boxShadow: TOKENS.box.shadow,
              bgcolor: "#ffffff",
              overflowX: "auto",
            }}
          >
            <Stack
              direction="row"
              spacing={0.5}
              sx={{ alignItems: "center", minWidth: "max-content" }}
            >
              {navButton(
                "/driver",
                t("driver.nav.trips"),
                pathname === "/driver" || pathname.startsWith("/driver/trips/"),
                <LocalShippingOutlinedIcon fontSize="small" />,
              )}
              {navButton(
                "/driver/expenses",
                t("driver.nav.expenses"),
                pathname.startsWith("/driver/expenses"),
                <ReceiptLongOutlinedIcon fontSize="small" />,
              )}
              {navButton(
                "/driver/messages",
                chatUnread > 0
                  ? t("driver.nav.messagesCount", { count: chatUnread })
                  : t("driver.nav.messages"),
                pathname.startsWith("/driver/messages"),
                <ChatBubbleOutlineIcon fontSize="small" />,
              )}
              {navButton(
                "/driver/notifications",
                unread > 0
                  ? t("driver.nav.notificationsCount", { count: unread })
                  : t("driver.nav.notifications"),
                pathname.startsWith("/driver/notifications"),
                <NotificationsNoneOutlinedIcon fontSize="small" />,
              )}
              {/* Kişisel ve finans işleri Hesabım'da (sofor.md SFR-001 b). */}
              {navButton(
                SELF_SERVICE_PATH,
                t("driver.nav.account"),
                false,
                <AccountCircleOutlinedIcon fontSize="small" />,
              )}
            </Stack>
          </Paper>
          <EmergencyButton shipmentId={roadTrips[0]?.id ?? null} />
          <PwaNotices />
          {trips.data?.stale && <StaleNotice savedAt={trips.data.savedAt} />}
          {newTrip && (
            <Alert severity="info" onClose={() => setNewTrip(false)}>
              {t("driver.newTrip")}
            </Alert>
          )}
          <QueueNotices />
          <SuspenseOutlet />
          {sharingOffered && (
            <Card
              variant="outlined"
              sx={{
                p: 2,
                borderRadius: 2,
                borderColor: TOKENS.divider,
                boxShadow: TOKENS.box.shadow,
                bgcolor: "#ffffff",
              }}
            >
              <FormControlLabel
                label={t("driver.location.toggle")}
                control={
                  <Switch
                    checked={sharing}
                    onChange={(event) => {
                      setLocationEnabled(event.target.checked);
                      setSharing(event.target.checked);
                    }}
                  />
                }
              />
              <Typography variant="body2" color="text.secondary">
                {t("driver.location.note")}
              </Typography>
            </Card>
          )}
        </Stack>
      </Box>
    </ThemeProvider>
  );
}

export function DriverTripsPage() {
  const { t } = useTranslation();
  const trips = useTrips();
  const ops = useDriverQueue((state) => state.ops);
  const allTrips = trips.data?.trips;
  const list = useSelfListFilter(allTrips, {
    dateOf: (trip) => trip.plannedPickup,
    searchOf: (trip) => [trip.number, trip.origin, trip.destination].filter(Boolean).join(" "),
  });
  return (
    <Stack spacing={2}>
      <Typography variant="h5" component="h1">
        {t("driver.nav.trips")}
      </Typography>
      <QueryState isPending={trips.isPending} error={trips.error} />
      {allTrips?.length === 0 && <Typography>{t("driver.noTrips")}</Typography>}
      {allTrips && allTrips.length > 0 && (
        <SelfListFilterBar
          from={list.from}
          onFromChange={list.setFrom}
          to={list.to}
          onToChange={list.setTo}
          query={list.query}
          onQueryChange={list.setQuery}
          pageSize={list.pageSize}
          onPageSizeChange={list.setPageSize}
          hasFilter={list.hasFilter}
          onClear={list.clear}
        />
      )}
      {list.pageItems.map((trip) => (
        <Card
          key={trip.id}
          variant="outlined"
          sx={{
            borderRadius: 2,
            borderColor: TOKENS.divider,
            borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
            boxShadow: TOKENS.box.shadow,
            bgcolor: "#ffffff",
          }}
        >
          <CardActionArea component={RouterLink} to={`/driver/trips/${trip.id}`} sx={{ p: 2 }}>
            <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center" }}>
              <Typography sx={{ fontWeight: 700 }}>{trip.number}</Typography>
              <Chip
                size="small"
                label={t(`operations.status.${effectiveStatus(trip.status, trip.id, ops)}`)}
              />
            </Stack>
            <Typography>
              {trip.origin} → {trip.destination}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {formatDateTime(trip.plannedPickup)}
            </Typography>
          </CardActionArea>
        </Card>
      ))}
      {allTrips && allTrips.length > 0 && (
        <SelfListPagination
          total={list.total}
          start={list.start}
          end={list.end}
          page={list.page}
          totalPages={list.totalPages}
          onPageChange={list.setPage}
          hasFilter={list.hasFilter}
        />
      )}
    </Stack>
  );
}

export function DriverExpensesPage() {
  const { t } = useTranslation();
  const [resubmit, setResubmit] = useState<MyExpense | null>(null);
  const [preview, setPreview] = useState<PreviewFileTarget | null>(null);
  const expenses = useQuery({
    queryKey: ["driver", "expenses"],
    queryFn: () => apiGet<MyExpense[]>("/driver/expenses"),
    networkMode: "always",
    retry: false,
  });
  const list = useSelfListFilter(expenses.data, {
    dateOf: (row) => row.date,
    searchOf: (row) =>
      [
        t(`driver.expenseKind.${row.kind}`),
        row.description,
        row.reviewNote,
        row.money.amount,
        row.money.currency,
      ]
        .filter(Boolean)
        .join(" "),
  });
  return (
    <Stack spacing={2}>
      <Typography variant="h5" component="h1">
        {t("driver.nav.expenses")}
      </Typography>
      {expenses.isError && <ErrorState error={expenses.error} />}
      {expenses.data?.length === 0 && <Typography>{t("driver.noExpenses")}</Typography>}
      {expenses.data && expenses.data.length > 0 && (
        <SelfListFilterBar
          from={list.from}
          onFromChange={list.setFrom}
          to={list.to}
          onToChange={list.setTo}
          query={list.query}
          onQueryChange={list.setQuery}
          pageSize={list.pageSize}
          onPageSizeChange={list.setPageSize}
          hasFilter={list.hasFilter}
          onClear={list.clear}
        />
      )}
      {list.pageItems.map((row) => (
        <Card
          key={row.id}
          variant="outlined"
          sx={{
            p: 2,
            borderRadius: 2,
            borderColor: TOKENS.divider,
            borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
            boxShadow: TOKENS.box.shadow,
            bgcolor: "#ffffff",
          }}
        >
          <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center" }}>
            <Typography sx={{ fontWeight: 700 }}>
              {formatAmount(row.money.amount)} {row.money.currency}
            </Typography>
            <Chip size="small" label={t(`driver.expenseStatus.${row.status}`)} />
          </Stack>
          <Typography variant="body2">
            {t(`driver.expenseKind.${row.kind}`)} · {formatDate(row.date)}
          </Typography>
          {row.description && <Typography variant="body2">{row.description}</Typography>}
          {row.reviewNote && (
            <Typography variant="body2" color="error">
              {row.reviewNote}
            </Typography>
          )}
          <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap", mt: 0.5 }}>
            {row.afterClose && (
              <Chip size="small" color="warning" label={t("driver.expense.afterClose")} />
            )}
            {row.resubmitsId && <Chip size="small" label={t("driver.expense.isResubmit")} />}
            {row.resubmitted && <Chip size="small" label={t("driver.expense.resubmitted")} />}
          </Stack>
          {(row.fileIds?.length ?? 0) > 0 && (
            <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap", mt: 0.5 }}>
              {row.fileIds?.map((fileId, index) => (
                <Button
                  key={fileId}
                  size="small"
                  variant="outlined"
                  onClick={() =>
                    setPreview({
                      path: `/driver/expenses/${row.id}/files/${fileId}`,
                      title: `${t(`driver.expenseKind.${row.kind}`)} · ${t("driver.expense.image", { n: index + 1 })}`,
                      fallbackName: `masraf-${index + 1}.jpg`,
                    })
                  }
                >
                  {t("driver.expense.image", { n: index + 1 })}
                </Button>
              ))}
            </Stack>
          )}
          {(row.history?.length ?? 0) > 0 && (
            <Box component="ol" aria-label={t("driver.expense.history")} sx={{ pl: 2.5, my: 1 }}>
              {row.history?.map((entry, index) => (
                <li key={`${entry.action}-${index}`}>
                  <Typography variant="caption">
                    {t(`driver.expenseAction.${entry.action}`)} · {formatDateTime(entry.at)}
                    {entry.note ? ` · ${entry.note}` : ""}
                  </Typography>
                </li>
              ))}
            </Box>
          )}
          {row.status === "REJECTED" && row.resubmitted === false && (
            <Button
              size="small"
              variant="contained"
              onClick={() => setResubmit(row)}
              sx={{ mt: 1 }}
            >
              {t("driver.expense.resubmit")}
            </Button>
          )}
          <ContextChatButton
            title={`${t("chat.context")} · ${t(`driver.expenseKind.${row.kind}`)}`}
            scope={{ side: "driver", contextType: "DRIVER_EXPENSE", contextId: row.id }}
          />
        </Card>
      ))}
      {expenses.data && expenses.data.length > 0 && (
        <SelfListPagination
          total={list.total}
          start={list.start}
          end={list.end}
          page={list.page}
          totalPages={list.totalPages}
          onPageChange={list.setPage}
          hasFilter={list.hasFilter}
        />
      )}
      {resubmit && (
        <ExpenseDialog
          tripId={resubmit.shipmentId}
          resubmit={resubmit}
          onClose={() => setResubmit(null)}
        />
      )}
      <FilePreviewDialog file={preview} onClose={() => setPreview(null)} />
    </Stack>
  );
}
