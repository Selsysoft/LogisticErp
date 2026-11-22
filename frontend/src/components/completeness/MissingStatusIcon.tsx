import WarningAmberIcon from "@mui/icons-material/WarningAmber";
import { Box, Tooltip } from "@mui/material";
import { useTranslation } from "react-i18next";
import { TOKENS } from "../../theme";
import { missingCodeLabel, sortMissing } from "./completenessFacets";

/** Sunucunun `missing` alanındaki tek eksik (P5-B5 ile ortak biçim). */
export interface MissingItem {
  code: string;
  severity: "WARNING" | "CRITICAL";
}

/**
 * Eksik durum ikonu (P5-F2a): eksik yoksa hiçbir şey çizmez. Kritik eksik varsa kırmızı, yoksa sarı
 * (beyaz zeminde ≥ 3:1 koyu sarı ton) uyarı ikonu. Klavyeyle odaklanır; `aria-label` eksik sayısını
 * ve listeyi okur, tooltip eksikleri önem derecesiyle betimler (`aria-describedby`).
 */
export function MissingStatusIcon({
  missing,
}: {
  missing: readonly MissingItem[] | null | undefined;
}) {
  const { t } = useTranslation();
  if (!missing || missing.length === 0) return null;
  const items = sortMissing(missing);
  const critical = items[0].severity === "CRITICAL";
  const labels = items.map((item) => missingCodeLabel(t, item.code));
  const ariaLabel = t("completeness.icon.label", {
    count: items.length,
    list: labels.join(", "),
  });
  return (
    <Tooltip
      describeChild
      title={
        <Box component="ul" sx={{ m: 0, pl: 2 }}>
          {items.map((item, index) => (
            <li key={`${item.code}-${index}`}>
              {labels[index]} ({t(`completeness.severity.${item.severity}`)})
            </li>
          ))}
        </Box>
      }
    >
      <Box
        component="span"
        role="img"
        tabIndex={0}
        aria-label={ariaLabel}
        data-severity={critical ? "CRITICAL" : "WARNING"}
        sx={{
          display: "inline-flex",
          alignItems: "center",
          justifyContent: "center",
          minWidth: (theme) => theme.spacing(3),
          minHeight: (theme) => theme.spacing(3),
          borderRadius: `${TOKENS.radius}px`,
          color: critical ? TOKENS.error : TOKENS.warningDark,
          verticalAlign: "middle",
        }}
      >
        <WarningAmberIcon fontSize="small" aria-hidden />
      </Box>
    </Tooltip>
  );
}
