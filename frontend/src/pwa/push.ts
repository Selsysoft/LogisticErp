import { apiGet, apiRequest } from "../api/client";

/**
 * Web Push aboneliği (sofor.md SFR-003, SFR-F02-003). İzin isteği yalnız kullanıcı dokunuşuyla
 * (`enablePush` bir düğmeden çağrılır); iOS'ta yalnız ana ekrana eklenmiş uygulamada çalışır.
 */
export type PushStatus = "unsupported" | "server-off" | "denied" | "off" | "on";

interface PushConfig {
  enabled: boolean;
  publicKey: string | null;
}

export interface PushEnv {
  serviceWorker?: ServiceWorkerContainer;
  notification?: {
    permission: NotificationPermission;
    requestPermission(): Promise<NotificationPermission>;
  };
}

const SW_READY_TIMEOUT_MS = 1500;

function env(given?: PushEnv): Required<PushEnv> | null {
  const serviceWorker =
    given?.serviceWorker ??
    (typeof navigator !== "undefined" ? navigator.serviceWorker : undefined);
  const notification =
    given?.notification ?? (typeof Notification !== "undefined" ? Notification : undefined);
  if (!serviceWorker || !notification || (typeof PushManager === "undefined" && !given)) {
    return null;
  }
  return { serviceWorker, notification };
}

/**
 * Etkin servis çalışanını takılmadan okur: kayıtlı SW yoksa `serviceWorker.ready` sonsuza kadar
 * bekler (geliştirme ortamı/HTTP/Safari), bu yüzden önce `getRegistration()` kontrol edilir.
 */
async function currentRegistration(
  sw: ServiceWorkerContainer,
): Promise<ServiceWorkerRegistration | undefined> {
  if (typeof sw.getRegistration === "function") {
    return await sw.getRegistration();
  }
  return await Promise.race([
    sw.ready,
    new Promise<undefined>((resolve) => setTimeout(() => resolve(undefined), SW_READY_TIMEOUT_MS)),
  ]);
}

/** base64url → bayt dizisi (`applicationServerKey`). */
export function base64UrlToBytes(value: string): Uint8Array {
  const padded = value
    .replace(/-/g, "+")
    .replace(/_/g, "/")
    .padEnd(Math.ceil(value.length / 4) * 4, "=");
  const raw = atob(padded);
  const bytes = new Uint8Array(new ArrayBuffer(raw.length));
  for (let i = 0; i < raw.length; i += 1) bytes[i] = raw.charCodeAt(i);
  return bytes;
}

async function config(): Promise<PushConfig> {
  return apiGet<PushConfig>("/notifications/push/config");
}

export async function pushStatus(given?: PushEnv): Promise<PushStatus> {
  const e = env(given);
  if (!e) return "unsupported";
  if (!(await config()).enabled) return "server-off";
  if (e.notification.permission === "denied") return "denied";
  const registration = await currentRegistration(e.serviceWorker);
  if (!registration?.pushManager) return "off";
  const subscription = await registration.pushManager.getSubscription();
  return subscription && e.notification.permission === "granted" ? "on" : "off";
}

/** İzin ister, abone olur ve aboneliği sunucuya yazar. */
export async function enablePush(given?: PushEnv): Promise<PushStatus> {
  const e = env(given);
  if (!e) return "unsupported";
  const server = await config();
  if (!server.enabled || !server.publicKey) return "server-off";
  const permission = await e.notification.requestPermission();
  if (permission !== "granted") return permission === "denied" ? "denied" : "off";
  const registration = await e.serviceWorker.ready;
  const subscription =
    (await registration.pushManager.getSubscription()) ??
    (await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: base64UrlToBytes(server.publicKey),
    }));
  const json = subscription.toJSON();
  await apiRequest("POST", "/notifications/push/subscribe", {
    endpoint: subscription.endpoint,
    keys: { p256dh: json.keys?.p256dh, auth: json.keys?.auth },
  });
  return "on";
}

/** Aboneliği tarayıcıda ve sunucuda kaldırır (çıkışta da çağrılır). Hata sessizdir, asla takılmaz. */
export async function disablePush(given?: PushEnv): Promise<void> {
  const e = env(given);
  if (!e) return;
  try {
    const registration = await currentRegistration(e.serviceWorker);
    const subscription = await registration?.pushManager?.getSubscription();
    if (!subscription) return;
    await apiRequest("POST", "/notifications/push/unsubscribe", {
      endpoint: subscription.endpoint,
    }).catch(() => undefined);
    await subscription.unsubscribe();
  } catch {
    // Servis çalışanı yoksa yapılacak bir şey yok.
  }
}
