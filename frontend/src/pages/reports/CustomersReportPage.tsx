import { CUSTOMER_REPORTS } from "./trips/reportDefs";
import { ShipmentReportView } from "./trips/ShipmentReportView";

export function CustomersReportPage() {
  return <ShipmentReportView tab="customers" defs={CUSTOMER_REPORTS} />;
}
