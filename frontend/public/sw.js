// Uygulama kabuğunu çevrimdışı açılabilir yapar. API yanıtları burada saklanmaz.
// __BUILD_ID__ derlemede doldurulur (vite.config.ts swBuildIdPlugin): her yayında dosya değişir,
// tarayıcı yeni sürümü kurar ve sayfa "Yeni sürüm hazır" der (sofor.md SFR-F01-002).
const CACHE = "blackrose-shell-__BUILD_ID__";
const SHELL = "/";

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.add(SHELL)));
});

// Yeni sürüm, kullanıcı "Yenile" deyince devralır; ilk kurulumda bekleyen eski sürüm olmadığından
// tarayıcı onu kendiliğinden etkinleştirir.
self.addEventListener("message", (event) => {
  if (event.data && event.data.type === "SKIP_WAITING") {
    self.skipWaiting();
  }
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((names) =>
        Promise.all(names.filter((name) => name !== CACHE).map((name) => caches.delete(name))),
      )
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== "GET" || url.origin !== self.location.origin) {
    return;
  }
  if (url.pathname.startsWith("/api/")) {
    return;
  }
  if (event.request.mode === "navigate") {
    // Sayfa önce ağdan gelir, böylece yeni sürüm hemen görünür.
    event.respondWith(
      fetch(event.request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone();
            void caches.open(CACHE).then((cache) => cache.put(SHELL, copy));
          }
          return response;
        })
        .catch(() => caches.match(SHELL)),
    );
    return;
  }
  // Derlenmiş dosyaların adı içeriğe göre değiştiği için önbellek güvenlidir.
  event.respondWith(
    caches.match(event.request).then(
      (cached) =>
        cached ??
        fetch(event.request).then((response) => {
          if (response.ok) {
            const copy = response.clone();
            void caches.open(CACHE).then((cache) => cache.put(event.request, copy));
          }
          return response;
        }),
    ),
  );
});

// Web Push (sofor.md SFR-F02-004): içerik sunucuda şifrelenir, tarayıcı çözer. Bildirime dokununca
// açık bir uygulama penceresi varsa o odaklanıp bağlantıya gider, yoksa yeni pencere açılır.
self.addEventListener("push", (event) => {
  let data = {};
  try {
    data = event.data ? event.data.json() : {};
  } catch {
    data = { title: event.data ? event.data.text() : "" };
  }
  const title = data.title || "ZTO Lojistik";
  const options = {
    body: data.body || "",
    icon: "/icons/icon-192.png",
    badge: "/icons/icon-192.png",
    tag: data.id || undefined,
    requireInteraction: Boolean(data.urgent),
    data: { link: data.link || "/driver/notifications", id: data.id || null },
  };
  const tasks = [self.registration.showNotification(title, options)];
  if (typeof data.unread === "number" && "setAppBadge" in self.navigator) {
    tasks.push(self.navigator.setAppBadge(data.unread).catch(() => undefined));
  }
  event.waitUntil(Promise.all(tasks));
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const link = (event.notification.data && event.notification.data.link) || "/driver/notifications";
  const target = new URL(link, self.location.origin);
  if (target.origin !== self.location.origin) {
    return;
  }
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((windows) => {
      for (const client of windows) {
        if ("focus" in client && new URL(client.url).origin === target.origin) {
          return client.focus().then((focused) => focused.navigate(target.href));
        }
      }
      return self.clients.openWindow(target.href);
    }),
  );
});
