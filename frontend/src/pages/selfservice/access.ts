import type { Me } from "../../auth/authStore";

/** Sürücü "Hesabım" yalın kabuğunun kökü (V57: DRIVER rolünün açılış yolu). */
export const SELF_SERVICE_PATH = "/hesabim";
/** Hesabım sekmelerinin adresleri. */
export const SELF_PATHS = {
  summary: SELF_SERVICE_PATH,
  trips: `${SELF_SERVICE_PATH}/seferler`,
  advances: `${SELF_SERVICE_PATH}/avanslar`,
  earnings: `${SELF_SERVICE_PATH}/kazanclarim`,
  assets: `${SELF_SERVICE_PATH}/zimmetim`,
  documents: `${SELF_SERVICE_PATH}/evraklarim`,
  leaves: `${SELF_SERVICE_PATH}/izinler`,
  settings: `${SELF_SERVICE_PATH}/ayarlar`,
} as const;
/** Sürücü PWA'sının kökü (manifest `start_url`). */
export const DRIVER_APP_PATH = "/driver";
export const DRIVER_APP_PERMISSION = "DRIVER_APP";

/**
 * Sürücü-yalnız kullanıcı: `DRIVER_APP` dışında hiçbir izni yok. Böyle kullanıcı ofis kabuğunu
 * (menü, ana sayfa) hiçbir adreste görmez; `ShellSwitch` yalın kabuğa çevirir. Sürücü kaydına bağlı
 * olmasa da aynı sayılır: ofis kabuğunda göreceği bir şey yoktur, Hesabım "bağlı değil" der.
 */
export function isDriverOnly(me: Me | null): boolean {
  if (!me) return false;
  return (
    me.permissions.includes(DRIVER_APP_PERMISSION) &&
    me.permissions.every((permission) => permission === DRIVER_APP_PERMISSION)
  );
}

/** Kurulu PWA (ana ekrandan açılış) mı; destek yoksa tarayıcı sayılır. */
export function isStandalone(): boolean {
  try {
    return (
      typeof window !== "undefined" &&
      typeof window.matchMedia === "function" &&
      window.matchMedia("(display-mode: standalone)").matches
    );
  } catch {
    return false;
  }
}
