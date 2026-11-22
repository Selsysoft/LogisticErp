import { Link } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams } from "react-router-dom";
import { useUrlTab, VEHICLE_TABS } from "./fleetDrawerParams";
import { VehicleCard } from "./VehicleDrawer";
import { FleetBox } from "./vehicleForm";

/**
 * Araç kartı sayfası (doğrudan bağlantı): listedeki çekmeceyle aynı `VehicleCard` bileşeni; sekme
 * adreste (`?sekme=`).
 */
export function VehicleDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const { tab, setTab } = useUrlTab(VEHICLE_TABS);
  return (
    <FleetBox tone="primary">
      <Link component={RouterLink} to="/fleet/vehicles" sx={{ display: "inline-block", mb: 1 }}>
        {t("fleet.vehicleOps.backToList")}
      </Link>
      <VehicleCard
        vehicleId={id}
        tab={tab}
        onTab={setTab}
        idPrefix="arac-sayfa"
        titleId="arac-sayfa-baslik"
      />
    </FleetBox>
  );
}
