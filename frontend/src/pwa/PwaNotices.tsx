import { Alert, Button } from "@mui/material";
import { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { currentDevice, type DeviceInfo } from "./device";
import { applyUpdate, usePwaUpdate } from "./serviceWorker";

const INSTALL_DISMISSED = "blackrose.installGuideDismissed";

function dismissed(): boolean {
  try {
    return localStorage.getItem(INSTALL_DISMISSED) === "1";
  } catch {
    return false;
  }
}

/**
 * Şoför kabuklarının (Sürücü ve Hesabım) üst bildirimleri (sofor.md SFR-F01-002, SFR-F01-005): yeni
 * sürüm hazır, cihaz sürümü desteklenmiyor, iOS'ta ana ekrana ekleme rehberi. Rehber bir kez
 * kapatılınca o cihazda tekrar gösterilmez.
 */
export function PwaNotices({ device }: { device?: DeviceInfo }) {
  const { t } = useTranslation();
  const waiting = usePwaUpdate((state) => state.waiting);
  const info = useMemo(() => device ?? currentDevice(), [device]);
  const [guideHidden, setGuideHidden] = useState(dismissed);

  const hideGuide = () => {
    try {
      localStorage.setItem(INSTALL_DISMISSED, "1");
    } catch {
      // Depolama kapalıysa yalnız bu oturumda gizlenir.
    }
    setGuideHidden(true);
  };

  return (
    <>
      {waiting && (
        <Alert
          severity="info"
          action={
            <Button color="inherit" size="small" onClick={applyUpdate}>
              {t("driver.pwa.updateApply")}
            </Button>
          }
        >
          {t("driver.pwa.updateReady")}
        </Alert>
      )}
      {!info.supported && <Alert severity="warning">{t("driver.pwa.unsupported")}</Alert>}
      {info.supported && info.needsInstall && !guideHidden && (
        <Alert
          severity="info"
          action={
            <Button color="inherit" size="small" onClick={hideGuide}>
              {t("driver.pwa.installDismiss")}
            </Button>
          }
        >
          <strong>{t("driver.pwa.installTitle")}</strong>
          <br />
          {t("driver.pwa.installSteps")}
        </Alert>
      )}
    </>
  );
}
