import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuthStore } from "../../auth/authStore";
import { AppShell } from "../../components/AppShell";
import { isDriverOnly, SELF_SERVICE_PATH } from "./access";
import { SelfServiceLayout } from "./SelfServiceLayout";

/**
 * Ofis kabuğu rotalarının girişi (P4b-F3b). Sürücü-yalnız kullanıcı ofis menüsünü hiçbir adreste
 * görmez: `/` açılış yönlendirmesine bırakılır, `/account` (PWA ad düğmesi) aynı adreste yalın
 * kabukta açılır, diğer her adres (`/dashboard`, `/fleet`, bilinmeyen yol) Hesabım'a döner. Diğer
 * kullanıcılar için `AppShell` aynen çizilir.
 */
export function ShellSwitch() {
  const me = useAuthStore((state) => state.me);
  const { pathname } = useLocation();
  if (!isDriverOnly(me)) {
    return <AppShell />;
  }
  if (pathname === "/") {
    return <Outlet />;
  }
  if (pathname === "/account") {
    return <SelfServiceLayout />;
  }
  return <Navigate to={SELF_SERVICE_PATH} replace />;
}
