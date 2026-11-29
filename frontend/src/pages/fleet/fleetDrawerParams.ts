import { useSearchParams } from "react-router-dom";

/**
 * Filo çekmecelerinin adres parametreleri (P4-UI1b): `?arac=<id>&sekme=<sekme>` ve
 * `?surucu=<id>&sekme=<sekme>`. Liste açar/kapatır; çekmece aynı kancayla okur. Geçersiz sekme ilk
 * sekme sayılır. Süzgeç anahtarlarına dokunulmaz.
 */
export const TAB_PARAM = "sekme";

export const VEHICLE_PARAM = "arac";
export const VEHICLE_TABS = [
  "genel",
  "esleme",
  "km",
  "belgeler",
  "cihaz",
  "yakit",
  "dokum",
  "gunluk",
] as const;
export type VehicleTab = (typeof VEHICLE_TABS)[number];

export const DRIVER_PARAM = "surucu";
/**
 * P7-F3: sefer ve masraflar tek "dokum" sekmesinde; P4b-F2: cari ekstre sekmesi; P4b-F3a: avanslar ve izinler (izne göre
 * görünür).
 */
export const DRIVER_TABS = [
  "genel",
  "belgeler",
  "esleme",
  "dokum",
  "avanslar",
  "izinler",
  "ekstre",
  "gunluk",
] as const;
export type DriverTab = (typeof DRIVER_TABS)[number];

export function tabOf<T extends string>(tabs: readonly T[], value: string | null): T {
  return tabs.find((tab) => tab === value) ?? tabs[0];
}

/** Adresteki sekme (çekmecesiz detay sayfası için). */
export function useUrlTab<T extends string>(tabs: readonly T[]) {
  const [search, setSearch] = useSearchParams();
  const tab = tabOf(tabs, search.get(TAB_PARAM));
  const setTab = (next: T) =>
    setSearch(
      (previous) => {
        const params = new URLSearchParams(previous);
        params.set(TAB_PARAM, next);
        return params;
      },
      { replace: true },
    );
  return { tab, setTab };
}

export function useFleetDrawer<T extends string>(param: string, tabs: readonly T[]) {
  const [search, setSearch] = useSearchParams();
  const id = search.get(param);
  const tab = tabOf(tabs, search.get(TAB_PARAM));
  const write = (next: string | null, nextTab: T) =>
    setSearch((previous) => {
      const params = new URLSearchParams(previous);
      if (next) {
        params.set(param, next);
        params.set(TAB_PARAM, nextTab);
      } else {
        params.delete(param);
        params.delete(TAB_PARAM);
      }
      return params;
    });
  return {
    id,
    tab,
    open: (next: string, nextTab: T = tabs[0]) => write(next, nextTab),
    setTab: (nextTab: T) => (id ? write(id, nextTab) : undefined),
    close: () => write(null, tabs[0]),
  };
}

/** Sayfalama anahtarı: yalnız süzgeç değişince ilk sayfaya dönülür (çekmece açmak sayfayı korur). */
export function withoutDrawerKeys(search: URLSearchParams) {
  const params = new URLSearchParams(search);
  for (const key of [VEHICLE_PARAM, DRIVER_PARAM, TAB_PARAM]) {
    params.delete(key);
  }
  return params.toString();
}
