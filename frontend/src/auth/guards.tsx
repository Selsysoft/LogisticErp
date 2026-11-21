import { Box, CircularProgress } from "@mui/material";
import { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, Outlet, useLocation } from "react-router-dom";
import { EmptyState } from "../components/EmptyState";
import { ForcedPasswordChangePage } from "../pages/ForcedPasswordChangePage";
import { hasPermission, useAuthStore } from "./authStore";

export function RequireAuth() {
  const status = useAuthStore((state) => state.status);
  const mustChangePassword = useAuthStore((state) => state.me?.mustChangePassword ?? false);
  const location = useLocation();

  if (status === "loading") {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
        <CircularProgress aria-label="Yükleniyor" />
      </Box>
    );
  }
  if (status === "anonymous") {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }
  // DA 3.14: sunucu diğer uçları 403 ile kapatır; menü ve ekranlar çizilmez, önce şifre değişir.
  if (mustChangePassword) {
    return <ForcedPasswordChangePage />;
  }
  return <Outlet />;
}

export function RequirePermission({
  permission,
  children,
}: {
  permission: string;
  children: ReactNode;
}) {
  const { t } = useTranslation();
  const me = useAuthStore((state) => state.me);

  if (!hasPermission(me, permission)) {
    return <EmptyState title={t("forbidden.title")} description={t("forbidden.description")} />;
  }
  return <>{children}</>;
}

/** Giriş sonrası kullanıcıyı rolünün açılış ekranına götürür. */
export function LandingRedirect() {
  const landingPath = useAuthStore((state) => state.me?.landingPath ?? "/dashboard");
  return <Navigate to={landingPath} replace />;
}
