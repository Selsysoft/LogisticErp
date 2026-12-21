import { Alert, Button, Stack } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { useAuthStore } from "../../auth/authStore";
import { disablePush } from "../../pwa/push";
import { formatDateTime } from "../operations/common";
import { queueOwner, useDriverQueue } from "./driverQueue";

const SYNC_MILLIS = 60_000;

/**
 * Kuyruk yaşam döngüsü (SFR-F10-003): açılışta ve `online` olayında boşaltılır; iOS'ta Background
 * Sync olmadığı için uygulama açıkken dakikada bir de denenir. Sürücü ekranı ve Hesabım aynı kuyruğu
 * kullanır.
 */
export function useQueueLifecycle() {
  const client = useQueryClient();
  const me = useAuthStore((state) => state.me);
  const init = useDriverQueue((state) => state.init);
  const sync = useDriverQueue((state) => state.sync);
  const sentCount = useDriverQueue((state) => state.sentCount);
  const owner = queueOwner(me);

  useEffect(() => {
    if (owner) {
      // IndexedDB kapalıysa (gizli sekme) kuyruk çalışmaz; ekran yine açılır.
      void init(owner).catch(() => undefined);
    }
  }, [owner, init]);

  useEffect(() => {
    const onOnline = () => void sync().catch(() => undefined);
    window.addEventListener("online", onOnline);
    const timer = window.setInterval(onOnline, SYNC_MILLIS);
    return () => {
      window.removeEventListener("online", onOnline);
      window.clearInterval(timer);
    };
  }, [sync]);

  useEffect(() => {
    if (sentCount > 0) {
      void client.invalidateQueries({ queryKey: ["driver"] });
      void client.invalidateQueries({ queryKey: ["chat"] });
    }
  }, [sentCount, client]);
}

/** Gönderilmeyi bekleyen ve reddedilen kayıtlar. */
export function QueueNotices() {
  const { t } = useTranslation();
  const { ops, syncing, sync, retry, discard } = useDriverQueue();
  const pending = ops.filter((op) => !op.failure);
  const failed = ops.filter((op) => op.failure);
  return (
    <>
      {pending.length > 0 && (
        <Alert
          severity="info"
          action={
            <Button color="inherit" size="small" disabled={syncing} onClick={() => void sync()}>
              {t("driver.action.sendNow")}
            </Button>
          }
        >
          {t("driver.pending", { count: pending.length })}
        </Alert>
      )}
      {failed.map((op) => (
        <Alert
          key={op.clientId}
          severity="error"
          action={
            <Stack direction="row">
              <Button color="inherit" size="small" onClick={() => void retry(op.clientId)}>
                {t("driver.action.retry")}
              </Button>
              <Button color="inherit" size="small" onClick={() => void discard(op.clientId)}>
                {t("driver.action.discard")}
              </Button>
            </Stack>
          }
        >
          {op.label}: {op.failure}
        </Alert>
      ))}
    </>
  );
}

/** Önbellekten gösterilen verinin son güncelleme zamanı (SFR-F10-002). */
export function StaleNotice({ savedAt }: { savedAt: number }) {
  const { t } = useTranslation();
  return (
    <Alert severity="warning">
      {t("driver.offline")}{" "}
      {t("driver.lastUpdated", { time: formatDateTime(new Date(savedAt).toISOString()) })}
    </Alert>
  );
}

/**
 * Çıkış (SFR-F10-004): ortak telefonda sonraki kullanıcı bu şoförün verisini görmesin diye kuyruk ve
 * önbellek silinir. Gönderilmemiş kayıt varsa önce sorulur; vazgeçilirse çıkılmaz.
 */
export function useDriverSignOut() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const logout = useAuthStore((state) => state.logout);
  const ops = useDriverQueue((state) => state.ops);
  const clear = useDriverQueue((state) => state.clear);
  return useCallback(async () => {
    if (ops.length > 0 && !window.confirm(t("driver.signOutPending", { count: ops.length }))) {
      return;
    }
    // Bir sonraki kullanıcıya bu şoförün bildirimi gitmesin; SW yoksa çıkışı asla bloklamaz.
    await Promise.race([
      disablePush().catch(() => undefined),
      new Promise<void>((resolve) => setTimeout(resolve, 1500)),
    ]);
    await clear().catch(() => undefined);
    await logout().catch(() => undefined);
    navigate("/login", { replace: true });
  }, [ops.length, t, clear, logout, navigate]);
}
