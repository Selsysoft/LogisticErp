/**
 * Harita karo sunucusu (DA-21b; 2026-12-03 kararı 1: OpenStreetMap). Başka sağlayıcıya geçmek
 * için `VITE_MAP_TILE_URL` ve `VITE_MAP_ATTRIBUTION` verilir; CSP `img-src` aynı sunucuya izin
 * vermelidir (ops/iis/web.config, frontend/nginx/security-headers.conf).
 */
export const TILE_URL: string =
  (import.meta.env.VITE_MAP_TILE_URL as string | undefined) ??
  "https://tile.openstreetmap.org/{z}/{x}/{y}.png";

export const TILE_ATTRIBUTION: string =
  (import.meta.env.VITE_MAP_ATTRIBUTION as string | undefined) ??
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>';

/** Türkiye ortası; konum yokken açılış görünümü. */
export const DEFAULT_CENTER: [number, number] = [39.0, 35.0];
export const DEFAULT_ZOOM = 6;

export type SignalAge = "fresh" | "recent" | "stale";

/** Son sinyal yaşı: 30 dk altı canlı, 2 sa altı yakın, üstü eski. */
export function signalAge(recordedAt: string, now: number = Date.now()): SignalAge {
  const minutes = (now - new Date(recordedAt).getTime()) / 60_000;
  if (minutes <= 30) return "fresh";
  if (minutes <= 120) return "recent";
  return "stale";
}

export const SIGNAL_COLOR: Record<SignalAge, string> = {
  fresh: "#2e7d32",
  recent: "#ed6c02",
  stale: "#757575",
};
