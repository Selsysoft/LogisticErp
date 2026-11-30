import { ExtReportView } from "./ext/ExtReportView";
import { PERSONNEL_EXT_REPORTS } from "./personnel/personnelReportDefs";

export function PersonnelReportPage() {
  return <ExtReportView tab="personnel" defs={PERSONNEL_EXT_REPORTS} />;
}
