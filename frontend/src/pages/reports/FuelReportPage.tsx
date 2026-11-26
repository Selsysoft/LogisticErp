import { ExtReportView } from "./ext/ExtReportView";
import { FUEL_REPORTS } from "./fuel/fuelReportDefs";

export function FuelReportPage() {
  return <ExtReportView tab="fuel" defs={FUEL_REPORTS} />;
}
