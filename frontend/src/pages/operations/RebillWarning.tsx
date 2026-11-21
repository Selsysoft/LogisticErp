import { Alert, Link } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { useCan } from "../finance/common";
import { rebillSummaryText, useRebillSummary } from "./rebill";

/**
 * Araç kartı uyarı satırı (P4-UI2b, 1.40): aracın faturalanmamış müşteriye yansıtılacak gideri varsa
 * sayı ve TL toplamı, "Müşteriden tahsil edilecekler" listesine araç süzgeciyle bağlantı. Sefer görme
 * izni yoksa ya da uç hata verirse hiçbir şey çizilmez.
 */
export function VehicleRebillWarning({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const canView = useCan("SHIPMENT_VIEW");
  const summary = useRebillSummary({ vehicleId }, canView);
  if (!canView || !summary.data || !(summary.data.count > 0)) {
    return null;
  }
  return (
    <Alert severity="warning" sx={{ mb: 2 }} data-testid="arac-yansitma-uyari">
      {t("operations.rebill.vehicleWarning", { summary: rebillSummaryText(t, summary.data) })}{" "}
      <Link component={RouterLink} to={`/operations/rebill?plaka=${vehicleId}`}>
        {t("operations.rebill.openList")}
      </Link>
    </Alert>
  );
}
