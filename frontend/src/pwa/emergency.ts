/**
 * Acil konum (sofor.md §16, SFR-042): tek seferlik ve taze konum — önbellekteki konum kullanılmaz
 * (`maximumAge: 0`), yüksek doğruluk istenir. Doğruluk 200 m'den kötü ya da konum 2 dakikadan eskiyse
 * şoföre uyarı gösterilir; konum yine gönderilir ve sunucu "yaklaşık" etiketler.
 */
export interface Fix {
  latitude: number;
  longitude: number;
  accuracy: number | null;
  capturedAt: string;
}

export const MAX_ACCURACY_M = 200;
export const MAX_AGE_MS = 2 * 60_000;
const TIMEOUT_MS = 20_000;

export function freshPosition(geo: Geolocation | undefined = navigator.geolocation): Promise<Fix> {
  return new Promise((resolve, reject) => {
    if (!geo) {
      reject(new Error("unsupported"));
      return;
    }
    geo.getCurrentPosition(
      (position) =>
        resolve({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          accuracy: Number.isFinite(position.coords.accuracy) ? position.coords.accuracy : null,
          capturedAt: new Date(position.timestamp || Date.now()).toISOString(),
        }),
      (error) => reject(new Error(error.code === 1 ? "denied" : "unavailable")),
      { enableHighAccuracy: true, maximumAge: 0, timeout: TIMEOUT_MS },
    );
  });
}

export function isApproximate(fix: Fix, now: number): boolean {
  return (
    fix.accuracy === null ||
    fix.accuracy > MAX_ACCURACY_M ||
    now - new Date(fix.capturedAt).getTime() > MAX_AGE_MS
  );
}
