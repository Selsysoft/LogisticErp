import ReportProblemOutlinedIcon from "@mui/icons-material/ReportProblemOutlined";
import WarningAmberIcon from "@mui/icons-material/WarningAmber";
import { Chip } from "@mui/material";
import { useTranslation } from "react-i18next";
import type { DeliveryIssue } from "./types";

/**
 * Teslim sorunu rozeti (P16, 1.33): renk + simge + metin birlikte (renge tek başına güvenilmez).
 * Eksik uyarı, hasarlı ve ikisi birden hata tonundadır. `NONE` için hiçbir şey çizilmez; liste ve
 * özetlerde yalnız sorunlu teslimler öne çıkar.
 */
export function DeliveryIssueChip({ issue }: { issue: DeliveryIssue | null | undefined }) {
  const { t } = useTranslation();
  if (!issue || issue === "NONE") {
    return null;
  }
  const label = t(`operations.delivery.issue.${issue}`);
  return (
    <Chip
      size="small"
      color={issue === "SHORT" ? "warning" : "error"}
      variant="outlined"
      icon={
        issue === "SHORT" ? (
          <WarningAmberIcon aria-hidden />
        ) : (
          <ReportProblemOutlinedIcon aria-hidden />
        )
      }
      label={label}
      data-testid="delivery-issue-chip"
    />
  );
}
