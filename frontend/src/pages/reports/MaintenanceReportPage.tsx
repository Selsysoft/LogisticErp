import { ExtReportView } from "./ext/ExtReportView";
import { MAINTENANCE_REPORTS } from "./maintenance/maintenanceReportDefs";

export function MaintenanceReportPage() {
  return <ExtReportView tab="maintenance" defs={MAINTENANCE_REPORTS} />;
}
