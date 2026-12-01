import ErrorOutlineIcon from "@mui/icons-material/ErrorOutline";
import ReportProblemIcon from "@mui/icons-material/ReportProblem";
import ScheduleIcon from "@mui/icons-material/Schedule";
import WarningAmberIcon from "@mui/icons-material/WarningAmber";
import { Chip, Tooltip } from "@mui/material";
import type { TFunction } from "i18next";
import type { ReactElement } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { TOKENS } from "../../../theme";
import { formatAmount, formatDate } from "../../finance/common";
import type { AlertItem, AlertSeverity } from "./alertTypes";

/** Seviye görünümü: renk + simge + metin (yalnız renk değil); tonlar ≥ 4,5:1 (theme.ts). */
const LOOK: Record<AlertSeverity, { color: string; icon: ReactElement }> = {
  OVERDUE: { color: TOKENS.error, icon: <ErrorOutlineIcon /> },
  MISSING: { color: TOKENS.error, icon: <ReportProblemIcon /> },
  CRITICAL: { color: TOKENS.warningDark, icon: <WarningAmberIcon /> },
  UPCOMING: { color: TOKENS.info, icon: <ScheduleIcon /> },
};

/** Seviye çipi: simge + ad (+ isteğe bağlı adet). */
export function AlertSeverityChip({
  severity,
  count,
}: {
  severity: AlertSeverity;
  count?: number;
}) {
  const { t } = useTranslation();
  const look = LOOK[severity];
  const name = t(`alerts.severity.${severity}`);
  return (
    <Chip
      size="small"
      variant="outlined"
      icon={look.icon}
      label={count === undefined ? name : `${name} · ${count}`}
      data-severity={severity}
      sx={{
        color: look.color,
        borderColor: look.color,
        fontWeight: 600,
        "& .MuiChip-icon": { color: look.color },
      }}
    />
  );
}

/**
 * Listelerdeki tek rozet (araç/sürücü satırı): en kötü seviye + adet; ipucu ve `aria-label`
 * seviye ile adedi söyler; tıklayınca `/fleet/alerts?ara=<ad>` açılır (satır tıklaması tetiklenmez).
 */
export function AlertBadge({
  severity,
  count,
  name,
  detail,
}: {
  severity: AlertSeverity;
  count: number;
  name: string;
  /** İpucuna eklenen ayrıntı (ör. belge adları). */
  detail?: string;
}) {
  const { t } = useTranslation();
  const severityName = t(`alerts.severity.${severity}`);
  const tip = [t("alerts.badge.tip", { severity: severityName, count }), detail]
    .filter(Boolean)
    .join(" ");
  const look = LOOK[severity];
  return (
    <Tooltip title={tip} describeChild>
      <Chip
        component={RouterLink}
        to={`/fleet/alerts?ara=${encodeURIComponent(name)}`}
        clickable
        size="small"
        variant="outlined"
        icon={look.icon}
        label={`${severityName} · ${count}`}
        aria-label={t("alerts.badge.label", { severity: severityName, count })}
        data-severity={severity}
        onClick={(event: { stopPropagation: () => void }) => event.stopPropagation()}
        sx={{
          color: look.color,
          borderColor: look.color,
          fontWeight: 600,
          "& .MuiChip-icon": { color: look.color },
        }}
      />
    </Tooltip>
  );
}

/** Kalem adı: personel belge tipi / demirbaş kategorisi (label) ya da koddan çeviri. */
export function alertItemName(t: TFunction, item: AlertItem): string {
  if (item.label) return item.label;
  return t(`alerts.code.${item.code}`, {
    defaultValue: t(`fleet.docType.${item.code}`, { defaultValue: item.code }),
  });
}

/** Bitiş / kalan: tarih + gün, ya da km; belgesizde "belge yok". */
export function alertDueText(t: TFunction, item: AlertItem): string {
  const parts: string[] = [];
  if (item.dueDate) parts.push(formatDate(item.dueDate));
  if (item.daysLeft !== null && item.daysLeft !== undefined) {
    if (item.daysLeft > 0) parts.push(t("alerts.due.daysLeft", { count: item.daysLeft }));
    else if (item.daysLeft === 0) parts.push(t("alerts.due.today"));
    else parts.push(t("alerts.due.daysOver", { count: -item.daysLeft }));
  }
  if (item.dueKm !== null && item.dueKm !== undefined) {
    parts.push(`${formatAmount(item.dueKm)} km`);
  }
  if (item.kmLeft !== null && item.kmLeft !== undefined) {
    parts.push(
      item.kmLeft >= 0
        ? t("alerts.due.kmLeft", { km: formatAmount(item.kmLeft) })
        : t("alerts.due.kmOver", { km: formatAmount(-item.kmLeft) }),
    );
  }
  return parts.length > 0 ? parts.join(" · ") : t("alerts.due.none");
}
