import { Chip, Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { formatAmount } from "../../finance/common";
import { useVehicleMaintenance } from "./maintenanceApi";
import { stateTone, tyreUsageLabelKey } from "./maintenanceRules";

const S = "maintenance.vehicle";

/**
 * Araç kartı göstergeleri (P7-F4, 7.9 / 7.8): "Lastik kullanım km" ve "Sonraki bakıma kalan km".
 * Durum etiketi metinlidir (yalnız renkle verilmez); yaklaşıyor = uyarı, gecikti = tehlike rengi.
 * Veri yüklenemezse ya da araçta bakım planı/lastik yoksa ilgili satır çizilmez (kart bozulmaz).
 */
export function VehicleMaintenanceLines({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const { data } = useVehicleMaintenance(vehicleId);
  if (!data) return null;
  const hasPlan = data.nextDueKm != null || data.nextDueDate != null;
  const hasTyres = data.mountedTyres.length > 0;
  if (!hasPlan && !hasTyres) return null;
  const tone = stateTone(data.state);
  const remaining =
    data.kmRemaining == null
      ? null
      : data.kmRemaining < 0
        ? t(`${S}.kmOver`, { km: formatAmount(Math.abs(data.kmRemaining)) })
        : t(`${S}.kmLeft`, { km: formatAmount(data.kmRemaining) });
  return (
    <Stack spacing={0.5} sx={{ mb: 1 }} data-testid="arac-bakim-gostergeleri">
      {hasTyres && (
        <Typography variant="body2">
          <Typography component="span" variant="body2" color="text.secondary">
            {t(tyreUsageLabelKey)}:{" "}
          </Typography>
          <strong>{`${formatAmount(data.tyreUsageKm ?? 0)} km`}</strong>
        </Typography>
      )}
      {hasPlan && (
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{ alignItems: "center", flexWrap: "wrap" }}
        >
          <Typography variant="body2">
            <Typography component="span" variant="body2" color="text.secondary">
              {t(`${S}.nextService`)}:{" "}
            </Typography>
            <strong>{remaining ?? t(`${S}.noKm`)}</strong>
            {data.daysRemaining != null && (
              <Typography component="span" variant="body2" color="text.secondary">
                {` · ${t(`${S}.daysLeft`, { days: data.daysRemaining })}`}
              </Typography>
            )}
          </Typography>
          <Chip size="small" color={tone} label={t(`${S}.state.${data.state}`)} />
        </Stack>
      )}
    </Stack>
  );
}
