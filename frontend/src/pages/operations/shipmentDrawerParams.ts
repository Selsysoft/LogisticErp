import { useSearchParams } from "react-router-dom";

/**
 * Sefer çekmecesinin adres parametreleri (DA-1 1.14/1.15): `?sefer=<id>&sekme=<sekme>`. Liste
 * (ShipmentsPage) açar/kapatır; çekmece bileşeni aynı kancayla okur. Geçersiz sekme "genel" sayılır.
 */
export const DRAWER_PARAM = "sefer";
export const DRAWER_TAB_PARAM = "sekme";
export const DRAWER_TABS = [
  "genel",
  "duraklar",
  "etaplar",
  "yuk",
  "teslim",
  "hareketler",
  "belgeler",
  "gunluk",
] as const;
export type DrawerTab = (typeof DRAWER_TABS)[number];

export function drawerTabOf(value: string | null): DrawerTab {
  return DRAWER_TABS.find((tab) => tab === value) ?? "genel";
}

export function useShipmentDrawer() {
  const [search, setSearch] = useSearchParams();
  const shipmentId = search.get(DRAWER_PARAM);
  const tab = drawerTabOf(search.get(DRAWER_TAB_PARAM));
  const write = (id: string | null, next: DrawerTab) =>
    setSearch((previous) => {
      const params = new URLSearchParams(previous);
      if (id) {
        params.set(DRAWER_PARAM, id);
        params.set(DRAWER_TAB_PARAM, next);
      } else {
        params.delete(DRAWER_PARAM);
        params.delete(DRAWER_TAB_PARAM);
      }
      return params;
    });
  return {
    shipmentId,
    tab,
    open: (id: string, next: DrawerTab = "genel") => write(id, next),
    setTab: (next: DrawerTab) => (shipmentId ? write(shipmentId, next) : undefined),
    close: () => write(null, "genel"),
  };
}
