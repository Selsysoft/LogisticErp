/**
 * Cihaz uygunluğu (sofor.md SFR-002, SFR-F01-005): en eski iOS 16.4 ve Android 10. iOS'ta web
 * bildirimi yalnız ana ekrana eklenmiş uygulamada çalışır (iOS 16.4+), bu yüzden tarayıcıda açılan
 * iOS kullanıcısına ana ekrana ekleme rehberi gösterilir. iPadOS masaüstü kimliğiyle (Macintosh)
 * geldiğinde sürüm okunamaz; o durumda engel gösterilmez.
 */
export type Platform = "ios" | "android" | "other";

export interface DeviceInfo {
  platform: Platform;
  /** [ana, ara] sürüm; okunamazsa null. */
  version: [number, number] | null;
  /** Desteklenen en eski sürümün altında değil. */
  supported: boolean;
  /** iOS'ta tarayıcıdan açılmış: bildirim için ana ekrana eklenmeli. */
  needsInstall: boolean;
}

export const MIN_IOS: [number, number] = [16, 4];
export const MIN_ANDROID: [number, number] = [10, 0];

function atLeast(version: [number, number], min: [number, number]): boolean {
  return version[0] > min[0] || (version[0] === min[0] && version[1] >= min[1]);
}

export function detectDevice(userAgent: string, standalone: boolean): DeviceInfo {
  const ios = /(?:iPhone|iPad|iPod).*?OS (\d+)[_.](\d+)/.exec(userAgent);
  if (ios) {
    const version: [number, number] = [Number(ios[1]), Number(ios[2])];
    return {
      platform: "ios",
      version,
      supported: atLeast(version, MIN_IOS),
      needsInstall: !standalone,
    };
  }
  const android = /Android (\d+)(?:\.(\d+))?/.exec(userAgent);
  if (android) {
    const version: [number, number] = [Number(android[1]), Number(android[2] ?? 0)];
    return {
      platform: "android",
      version,
      supported: atLeast(version, MIN_ANDROID),
      needsInstall: false,
    };
  }
  return { platform: "other", version: null, supported: true, needsInstall: false };
}

/** Ana ekrandan açılış: standart `display-mode` ya da eski iOS `navigator.standalone`. */
export function runningStandalone(): boolean {
  try {
    if (window.matchMedia?.("(display-mode: standalone)").matches) {
      return true;
    }
  } catch {
    // matchMedia yoksa aşağıdaki iOS işaretine bakılır.
  }
  return (navigator as Navigator & { standalone?: boolean }).standalone === true;
}

export function currentDevice(): DeviceInfo {
  return detectDevice(navigator.userAgent, runningStandalone());
}
