import { Typography } from "@mui/material";
import { useTranslation } from "react-i18next";

const dateTime = (iso: string) =>
  new Date(iso).toLocaleString("tr-TR", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });

/**
 * Çekmece ve detay altındaki "Oluşturan · Son güncelleyen · zaman" satırı (P6-F2). Alanlar
 * sunucunun createdByName/updatedByName ve zaman damgalarıdır; hiçbiri yoksa hiçbir şey çizilmez.
 */
export function RecordTrail({
  createdByName,
  createdAt,
  updatedByName,
  updatedAt,
}: {
  createdByName?: string | null;
  createdAt?: string | null;
  updatedByName?: string | null;
  updatedAt?: string | null;
}) {
  const { t } = useTranslation();
  if (!createdAt && !createdByName && !updatedAt && !updatedByName) {
    return null;
  }
  const parts = [
    t("shipmentMovements.trail.created", { name: createdByName || "—" }) +
      (createdAt ? ` · ${dateTime(createdAt)}` : ""),
  ];
  if (updatedAt || updatedByName) {
    parts.push(
      t("shipmentMovements.trail.updated", { name: updatedByName || "—" }) +
        (updatedAt ? ` · ${dateTime(updatedAt)}` : ""),
    );
  }
  return (
    <Typography
      role="note"
      aria-label={t("shipmentMovements.trail.label")}
      variant="caption"
      color="text.secondary"
      sx={{ display: "block", mt: 2, overflowWrap: "anywhere" }}
    >
      {parts.join(" · ")}
    </Typography>
  );
}
