import { create } from "zustand";

/**
 * Servis çalışanı kaydı ve "yeni sürüm hazır" akışı (sofor.md SFR-F01-002). Yeni `sw.js` kurulunca
 * eski sürüm sayfayı yönetmeye devam eder; kullanıcı "Yenile" deyince yeni çalışan devralır ve sayfa
 * bir kez yenilenir. İlk kurulumda (henüz yöneten çalışan yokken) bildirim gösterilmez.
 */
interface PwaUpdateState {
  waiting: ServiceWorker | null;
}

export const usePwaUpdate = create<PwaUpdateState>(() => ({ waiting: null }));

const CHECK_MILLIS = 30 * 60_000;
let applying = false;

export interface RegisterOptions {
  container?: ServiceWorkerContainer;
  reload?: () => void;
  /** Güncelleme denetimi aralığı; testte kapatılabilir. */
  checkMillis?: number | null;
}

export async function registerServiceWorker({
  container = navigator.serviceWorker,
  reload = () => window.location.reload(),
  checkMillis = CHECK_MILLIS,
}: RegisterOptions = {}): Promise<ServiceWorkerRegistration> {
  const registration = await container.register("/sw.js");
  const offer = (worker: ServiceWorker | null) => {
    if (worker && container.controller) {
      usePwaUpdate.setState({ waiting: worker });
    }
  };
  offer(registration.waiting);
  registration.addEventListener("updatefound", () => {
    const installing = registration.installing;
    installing?.addEventListener("statechange", () => {
      if (installing.state === "installed") {
        offer(installing);
      }
    });
  });
  container.addEventListener("controllerchange", () => {
    // Yalnız kullanıcı onayıyla devralmada yenilenir; ilk kurulumdaki devralma sayfayı yenilemez.
    if (applying) {
      applying = false;
      reload();
    }
  });
  if (checkMillis) {
    const check = () => void registration.update().catch(() => undefined);
    window.setInterval(check, checkMillis);
    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "visible") {
        check();
      }
    });
  }
  return registration;
}

/** Bekleyen yeni sürümü devreye alır; sayfa `controllerchange` ile yenilenir. */
export function applyUpdate(): void {
  const waiting = usePwaUpdate.getState().waiting;
  if (!waiting) {
    return;
  }
  applying = true;
  waiting.postMessage({ type: "SKIP_WAITING" });
}
