import { ExtReportView } from "./ext/ExtReportView";
import { VEHICLE_REPORTS } from "./vehicles/vehicleReportDefs";

export function VehiclesReportPage() {
  return <ExtReportView tab="vehicles" defs={VEHICLE_REPORTS} />;
}
