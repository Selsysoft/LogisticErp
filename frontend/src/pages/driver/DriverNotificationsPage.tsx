import { Alert, Box, Button, Card, CardActionArea, Stack, Typography } from "@mui/material";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { ErrorState } from "../../components/ErrorState";
import { type AppNotification, useInbox, useMarkRead, useReadAll } from "../../pwa/notifications";
import { disablePush, enablePush, pushStatus, type PushStatus } from "../../pwa/push";
import { formatDateTime } from "../operations/common";
import {
  SelfListFilterBar,
  SelfListPagination,
  useSelfListFilter,
} from "../selfservice/SelfListControls";

/** Bildirimi aç/kapat kartı: izin isteği yalnız düğmeye dokununca (iOS kuralı). */
export function PushToggle() {
  const { t } = useTranslation();
  const [status, setStatus] = useState<PushStatus | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let alive = true;
    pushStatus()
      .then((value) => alive && setStatus(value))
      .catch(() => alive && setStatus("unsupported"));
    return () => {
      alive = false;
    };
  }, []);

  if (status === null || status === "server-off") return null;

  const run = async (action: () => Promise<PushStatus | void>) => {
    setBusy(true);
    try {
      const next = await action();
      setStatus(next ?? "off");
    } catch {
      setStatus(await pushStatus().catch(() => "unsupported" as const));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
      <Stack
        direction="row"
        spacing={2}
        sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}
      >
        <Typography variant="body2" sx={{ flex: "1 1 200px" }}>
          {t(`driver.push.status.${status}`)}
        </Typography>
        {status === "off" && (
          <Button variant="contained" disabled={busy} onClick={() => void run(() => enablePush())}>
            {t("driver.push.enable")}
          </Button>
        )}
        {status === "on" && (
          <Button disabled={busy} onClick={() => void run(() => disablePush())}>
            {t("driver.push.disable")}
          </Button>
        )}
      </Stack>
    </Card>
  );
}

function Item({ item, onOpen }: { item: AppNotification; onOpen: () => void }) {
  const unread = !item.readAt;
  return (
    <Card
      variant="outlined"
      sx={{
        borderRadius: 3,
        borderLeftWidth: unread ? 4 : 1,
        borderLeftColor: item.urgent ? "error.main" : unread ? "primary.main" : "divider",
      }}
    >
      <CardActionArea onClick={onOpen} sx={{ p: 2 }}>
        <Typography sx={{ fontWeight: unread ? 700 : 400 }}>{item.title}</Typography>
        {item.body && (
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
            {item.body}
          </Typography>
        )}
        <Typography variant="caption" color="text.secondary">
          {formatDateTime(item.createdAt)}
        </Typography>
      </CardActionArea>
    </Card>
  );
}

/** Şoförün bildirimleri (sofor.md SFR-F02-006): okunmamışlar vurgulu, dokununca okunur ve açılır. */
export function DriverNotificationsPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const inbox = useInbox();
  const markRead = useMarkRead();
  const readAll = useReadAll();
  const items = inbox.data?.content ?? [];
  const hasUnread = items.some((item) => !item.readAt);
  const list = useSelfListFilter(items, {
    dateOf: (item) => item.createdAt,
    searchOf: (item) => [item.title, item.body].filter(Boolean).join(" "),
  });

  const open = (item: AppNotification) => {
    if (!item.readAt) markRead.mutate(item.id);
    if (item.link) navigate(item.link);
  };

  return (
    <Stack spacing={2}>
      <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
        <Typography variant="h6" component="h2">
          {t("driver.notifications.title")}
        </Typography>
        {hasUnread && (
          <Button size="small" disabled={readAll.isPending} onClick={() => readAll.mutate()}>
            {t("driver.notifications.readAll")}
          </Button>
        )}
      </Stack>
      <PushToggle />
      {inbox.isError && <ErrorState error={inbox.error} />}
      {inbox.isSuccess && items.length === 0 && (
        <Alert severity="info">{t("driver.notifications.empty")}</Alert>
      )}
      {items.length > 0 && (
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
      {list.pageItems.length > 0 && (
        <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, display: "grid", gap: 1.5 }}>
          {list.pageItems.map((item) => (
            <li key={item.id}>
              <Item item={item} onOpen={() => open(item)} />
            </li>
          ))}
        </Box>
      )}
      {items.length > 0 && (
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
