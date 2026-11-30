/**
 * Izgara sütun tercihi (P11-F1, R.1): sıra ve gizli sütunlar kullanıcının tarayıcısında saklanır.
 * localStorage kapalı/bozuk olabilir (gizli pencere, kota); her erişim try/catch ile korunur ve
 * okunamayan kayıt yok sayılır (varsayılan görünüm).
 */
export interface GridPrefs {
  order: string[];
  hidden: string[];
}

const PREFIX = "grid:";

function isStringArray(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((item) => typeof item === "string");
}

export function loadGridPrefs(key: string): GridPrefs | null {
  try {
    const raw = window.localStorage.getItem(PREFIX + key);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<GridPrefs> | null;
    if (!parsed || !isStringArray(parsed.order) || !isStringArray(parsed.hidden)) return null;
    return { order: parsed.order, hidden: parsed.hidden };
  } catch {
    return null;
  }
}

export function saveGridPrefs(key: string, prefs: GridPrefs | null): void {
  try {
    if (prefs) {
      window.localStorage.setItem(PREFIX + key, JSON.stringify(prefs));
    } else {
      window.localStorage.removeItem(PREFIX + key);
    }
  } catch {
    // Saklanamazsa tercih yalnız bu oturumda geçerlidir.
  }
}

/** Kayıtlı sıra mevcut sütunlara uyarlanır: bilinmeyen atılır, yeni sütun sona eklenir. */
export function resolveColumnOrder(ids: string[], saved: string[] | undefined): string[] {
  if (!saved) return ids;
  const known = saved.filter((id) => ids.includes(id));
  return [...known, ...ids.filter((id) => !known.includes(id))];
}
