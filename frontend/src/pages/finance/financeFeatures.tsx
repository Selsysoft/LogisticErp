import { Alert } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import type { FinanceSettings } from "./types";

/**
 * Kiracı özellik bayrakları (K10, kullanıcı kararı 2026-12-01; V97 `finance_settings`): kredi/
 * leasing/vadeli mevduat ve ödeme planlaması, ikisi de varsayılan kapalı. Bayrak kapalıyken menü
 * öğeleri gizlenir ve rota "özellik kapalı" bilgisi gösterir. Ayar yüklenirken ve FINANCE_VIEW
 * yokken özellik kapalı sayılır.
 */
export type FinanceFeature = "credit" | "paymentPlanning";

export const FINANCE_SETTINGS_KEY = ["finance", "settings"] as const;

export function useFinanceSettings() {
  const me = useAuthStore((state) => state.me);
  return useQuery({
    queryKey: FINANCE_SETTINGS_KEY,
    queryFn: () => apiGet<FinanceSettings>("/finance/settings"),
    enabled: hasPermission(me, "FINANCE_VIEW"),
    staleTime: 60_000,
  });
}

export function featureEnabled(
  settings: FinanceSettings | undefined,
  feature: FinanceFeature,
): boolean {
  if (!settings) return false;
  return feature === "credit" ? settings.creditFeaturesEnabled : settings.paymentPlanningEnabled;
}

/** Özellik açık mı (ayar gelmeden false). */
export function useFinanceFeatures(): (feature: FinanceFeature) => boolean {
  const settings = useFinanceSettings();
  return (feature) => featureEnabled(settings.data, feature);
}

/** Rota koruması: özellik kapalıysa ekran yerine bilgi gösterir (yüklenirken boş). */
export function RequireFinanceFeature({
  feature,
  children,
}: {
  feature: FinanceFeature;
  children: ReactNode;
}) {
  const { t } = useTranslation();
  const settings = useFinanceSettings();
  if (settings.isPending && settings.fetchStatus !== "idle") return null;
  if (!featureEnabled(settings.data, feature)) {
    return <Alert severity="info">{t("finance.featureDisabled")}</Alert>;
  }
  return <>{children}</>;
}
