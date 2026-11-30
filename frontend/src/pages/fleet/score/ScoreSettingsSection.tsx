import { Box, Stack } from "@mui/material";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { SectionHeader } from "../../finance/common";
import { ScoreThresholdsSection } from "./ScoreThresholdsSection";
import { ScoreWeightsSection } from "./ScoreWeightsSection";

/** Tanımlar ekranındaki bölümün bağlantı çapası (filo özetindeki "Ayarlar" bağlantısı). */
export const SCORE_SETTINGS_ANCHOR = "performans-puani";

/**
 * "Performans puanı ayarları" (D-27): bileşen ağırlıkları ve eşikler tek bölümde, firma
 * yöneticisinin Tanımlar ekranında. Okuma FLEET_VIEW, düzenleme FLEET_EDIT. Adres çapayla
 * açılırsa bölüme kaydırılır.
 */
export function ScoreSettingsSection({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const { hash } = useLocation();
  useEffect(() => {
    if (hash === `#${SCORE_SETTINGS_ANCHOR}`) {
      document.getElementById(SCORE_SETTINGS_ANCHOR)?.scrollIntoView?.({ block: "start" });
    }
  }, [hash]);
  return (
    <Box id={SCORE_SETTINGS_ANCHOR} component="section">
      <SectionHeader title={t("fleet.score.settings.title")} />
      <Stack spacing={4}>
        <ScoreWeightsSection canEdit={canEdit} />
        <ScoreThresholdsSection canEdit={canEdit} />
      </Stack>
    </Box>
  );
}
