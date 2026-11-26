import { TRIP_REPORTS } from "./trips/reportDefs";
import { ShipmentReportView } from "./trips/ShipmentReportView";

export function TripsReportPage() {
  return <ShipmentReportView tab="trips" defs={TRIP_REPORTS} />;
}
