import { Alert, AlertTitle, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../../api/client";
import { formatDate } from "../../finance/common";
import type { AssetAssignment } from "./assetApi";

export function useVehicleAssetHistory(vehicleId: string, assetName: string, enabled = true) {
  const cleanName = assetName.trim();
  return useQuery({
    queryKey: ["fleet", "assets", "vehicle-history", vehicleId, cleanName.toLowerCase()],
    queryFn: () =>
      apiGet<AssetAssignment[]>(
        `/fleet/assets/vehicle-history?vehicleId=${encodeURIComponent(vehicleId)}&name=${encodeURIComponent(cleanName)}`,
      ),
    enabled: enabled && vehicleId !== "" && cleanName.length >= 2,
  });
}

/**
 * Aynı araca aynı adlı ekipman/demirbaş daha önce verilmişse tarih, zimmetli kişi ve durum
 * bilgisini gösteren uyarı kutusu (engellemez; operatör bilinçli olarak yine de ekleyebilir).
 */
export function VehicleAssetHistoryWarning({
  vehicleId,
  assetName,
  enabled = true,
}: {
  vehicleId: string;
  assetName: string;
  enabled?: boolean;
}) {
  const { t } = useTranslation();
  const history = useVehicleAssetHistory(vehicleId, assetName, enabled);
  const rows = history.data ?? [];
  if (rows.length === 0) return null;
  const cleanName = assetName.trim();
  return (
    <Alert severity="warning" data-testid="mukerrer-zimmet-uyari" sx={{ mt: 1 }}>
      <AlertTitle>{t("costs.expense.duplicateAssetTitle", { name: cleanName })}</AlertTitle>
      <Stack spacing={0.5}>
        {rows.slice(0, 4).map((row) => (
          <Typography key={row.id} variant="body2">
            {t("costs.expense.duplicateAssetRow", {
              date: formatDate(row.assignedOn),
              assignee: row.driverName ?? t("costs.expense.duplicateAssetNoDriver"),
              status: t(`assets.assignmentStatus.${row.status}`, { defaultValue: row.status }),
              qty: row.quantity,
            })}
          </Typography>
        ))}
        <Typography variant="caption" color="text.secondary">
          {t("costs.expense.duplicateAssetHint")}
        </Typography>
      </Stack>
    </Alert>
  );
}
