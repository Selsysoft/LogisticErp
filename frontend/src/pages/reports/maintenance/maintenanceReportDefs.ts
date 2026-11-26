import { col, ExtReportDef, MONEY } from "../ext/extTypes";

/** Bakım sekmesi: R.35 periyodik bakım planı uyumu, R.36 servis, lastik ve arıza maliyeti. */
export const MAINTENANCE_REPORTS: ExtReportDef[] = [
  {
    id: "maintenancePlan",
    path: "/reports/fleet/maintenance-plan",
    rowsPath: "rows",
    permissions: ["FLEET_VIEW"],
    filters: [{ type: "period", branch: true }, { type: "vehicle" }],
    exportPath: "/reports/fleet/export",
    exportParams: { report: "MAINTENANCE_PLAN" },
    columns: [
      col("plate", "text"),
      col("serviceDate", "date"),
      col("serviceKm", "decimal"),
      col("plannedKm", "decimal"),
      col("plannedDate", "date"),
      col("doneKm", "decimal"),
      col("doneDate", "date"),
      col("kmDelta", "decimal"),
      col("dayDelta", "int"),
      col("planState", "enum", { field: "state", enumPrefix: "planState" }),
    ],
  },
  {
    id: "maintenanceCosts",
    path: "/reports/fleet/maintenance-costs",
    rowsPath: "rows",
    permissions: ["FLEET_VIEW"],
    filters: [{ type: "period", branch: true }, { type: "vehicle" }],
    exportPath: "/reports/fleet/export",
    exportParams: { report: "MAINTENANCE_COSTS" },
    columns: [
      col("date", "date"),
      col("plate", "text"),
      col("maintenanceKind", "enum", { field: "kind", enumPrefix: "maintenanceKind" }),
      col("serviceName", "text"),
      col("supplier", "text"),
      col("description", "text"),
      col("odometerKm", "decimal"),
      col("receiptNo", "text"),
      col("grossTl", "money", MONEY),
      col("netTl", "money", MONEY),
    ],
  },
];
