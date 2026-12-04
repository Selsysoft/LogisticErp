import { Alert, Box, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import type { TFunction } from "i18next";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import type { ShipmentEta } from "../integrations/types";
import { formatDateTime } from "./common";

function duration(t: TFunction, minutes: number) {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h > 0 ? t("operations.eta.hours", { h, m }) : t("operations.eta.minutes", { m });
}

/**
 * DA-21c: aracın son konumundan sıradaki durağa tahmini varış. Yalnız yolda olan ve konumu bilinen
 * seferde görünür; plan eşikten (1 sa) fazla aşılırsa uyarı.
 */
export function EtaNotice({ shipmentId }: { shipmentId: string }) {
  const { t } = useTranslation();
  const eta = useQuery({
    queryKey: ["shipment", "eta", shipmentId],
    queryFn: () => apiGet<ShipmentEta>(`/integration/gps/shipments/${shipmentId}/eta`),
    refetchInterval: 60_000,
  });
  const data = eta.data;
  if (!data || data.status === "NOT_ON_ROAD" || data.status === "NO_POSITION") return null;
  if (data.status === "NO_TARGET") {
    return (
      <Typography variant="body2" color="text.secondary">
        {t("operations.eta.noTarget")}
      </Typography>
    );
  }
  return (
    <Box sx={{ mt: 1 }}>
      <Typography variant="body2">
        {t("operations.eta.line", {
          stop: data.stopName ?? "",
          eta: data.eta ? formatDateTime(data.eta) : "",
          km: data.distanceKm?.toLocaleString("tr-TR", { maximumFractionDigits: 1 }) ?? "",
          speed: data.speedKmh,
        })}
        {data.plannedAt
          ? ` · ${t("operations.eta.planned", { planned: formatDateTime(data.plannedAt) })}`
          : ""}
      </Typography>
      {data.status === "DELAYED" && data.delayMinutes !== null && (
        <Alert severity="warning" sx={{ mt: 1 }}>
          {t("operations.eta.delayed", {
            delay: duration(t, data.delayMinutes),
            threshold: data.delayThresholdMinutes,
          })}
        </Alert>
      )}
      <Typography variant="caption" color="text.secondary">
        {t("operations.eta.help")}
      </Typography>
    </Box>
  );
}
