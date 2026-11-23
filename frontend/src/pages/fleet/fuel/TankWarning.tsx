import { Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../../api/client";
import { normalizeAmount } from "../../finance/common";
import type { Vehicle } from "../types";

/**
 * Yakıt girişinde kapasite aşımı uyarısı (P7-F1): girilen litre aracın depo kapasitesinden büyükse
 * kaydı engellemeyen kibar uyarı (sunucu da yanıtın `warnings` alanında döner).
 */
export function TankWarning({ vehicleId, liters }: { vehicleId: string; liters: string }) {
  const { t } = useTranslation();
  const vehicle = useQuery({
    queryKey: ["fleet", "vehicles", "detail", vehicleId],
    queryFn: () => apiGet<Vehicle>(`/fleet/vehicles/${vehicleId}`),
    enabled: vehicleId !== "",
  });
  const capacity = vehicle.data?.tankCapacityLiters ?? null;
  const entered = Number(normalizeAmount(liters));
  if (capacity == null || !Number.isFinite(entered) || entered <= capacity) return null;
  return (
    <Typography variant="body2" color="warning.dark" data-testid="depo-uyari">
      {t("fuel.tankWarning", { liters: entered, capacity })}
    </Typography>
  );
}
