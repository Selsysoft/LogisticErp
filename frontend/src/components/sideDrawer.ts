import { TOKENS } from "../theme";

/**
 * Sağ kalıcı çekmece kâğıdı (araç, sürücü, sefer, nokta) üst çubuğun ALTINDAN başlar. MUI Drawer
 * kâğıdı `top: 0`'dadır; AppBar `zIndex.drawer + 1` ile üstte çizildiği için çekmecenin başlığı ve
 * kapat düğmesi üst çubuğun altında kalıyordu (kullanıcı menüsü tıklamayı yutuyordu).
 */
export const SIDE_DRAWER_PAPER_OFFSET = {
  top: TOKENS.topBar.height,
  height: `calc(100% - ${TOKENS.topBar.height}px)`,
} as const;
