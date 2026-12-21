// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from "vitest";

const calls: { method: string; path: string; body?: unknown }[] = [];
let serverEnabled = true;

vi.mock("../api/client", () => ({
  apiGet: async (path: string) => {
    calls.push({ method: "GET", path });
    return { enabled: serverEnabled, publicKey: serverEnabled ? "BP4z9KsN6nGRTbVYI_c7" : null };
  },
  apiRequest: async (method: string, path: string, body?: unknown) => {
    calls.push({ method, path, body });
    return undefined;
  },
}));

import { base64UrlToBytes, disablePush, enablePush, pushStatus } from "./push";

function fakeEnv(permission: NotificationPermission, answer: NotificationPermission) {
  let subscription: {
    endpoint: string;
    toJSON: () => { keys: { p256dh: string; auth: string } };
    unsubscribe: () => Promise<boolean>;
  } | null = null;
  const subscribe = vi.fn(async () => {
    subscription = {
      endpoint: "https://fcm.googleapis.com/fcm/send/x",
      toJSON: () => ({ keys: { p256dh: "P", auth: "A" } }),
      unsubscribe: async () => {
        subscription = null;
        return true;
      },
    };
    return subscription;
  });
  const notification = {
    permission,
    requestPermission: vi.fn(async () => {
      notification.permission = answer;
      return answer;
    }),
  };
  const registration = {
    pushManager: { getSubscription: async () => subscription, subscribe },
  };
  return {
    env: {
      serviceWorker: { ready: Promise.resolve(registration) } as unknown as ServiceWorkerContainer,
      notification,
    },
    subscribe,
    notification,
  };
}

beforeEach(() => {
  calls.length = 0;
  serverEnabled = true;
});

describe("Web Push aboneliği (SFR-F02-003)", () => {
  it("izin verilince abone olur ve sunucuya yazar; kapatınca iki tarafta da kalkar", async () => {
    const { env, subscribe } = fakeEnv("default", "granted");
    expect(await pushStatus(env)).toBe("off");
    expect(await enablePush(env)).toBe("on");
    expect(subscribe).toHaveBeenCalledWith(expect.objectContaining({ userVisibleOnly: true }));
    expect(calls).toContainEqual({
      method: "POST",
      path: "/notifications/push/subscribe",
      body: { endpoint: "https://fcm.googleapis.com/fcm/send/x", keys: { p256dh: "P", auth: "A" } },
    });
    expect(await pushStatus(env)).toBe("on");

    await disablePush(env);
    expect(calls).toContainEqual({
      method: "POST",
      path: "/notifications/push/unsubscribe",
      body: { endpoint: "https://fcm.googleapis.com/fcm/send/x" },
    });
    expect(await pushStatus(env)).toBe("off");
  });

  it("izin reddedilirse abone olmaz", async () => {
    const { env, subscribe } = fakeEnv("default", "denied");
    expect(await enablePush(env)).toBe("denied");
    expect(subscribe).not.toHaveBeenCalled();
    expect(await pushStatus(env)).toBe("denied");
  });

  it("sunucuda push kapalıysa izin bile istenmez", async () => {
    serverEnabled = false;
    const { env, notification } = fakeEnv("default", "granted");
    expect(await pushStatus(env)).toBe("server-off");
    expect(await enablePush(env)).toBe("server-off");
    expect(notification.requestPermission).not.toHaveBeenCalled();
  });

  it("base64url anahtarı baytlara çevrilir", () => {
    expect(Array.from(base64UrlToBytes("AQID_-8"))).toEqual([1, 2, 3, 255, 239]);
  });

  it("kayıtlı servis çalışanı yokken disablePush ve pushStatus takılmadan döner", async () => {
    const neverReady = new Promise<ServiceWorkerRegistration>(() => undefined);
    const env = {
      serviceWorker: {
        ready: neverReady,
        getRegistration: vi.fn(async () => undefined),
      } as unknown as ServiceWorkerContainer,
      notification: { permission: "default" as NotificationPermission, requestPermission: vi.fn() },
    };
    await expect(disablePush(env)).resolves.toBeUndefined();
    await expect(pushStatus(env)).resolves.toBe("off");
  });
});
