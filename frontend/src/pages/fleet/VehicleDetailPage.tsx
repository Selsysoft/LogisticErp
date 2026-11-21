import { useParams } from "react-router-dom";
import { useUrlTab, VEHICLE_TABS } from "./fleetDrawerParams";
import { VehicleCard } from "./VehicleDrawer";
import { FleetBox } from "./vehicleForm";

/**
 * Araç kartı sayfası (doğrudan bağlantı): listedeki çekmeceyle aynı `VehicleCard` bileşeni; sekme
 * adreste (`?sekme=`).
 */
export function VehicleDetailPage() {
  const { id = "" } = useParams();
  const { tab, setTab } = useUrlTab(VEHICLE_TABS);
  return (
    <FleetBox tone="primary">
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
